package app.flarebelt.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.flarebelt.data.SourceRow
import app.flarebelt.scan.Backup
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dia = SimpleDateFormat("d/M/yyyy HH:mm", Locale("es"))

/** Ajustes › Backup (beta 61). Siempre los mismos botones (solo cambia el texto): el foco no se va al menú. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun BackupCard(sources: List<SourceRow>) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var looking by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<List<Backup.Found>?>(null) }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "Backup ZIP" }
            found = listOf(Backup.Found("archivo elegido", name, 0) {
                ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw java.io.IOException("Android no pudo abrir el archivo")
            })
        }
    }
    val smb = sources.filter { it.kind == "smb" }
    @Suppress("UNUSED_VARIABLE") val changed = Backup.targetChanged
    val target = Backup.target(ctx, sources)
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Backup", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                "Guarda todo: fuentes, PCs con su IP, usuario y contraseña, la sesión de Simkl, lo visto, correcciones, carpetas asignadas, " +
                    "excluidos, imágenes elegidas y ajustes. Tiene las contraseñas: guardalo en un lugar tuyo.",
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { if (!busy) scope.launch { busy = true; Backup.exportNow(ctx); busy = false } },
                    modifier = Modifier.keep("bk/exportar").focusRing(RoundedCornerShape(50)),
                ) { Text(if (busy) "Guardando…" else "Hacer backup ahora") }
                OutlinedButton(
                    onClick = { if (!looking) scope.launch { looking = true; found = Backup.findAll(); looking = false } },
                    modifier = Modifier.keep("bk/restaurar", "bk/exportar").focusRing(RoundedCornerShape(50)),
                ) { Text(if (looking) "Buscando backups…" else "Restaurar un backup") }
            }
            OutlinedButton(
                onClick = {
                    try {
                        openBackup.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed"))
                    } catch (_: ActivityNotFoundException) {
                        Backup.status = "Este dispositivo no tiene selector de archivos. Buscá el backup desde una fuente de la PC."
                    }
                },
                modifier = Modifier.keep("bk/archivo", "bk/restaurar").focusRing(RoundedCornerShape(50)),
            ) { Text("Importar backup ZIP") }
            Text("Copia automática, una vez por día (quedan las últimas 7), en la carpeta «${Backup.DIR}» de:", color = Fb.Texto2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ChoiceButton("Ninguna", target == null) { Backup.choose(ctx, 0) }
                smb.forEach { s -> ChoiceButton(s.name, target?.id == s.id) { Backup.choose(ctx, s.id) } }
            }
            if (smb.isEmpty()) Text("Agregá una carpeta de la PC en Index para tener la copia automática fuera de la tele.", color = Fb.Texto2,
                style = MaterialTheme.typography.bodySmall)
            Text(
                (if (Backup.lastCopy > 0) "Último backup: ${dia.format(Date(Backup.lastCopy))}." else "Todavía no se hizo ningún backup.") +
                    " En la tele queda en Documentos/FlareBelt.",
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            Backup.status?.let { Text(it, color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall) }
        }
    }
    found?.let { list -> RestoreDialog(list, onClose = { found = null }) }
}

/** Lista de backups para elegir y, después, Sí / No con el foco en No (pisa todo lo de la tele). */
@Composable
fun RestoreDialog(list: List<Backup.Found>, onClose: () -> Unit, title: String = "Restaurar un backup") {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var sure by remember { mutableStateOf<Backup.Found?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    if (sure == null) {
        LaunchedEffect(Unit) { withFrameNanos { }; withFrameNanos { }; runCatching { first.requestFocus() } }
        AlertDialog(
            onDismissRequest = onClose, containerColor = Fb.Superficie,
            title = { Text(title, color = Fb.Texto) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (list.isEmpty()) Text("No encontré backups en la tele (Documentos/FlareBelt) ni en la carpeta «${Backup.DIR}» de las fuentes de la PC.", color = Fb.Texto2)
                    list.forEachIndexed { i, f ->
                        TextButton(
                            onClick = { sure = f },
                            modifier = (if (i == 0) Modifier.focusRequester(first) else Modifier).fillMaxWidth().focusRing(),
                        ) { Text("${if (f.date > 0) dia.format(Date(f.date)) else f.name} · ${f.where}", modifier = Modifier.fillMaxWidth()) }
                    }
                    error?.let { Text(it, color = Fb.Empezada) }
                }
            },
            confirmButton = {
                TextButton(onClick = onClose, modifier = (if (list.isEmpty()) Modifier.focusRequester(first) else Modifier).focusRing()) { Text("Cancelar") }
            },
        )
    }
    sure?.let { f ->
        Ask(
            "Se reemplaza todo lo de esta tele (fuentes, lo visto, Simkl, ajustes) por lo del backup del " +
                "${if (f.date > 0) dia.format(Date(f.date)) else f.name}. La app se reinicia sola.",
            if (working) "Restaurando…" else "Sí, restaurar", "No",
            title = "¿Restaurar este backup?",
            danger = true,
            onYes = {
                if (!working) scope.launch {
                    working = true
                    error = Backup.restore(ctx, f)
                    working = false
                    sure = null
                }
            },
            onNo = { sure = null },
        )
    }
}

/** Tele recién reseteada: la carpeta que se acaba de agregar tiene backups. */
@Composable
fun BackupOfferDialog() {
    val list = Backup.offer ?: return
    RestoreDialog(list, onClose = { Backup.offer = null }, title = "Encontré backups de FlareBelt en esta carpeta")
}
