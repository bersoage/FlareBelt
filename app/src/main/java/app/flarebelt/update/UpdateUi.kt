package app.flarebelt.update

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.flarebelt.ui.Fb
import app.flarebelt.ui.focusRing
import kotlinx.coroutines.launch

/** Estado del actualizador, compartido entre el aviso al abrir y el botón de Ajustes. */
class UpdateState {
    var latest by mutableStateOf<Release?>(null)
    var showDialog by mutableStateOf(false)
    var checking by mutableStateOf(false)
    var downloading by mutableStateOf(false)
    var progress by mutableStateOf(-1)
    /** Mensaje para mostrar debajo del botón "Buscar actualizaciones". */
    var message by mutableStateOf<String?>(null)

    /** Al abrir la app: si hay una beta nueva, avisa con la lista de cambios. */
    suspend fun checkOnStart() {
        if (Updater.installed == 0) return // versión de desarrollo
        val r = Updater.latest() ?: return
        latest = r
        if (r.beta > Updater.installed) showDialog = true
    }

    /** Botón "Buscar actualizaciones". */
    suspend fun checkNow() {
        checking = true; message = "Buscando…"
        val r = Updater.latest()
        checking = false
        when {
            r == null -> message = "No pude consultar GitHub. Fijate la conexión."
            Updater.installed == 0 -> { latest = r; message = "Versión de desarrollo. La última publicada es la beta ${r.beta}."; showDialog = true }
            r.beta > Updater.installed -> { latest = r; message = "Hay una beta nueva: ${r.beta}."; showDialog = true }
            else -> message = "Estás al día (beta ${Updater.installed})."
        }
    }

    suspend fun install(ctx: Context) {
        val r = latest ?: return
        if (!Updater.canInstall(ctx)) {
            message = "Permití que FlareBelt instale apps y volvé a tocar Actualizar (se hace una sola vez)."
            Updater.openInstallPermission(ctx)
            return
        }
        downloading = true; progress = -1
        val apk = Updater.download(ctx, r) { progress = it }
        downloading = false
        if (apk == null) { message = "No se pudo bajar la beta ${r.beta}. Probá de nuevo."; return }
        showDialog = false
        if (!Updater.install(ctx, apk)) message = "No se pudo abrir el instalador de Android."
    }
}

@Composable
fun UpdateDialog(state: UpdateState) {
    val r = state.latest
    if (!state.showDialog || r == null) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!state.downloading) state.showDialog = false },
        containerColor = Fb.Superficie,
        title = { Text("FlareBelt beta ${r.beta}", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column {
                Text(
                    if (Updater.installed > 0) "Tenés la beta ${Updater.installed}. Cambios de la nueva:" else "Cambios:",
                    color = Fb.Texto2,
                )
                Text(
                    r.notes.ifBlank { "Sin detalle de cambios." },
                    modifier = Modifier.padding(top = 8.dp).heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                )
                if (state.downloading) {
                    Text("Bajando…", color = Fb.Texto2, modifier = Modifier.padding(top = 12.dp))
                    if (state.progress >= 0) LinearProgressIndicator(progress = { state.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
                state.message?.takeIf { !state.downloading && it.startsWith("Permití") }?.let {
                    Text(it, color = Fb.Empezada, modifier = Modifier.padding(top = 12.dp))
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !state.downloading,
                modifier = Modifier.focusRing(),
                onClick = { scope.launch { state.install(ctx) } },
            ) { Text("Actualizar") }
        },
        dismissButton = {
            TextButton(
                enabled = !state.downloading,
                modifier = Modifier.focusRing(),
                onClick = { state.showDialog = false },
            ) { Text("Más tarde") }
        },
    )
}
