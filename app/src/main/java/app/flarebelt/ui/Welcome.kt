package app.flarebelt.ui

import app.flarebelt.t
import app.flarebelt.tp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.flarebelt.R
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Usb
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import app.flarebelt.data.SourceRow
import app.flarebelt.scan.Library
import app.flarebelt.scan.Volume
import app.flarebelt.scan.Volumes

/**
 * Beta 111: USB, disco o tarjeta SD enchufados. Se revisa al abrir la app y cada vez que Android avisa que se montó
 * o se sacó algo (mientras la app está abierta). Los que ya tienen una carpeta indexada no se preguntan.
 */
object NewVolumes {
    var mounted by mutableStateOf<List<Volume>>(emptyList())
        private set
    /** «Ahora no»: hasta que se vuelva a enchufar. */
    private var later by mutableStateOf<Set<String>>(emptySet())
    /** «No preguntar por este»: para siempre. */
    private var never by mutableStateOf<Set<String>>(emptySet())
    private var receiver: BroadcastReceiver? = null

    fun refresh(ctx: Context) {
        val now = runCatching { Volumes.list(ctx) }.getOrDefault(emptyList()).filter { it.usb }
        // Lo que se sacó vuelve a preguntarse la próxima vez que se enchufe.
        later = later.filter { id -> now.any { it.id == id } }.toSet()
        mounted = now
        never = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getStringSet("usb.ignorar", emptySet()).orEmpty()
    }

    fun watch(ctx: Context) {
        refresh(ctx)
        if (receiver != null) return
        val r = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = refresh(c) }
        val f = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED); addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_REMOVED); addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        runCatching { ctx.registerReceiver(r, f); receiver = r }
    }

    fun unwatch(ctx: Context) {
        receiver?.let { runCatching { ctx.unregisterReceiver(it) } }
        receiver = null
    }

    fun pending(sources: List<SourceRow>): Volume? =
        mounted.firstOrNull { v -> v.id !in later && v.id !in never && sources.none { it.volume == v.id } }

    fun notNow(id: String) { later = later + id }

    fun ignore(ctx: Context, id: String) {
        never = never + id
        ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putStringSet("usb.ignorar", never).apply()
    }
}

private fun gb(v: Volume): String = runCatching { v.dir.totalSpace }.getOrDefault(0L).let { b ->
    if (b <= 0) "" else " · " + (if (b >= 1_000_000_000_000) String.format(app.flarebelt.Lang.locale(), "%.1f TB", b / 1e12) else "${(b / 1e9).toLong()} GB")
}

