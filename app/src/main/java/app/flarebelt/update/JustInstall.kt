package app.flarebelt.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.flarebelt.play.Player
import app.flarebelt.ui.Fb
import app.flarebelt.ui.focusRing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** El reproductor recomendado, del mismo autor. Link fijo: siempre la última beta (beta 29). */
object JustInstall {
    const val APK_URL = "https://github.com/bersoage/JustAnotherPlayer/releases/download/beta/JustAnotherPlayer.apk"
    const val PAGE = "github.com/bersoage/JustAnotherPlayer"

    private var latest: Int? = null
    private var checkedAt = 0L

    /**
     * Beta 44: la última beta de Just publicada, del título de la release "beta" ("JustAnotherPlayer beta 14"), igual que
     * el actualizador de Just. Primero la API de GitHub; si falla (límite de consultas), la página de la release.
     * Se guarda una hora; [force] la vuelve a mirar.
     */
    suspend fun latest(force: Boolean = false): Int? = withContext(Dispatchers.IO) {
        if (!force && latest != null && System.currentTimeMillis() - checkedAt < 3600_000L) return@withContext latest
        val n = runCatching { fetch("https://api.github.com/repos/bersoage/JustAnotherPlayer/releases/tags/beta") }.getOrNull()
            ?: runCatching { fetch("https://github.com/bersoage/JustAnotherPlayer/releases/tag/beta") }.getOrNull()
        if (n != null) { latest = n; checkedAt = System.currentTimeMillis() }
        n ?: latest
    }

    private fun fetch(url: String): Int? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 10_000
            c.setRequestProperty("User-Agent", "FlareBelt")
            if (c.responseCode != 200) return null
            val text = c.inputStream.bufferedReader().use { it.readText() }
            return Regex("JustAnotherPlayer beta (\\d+)").find(text)?.groupValues?.get(1)?.toIntOrNull()
        } finally {
            c.disconnect()
        }
    }
}

/**
 * Botón "Instalar / Actualizar JustAnotherPlayer": lo baja adentro de FlareBelt y abre el instalador de Android
 * (muchas teles no tienen navegador, así que un link solo no alcanza). Abajo, la dirección escrita.
 */
@Composable
fun JustInstallButton(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var local by remember { mutableStateOf(Player.justBeta) }
    var remote by remember { mutableStateOf<Int?>(null) }
    var checking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    fun check(force: Boolean) {
        if (checking) return
        checking = true
        scope.launch { remote = JustInstall.latest(force); checking = false }
    }
    LaunchedEffect(Unit) { check(false) }
    // Al volver del instalador (o de Ajustes de Android) se vuelve a mirar qué versión quedó.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { local = Player.justBeta; if (busy) busy = false } }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val l = local
    val r = remote
    // Hay que bajar si no está, o si GitHub tiene una más nueva. Si está y no se sabe la última, no se baja a ciegas.
    val needs = l == null || (r != null && r > l)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Siempre el mismo botón: solo cambia el texto (si cambiara de tipo, el foco se escapa al menú).
        OutlinedButton(
            onClick = {
                if (busy) return@OutlinedButton
                if (!needs) {
                    // Al día (o sin saber la última): tocarlo vuelve a fijarse, sin bajar nada.
                    msg = null
                    check(true)
                    return@OutlinedButton
                }
                if (!Updater.canInstall(ctx)) {
                    msg = "Android tiene que dejar que FlareBelt instale apps: activalo y volvé a tocar el botón."
                    Updater.openInstallPermission(ctx)
                    return@OutlinedButton
                }
                busy = true
                msg = "Bajando…"
                scope.launch {
                    Updater.downloadTo(ctx, JustInstall.APK_URL, "JustAnotherPlayer.apk") { p ->
                        msg = if (p >= 0) "Bajando… $p %" else "Bajando…"
                    }.onSuccess { f ->
                        msg = Updater.install(ctx, f).fold({ null }, { "No se pudo abrir el instalador: ${it.message}" })
                    }.onFailure { msg = "No se pudo bajar: ${it.message}" }
                    busy = false
                }
            },
            // Beta 67: rojo cuando hay una versión nueva, para que se destaque.
            colors = if (l != null && r != null && r > l) ButtonDefaults.outlinedButtonColors(containerColor = Fb.Alerta, contentColor = Color.White)
            else ButtonDefaults.outlinedButtonColors(),
            modifier = modifier.focusRing(RoundedCornerShape(50)),
        ) {
            Text(
                when {
                    busy -> "Bajando…"
                    l == null -> "Instalar JustAnotherPlayer" + (r?.let { " (beta $it)" } ?: "")
                    r != null && r > l -> "Actualizar JustAnotherPlayer a beta $r"
                    checking -> "Buscando actualización…"
                    r != null -> "✓ JustAnotherPlayer" + (if (l > 0) " beta $l" else "") + " · al día"
                    else -> "JustAnotherPlayer" + (if (l > 0) " beta $l" else "") + " instalado · buscar actualización"
                },
            )
        }
        msg?.let { Text(it, color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall) }
        Text(
            when {
                l == null -> "Es el reproductor recomendado (del mismo autor). Si el video no trae subtítulos en tu idioma, Just traduce los que vienen adentro del archivo. También se baja de ${JustInstall.PAGE}"
                r != null && r > l -> "Tenés la beta $l. También se baja de ${JustInstall.PAGE}"
                else -> "Si el video no trae subtítulos en tu idioma, Just traduce los que vienen adentro del archivo. Just también se actualiza solo desde su propio menú."
            },
            color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
        )
    }
}
