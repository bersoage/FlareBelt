package app.flarebelt.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import kotlinx.coroutines.launch

/** El reproductor recomendado, del mismo autor. Link fijo: siempre la última beta (beta 29). */
object JustInstall {
    const val APK_URL = "https://github.com/bersoage/JustAnotherPlayer/releases/download/beta/JustAnotherPlayer.apk"
    const val PAGE = "github.com/bersoage/JustAnotherPlayer"
}

/**
 * Botón "Instalar / Actualizar JustAnotherPlayer": lo baja adentro de FlareBelt y abre el instalador de Android
 * (muchas teles no tienen navegador, así que un link solo no alcanza). Abajo, la dirección escrita.
 */
@Composable
fun JustInstallButton(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var installed by remember { mutableStateOf(Player.justInstalled) }
    var busy by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    // Al volver del instalador (o de Ajustes de Android) se vuelve a mirar si ya está.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) installed = Player.justInstalled }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Siempre el mismo botón: solo cambia el texto (si cambiara de tipo, el foco se escapa al menú).
        OutlinedButton(
            onClick = {
                if (busy) return@OutlinedButton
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
            modifier = modifier.focusRing(RoundedCornerShape(50)),
        ) { Text(if (busy) "Bajando…" else if (installed) "Actualizar JustAnotherPlayer" else "Instalar JustAnotherPlayer") }
        msg?.let { Text(it, color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall) }
        Text("También se baja de ${JustInstall.PAGE}", color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
    }
}