/** Aviso arriba de Inicio: «Encontré un USB». Siempre los mismos botones (el foco no se va al menú al cerrarla). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewVolumeCard(v: Volume, flow: SourceFlow, compact: Boolean, first: Modifier) {
    val ctx = LocalContext.current
    val sd = v.name.contains("SD", ignoreCase = true)
    GlowCard(Modifier.fillMaxWidth().padding(bottom = 8.dp), lit = true, compact = compact) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 36.dp)) {
        Icon(if (sd) Icons.Outlined.SdCard else Icons.Outlined.Usb, null, tint = IconoAzul, modifier = Modifier.size(if (compact) 44.dp else 96.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t(R.string.new_upper), color = Cian, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge, letterSpacing = 3.sp)
            Text(t(if (sd) R.string.found_card else R.string.found_usb, v.name) + gb(v), style = MaterialTheme.typography.headlineSmall, color = Fb.Texto, fontWeight = FontWeight.Bold)
            Text(t(R.string.add_its_videos_q), color = Fb.Texto2)
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val fs = rememberFill()
                Button(
                    onClick = { flow.request = "all:${v.id}" },
                    colors = fillColors(fs),
                    modifier = first.keep("usb/1", "bienv/1").fillFocus(fs).focusRing(RoundedCornerShape(50)),
                ) { Text(t(R.string.find_my_videos)) }
                OutlinedButton(onClick = { flow.request = "pick:${v.id}" }, modifier = Modifier.keep("usb/2", "bienv/1").focusRing(RoundedCornerShape(50))) { Text(t(R.string.choose_folder_btn)) }
                OutlinedButton(onClick = { NewVolumes.notNow(v.id) }, modifier = Modifier.keep("usb/3", "bienv/1").focusRing(RoundedCornerShape(50))) { Text(t(R.string.not_now)) }
                TextButton(onClick = { NewVolumes.ignore(ctx, v.id) }, modifier = Modifier.keep("usb/4", "bienv/1").focusRing(RoundedCornerShape(50))) {
                    Text(if (sd) t(R.string.dont_ask_f) else t(R.string.dont_ask_m), color = Fb.Texto2)
                }
            }
        }
      }
    }
}

/** Beta 111: Inicio sin videos. Bienvenida y 3 pasos, cada uno con su botón que hace la acción ahí mismo. */
@Composable
fun WelcomeSteps(sources: List<SourceRow>, counts: Map<Long, Int>, flow: SourceFlow, compact: Boolean, first: Modifier) {
    val ctx = LocalContext.current
    val tv = androidx.compose.runtime.remember {
        ctx.getSystemService(android.app.UiModeManager::class.java)?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
            ctx.packageManager.hasSystemFeature("android.software.leanback")
    }
    val local = sources.filter { it.kind != "smb" }
    val smb = sources.filter { it.kind == "smb" }
    fun summary(l: List<SourceRow>) = tp(R.plurals.folders_videos, l.size, l.size, l.sumOf { counts[it.id] ?: 0 })
    val sk = app.flarebelt.simkl.Simkl
    val login = sk.login

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            if (!compact) Image(painterResource(R.drawable.diafragma_flare), null, Modifier.width(220.dp))
            Column {
                Text(t(R.string.welcome), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto, fontFamily = Montserrat, fontWeight = FontWeight.ExtraBold)
                Text(t(R.string.welcome_text), color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp))
            }
        }
        // Beta 136: abrir, compartir o escanear el link de Simkl con el código ya puesto.
        val simklExtra: (@Composable () -> Unit)? =
            if (login == null) null else ({ SimklLinkExtras(login, tv = !compact, near = "bienv/3") })
        val steps: List<@Composable (Modifier) -> Unit> = listOf(
            { m ->
                Step(
                    m, 1, local.isNotEmpty(), if (tv) t(R.string.tv_and_usb) else t(R.string.phone_and_usb),
                    if (local.isNotEmpty()) summary(local) else t(if (tv) R.string.local_videos_tv else R.string.local_videos_phone),
                    if (local.isEmpty()) t(R.string.add_folder) else t(R.string.add_another_folder), true, first,
                    compact, Icons.Outlined.Usb,
                ) { flow.request = "local" }
            },
            { m ->
                Step(
                    m, 2, smb.isNotEmpty(), t(R.string.your_pc),
                    if (smb.isNotEmpty()) summary(smb) else t(R.string.your_pc_text),
                    if (smb.isEmpty()) t(R.string.find_pcs) else t(R.string.add_another_pc), local.isNotEmpty() && smb.isEmpty(), Modifier,
                    compact, Icons.Outlined.Computer,
                ) { flow.request = "pc" }
            },
            { m ->
                Step(
                    m, 3, sk.connected, "Simkl",
                    when {
                        !sk.hasId -> t(R.string.no_simkl_build)
                        login != null -> t(R.string.simkl_browser_code, login.url.removePrefix("https://"))
                        sk.connected -> t(R.string.simkl_connected_welcome)
                        else -> t(R.string.simkl_welcome_text)
                    },
                    when { login != null -> t(R.string.cancel); sk.connected -> t(R.string.connected); else -> t(R.string.connect) }, false, Modifier,
                    compact, Icons.Outlined.CloudSync, optional = true, code = login?.code,
                    extra = simklExtra,
                ) { if (!sk.hasId) Unit else if (login != null) sk.cancelLogin() else if (!sk.connected) sk.startLogin() }
            },
        )
        if (compact) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { steps.forEach { it(Modifier.fillMaxWidth()) } }
        else Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(24.dp)) { steps.forEach { it(Modifier.weight(1f).fillMaxHeight()) } }
        val st = listOfNotNull(Library.status, Library.tmdb, Library.analyzing)
        if (st.isNotEmpty()) Text(st.joinToString(" · "), color = Fb.AcentoSuave)
        Text(t(R.string.welcome_later), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Step(
    modifier: Modifier, n: Int, done: Boolean, title: String, text: String, button: String, strong: Boolean, btnMod: Modifier,
    compact: Boolean = false, icon: ImageVector? = null, optional: Boolean = false, code: String? = null, extra: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    val fs = rememberFill()
    // Como la maqueta: la tarjeta del botón enfocado brilla.
    GlowCard(modifier, lit = fs.focused, compact = compact) {
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp)) {
                StepNumber(n, done, compact)
                if (icon != null && !compact) Icon(icon, null, tint = IconoAzul, modifier = Modifier.size(44.dp))
                if (compact) Text(title, style = MaterialTheme.typography.titleMedium, color = Fb.Texto, fontWeight = FontWeight.Bold)
                if (compact && optional) OptionalChip()
            }
            if (!compact) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = Fb.Texto, fontWeight = FontWeight.Bold)
                if (optional) OptionalChip()
            }
            // Beta 113: sin weight (en la lista del teléfono el alto no tiene tope y el texto quedaba en cero).
            Text(text, color = if (done) Color(0xFF3FE0A0) else Fb.Texto2)
            if (code != null) Text(code, style = MaterialTheme.typography.displaySmall, color = Fb.Texto, fontWeight = FontWeight.Bold)
            extra?.invoke()
            if (!compact) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
            // Siempre el mismo botón: solo cambia el texto, así el foco no se va al menú.
            Button(
                onClick = onClick,
                colors = fillColors(fs, on = strong || fs.focused),
                modifier = btnMod.keep("bienv/$n", "bienv/1").padding(top = 4.dp).fillFocus(fs).focusRing(RoundedCornerShape(50)),
            ) { Text(button) }
        }
    }
}

