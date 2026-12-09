package app.flarebelt.ui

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
    if (b <= 0) "" else " · " + (if (b >= 1_000_000_000_000) String.format(java.util.Locale("es"), "%.1f TB", b / 1e12) else "${(b / 1e9).toLong()} GB")
}

/** Aviso arriba de Inicio: «Encontré un USB». Siempre los mismos botones (el foco no se va al menú al cerrarla). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewVolumeCard(v: Volume, flow: SourceFlow, compact: Boolean, first: Modifier) {
    val ctx = LocalContext.current
    val sd = v.name.contains("SD", ignoreCase = true)
    Card(Modifier.fillMaxWidth().padding(bottom = 8.dp), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (sd) "NUEVA" else "NUEVO", color = Color(0xFF58E1FF), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
            Text("Encontré ${if (sd) "una tarjeta" else "un USB"}: «${v.name}»${gb(v)}", style = MaterialTheme.typography.headlineSmall, color = Fb.Texto, fontWeight = FontWeight.Bold)
            Text("¿Agrego sus videos a la biblioteca?", color = Fb.Texto2)
            FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val fs = rememberFill()
                Button(
                    onClick = { flow.request = "all:${v.id}" },
                    colors = fillColors(fs),
                    modifier = first.keep("usb/1", "bienv/1").fillFocus(fs).focusRing(RoundedCornerShape(50)),
                ) { Text("Buscar mis videos") }
                OutlinedButton(onClick = { flow.request = "pick:${v.id}" }, modifier = Modifier.keep("usb/2", "bienv/1").focusRing(RoundedCornerShape(50))) { Text("Elegir carpeta") }
                OutlinedButton(onClick = { NewVolumes.notNow(v.id) }, modifier = Modifier.keep("usb/3", "bienv/1").focusRing(RoundedCornerShape(50))) { Text("Ahora no") }
                TextButton(onClick = { NewVolumes.ignore(ctx, v.id) }, modifier = Modifier.keep("usb/4", "bienv/1").focusRing(RoundedCornerShape(50))) {
                    Text(if (sd) "No preguntar por esta" else "No preguntar por este", color = Fb.Texto2)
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
    fun summary(l: List<SourceRow>) = "${l.size} ${if (l.size == 1) "carpeta" else "carpetas"} · ${l.sumOf { counts[it.id] ?: 0 }} videos"
    val sk = app.flarebelt.simkl.Simkl
    val login = sk.login

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 28.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            if (!compact) Image(painterResource(R.drawable.diafragma_flare), null, Modifier.width(220.dp))
            Column {
                Text("¡Bienvenido a FlareBelt!", style = MaterialTheme.typography.headlineLarge, color = Fb.Texto, fontFamily = Montserrat, fontWeight = FontWeight.ExtraBold)
                Text("Armemos tu biblioteca con las pelis y series que tenés. Son 3 pasos.", color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp))
            }
        }
        val steps: List<@Composable (Modifier) -> Unit> = listOf(
            { m ->
                Step(
                    m, 1, local.isNotEmpty(), if (tv) "La tele y tus USB" else "El teléfono y tus USB",
                    if (local.isNotEmpty()) summary(local) else "Videos guardados en la memoria ${if (tv) "de la tele" else "del teléfono"}, un pendrive, un disco o una tarjeta SD.",
                    if (local.isEmpty()) "Agregar carpeta" else "Agregar otra carpeta", true, first,
                ) { flow.request = "local" }
            },
            { m ->
                Step(
                    m, 2, smb.isNotEmpty(), "Tu PC en la red",
                    if (smb.isNotEmpty()) summary(smb) else "Carpetas compartidas de una computadora de tu casa, por wifi o cable.",
                    if (smb.isEmpty()) "Buscar PCs" else "Agregar otra PC", local.isNotEmpty() && smb.isEmpty(), Modifier,
                ) { flow.request = "pc" }
            },
            { m ->
                Step(
                    m, 3, sk.connected, "Simkl (opcional)",
                    when {
                        !sk.hasId -> "Esta compilación todavía no tiene Simkl."
                        login != null -> "En el teléfono entrá a ${login.url.removePrefix("https://")} y poné el código ${login.code}"
                        sk.connected -> "Conectado: lo visto y tus puntajes se sincronizan."
                        else -> "Trae lo que ya viste y tus puntajes, y anota lo que veas acá."
                    },
                    when { login != null -> "Cancelar"; sk.connected -> "Conectado"; else -> "Conectar" }, false, Modifier,
                ) { if (!sk.hasId) Unit else if (login != null) sk.cancelLogin() else if (!sk.connected) sk.startLogin() }
            },
        )
        if (compact) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { steps.forEach { it(Modifier.fillMaxWidth()) } }
        else Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(24.dp)) { steps.forEach { it(Modifier.weight(1f).fillMaxHeight()) } }
        val st = listOfNotNull(Library.status, Library.tmdb, Library.analyzing)
        if (st.isNotEmpty()) Text(st.joinToString(" · "), color = Fb.AcentoSuave)
        Text("Todo esto se puede cambiar después en Index › Fuentes de video.", color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Step(modifier: Modifier, n: Int, done: Boolean, title: String, text: String, button: String, strong: Boolean, btnMod: Modifier, onClick: () -> Unit) {
    Card(modifier, focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(
                    Modifier.size(40.dp).background(if (done) Color(0xFF18A874) else Fb.Acento, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text(if (done) "✓" else "$n", color = Color.White, fontWeight = FontWeight.Bold) }
                Text(title, style = MaterialTheme.typography.titleLarge, color = Fb.Texto, fontWeight = FontWeight.Bold)
            }
            Text(text, color = if (done) Color(0xFF3FE0A0) else Fb.Texto2, modifier = Modifier.weight(1f, fill = false))
            // Siempre el mismo botón: solo cambia el texto, así el foco no se va al menú.
            val fs = rememberFill()
            Button(
                onClick = onClick,
                colors = fillColors(fs, on = strong || fs.focused),
                modifier = btnMod.keep("bienv/$n", "bienv/1").padding(top = 4.dp).fillFocus(fs).focusRing(RoundedCornerShape(50)),
            ) { Text(button) }
        }
    }
}