// ---------------- Estilo de la maqueta (design/mockups/inicio-vacio) ----------------

private val Cian = Color(0xFF58E1FF)
private val IconoAzul = Color(0xFF8FD0FF)

/** Borde en degradado (nunca una línea lisa): celeste arriba a la izquierda, se apaga y vuelve en cian. */
private val edge = Brush.linearGradient(
    0f to Color(0xAA5FB0FF), 0.4f to Color(0x222E8BFF), 0.7f to Color(0x227B5CFF), 1f to Color(0x8858E1FF),
)
private val edgeLit = Brush.linearGradient(0f to Color(0xFF8FD0FF), 0.4f to Color(0xFF2E8BFF), 1f to Color(0xFF58E1FF))

/** Halo azul difuminado alrededor de una forma redondeada (no lo corta el borde de la tarjeta). */
private fun Modifier.halo(radius: Dp, blur: Dp, color: Int): Modifier = this.drawBehind {
    drawIntoCanvas { c ->
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = 0xFF070C1A.toInt(); setShadowLayer(blur.toPx(), 0f, 0f, color)
        }
        c.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, radius.toPx(), radius.toPx(), p)
    }
}

/** Tarjeta épica: fondo de vidrio oscuro, borde en degradado y, [lit], halo azul. */
@Composable
private fun GlowCard(modifier: Modifier, lit: Boolean, compact: Boolean, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(if (compact) 22.dp else 28.dp)
    Box(
        modifier
            .then(if (lit) Modifier.halo(if (compact) 22.dp else 28.dp, 30.dp, 0x772E8BFF) else Modifier)
            .background(Brush.verticalGradient(0f to Color(0xE60B1428), 1f to Color(0xD9070C1A)), shape)
            .border(if (lit) 2.dp else 1.5.dp, if (lit) edgeLit else edge, shape)
            .padding(if (compact) 16.dp else 32.dp),
    ) { content() }
}

/** Número del paso: círculo azul con brillo (verde con ✓ si ya está hecho). */
@Composable
private fun StepNumber(n: Int, done: Boolean, compact: Boolean) {
    val d = if (compact) 34.dp else 50.dp
    Box(
        Modifier.size(d)
            .halo(d / 2, 10.dp, if (done) 0xAA3FE0A0.toInt() else 0xAA2E8BFF.toInt())
            .background(
                Brush.radialGradient(
                    if (done) listOf(Color(0xFF7AF0C0), Color(0xFF18A874)) else listOf(Color(0xFF6CC0FF), Color(0xFF1F6BF0)),
                ),
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) { Text(if (done) "✓" else "$n", color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = if (compact) 16.sp else 22.sp) }
}

/** Pastilla «opcional». */
@Composable
private fun OptionalChip() {
    Text(
        "opcional", color = Cian, style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.border(1.dp, Cian.copy(alpha = 0.45f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 2.dp),
    )
}
