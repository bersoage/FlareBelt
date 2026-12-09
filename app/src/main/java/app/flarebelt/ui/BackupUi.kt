package app.flarebelt.ui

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
    var importing by remember { mutableStateOf(false) }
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
                OutlinedButton(
                    onClick = { importing = true },
                    modifier = Modifier.keep("bk/importar", "bk/restaurar").focusRing(RoundedCornerShape(50)),
                ) { Text("Importar desde otra carpeta") }
            }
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
    if (importing) ImportBackupDialog(sources, onClose = { importing = false })
}

/** Lista de backups para elegir y, después, Sí / No con el foco en No (pisa todo lo de la tele). */
@Composable
fun RestoreDialog(list: List<Backup.Found>, onClose: () -> Unit, title: String = "Restaurar un backup", picked: Backup.Found? = null) {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    var sure by remember { mutableStateOf<Backup.Found?>(picked) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val first = remember { FocusRequester() }
    if (sure == null && picked == null) {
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
            onNo = { if (picked != null) onClose() else sure = null },
        )
    }
    // Con uno ya elegido (Importar), el error se muestra aparte: la lista no se dibuja.
    if (picked != null && sure == null) error?.let { e ->
        AlertDialog(
            onDismissRequest = onClose, containerColor = Fb.Superficie,
            title = { Text("No se pudo restaurar", color = Fb.Texto) },
            text = { Text(e, color = Fb.Texto2) },
            confirmButton = { TextButton(onClick = onClose, modifier = Modifier.focusRing()) { Text("Entendido") } },
        )
    }
}

/** Tele recién reseteada: la carpeta que se acaba de agregar tiene backups. */
@Composable
fun BackupOfferDialog() {
    val list = Backup.offer ?: return
    RestoreDialog(list, onClose = { Backup.offer = null }, title = "Encontré backups de FlareBelt en esta carpeta")
}

/** Un lugar donde buscar un backup: la memoria de la tele, un USB o una carpeta de la PC. */
private class Place(val label: String, val open: () -> app.flarebelt.scan.SourceFs)

/**
 * Ajustes › Backup › «Importar desde otra carpeta» (beta 94, pedido de Ber): un .zip de cualquier carpeta.
 * Arriba, el selector de archivos de Android si el aparato lo tiene (en el celular sí; en muchas teles no).
 * Abajo, un explorador propio: memoria de la tele, USB y las carpetas de la PC ya agregadas.
 */
@Composable
fun ImportBackupDialog(sources: List<SourceRow>, onClose: () -> Unit) {
    val ctx = LocalContext.current.applicationContext
    var picked by remember { mutableStateOf<Backup.Found?>(null) }
    var place by remember { mutableStateOf<Place?>(null) }
    var path by remember { mutableStateOf("") }
    var listing by remember { mutableStateOf<Pair<List<String>, List<app.flarebelt.scan.Listed>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var fs by remember { mutableStateOf<app.flarebelt.scan.SourceFs?>(null) }
    val first = remember { FocusRequester() }

    val canSystem = remember {
        android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT).addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*")
            .resolveActivity(ctx.packageManager) != null
    }
    val system = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val name = runCatching {
                ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull() ?: "backup.zip"
            picked = Backup.Found("el archivo elegido", name, 0) {
                ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: throw java.io.IOException("No se pudo abrir el archivo")
            }
        }
    }

    val places = remember(sources) {
        app.flarebelt.scan.Volumes.list(ctx).map { v ->
            Place((if (v.usb) "🔌  " else "📺  ") + v.name) { app.flarebelt.scan.LocalFs(v.dir) }
        } + sources.filter { it.kind == "smb" }.map { s -> Place("🖧  ${s.name}") { app.flarebelt.scan.Library.open(s) } }
    }

    // Abre el lugar elegido y lista la carpeta (subcarpetas y .zip).
    LaunchedEffect(place, path) {
        val p = place ?: return@LaunchedEffect
        listing = null; error = null
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val f = fs ?: p.open().also { fs = it }
                val (dirs, files) = f.listAll(path)
                dirs to files.filter { it.path.endsWith(".zip", ignoreCase = true) }.sortedByDescending { it.modified }
            }.onSuccess { listing = it }.onFailure { error = app.flarebelt.scan.Library.friendly(it) }
        }
    }
    androidx.compose.runtime.DisposableEffect(place) {
        onDispose { fs?.let { f -> Thread { runCatching { f.close() } }.start() }; fs = null }
    }
    LaunchedEffect(place, path, listing != null || error != null) { withFrameNanos { }; withFrameNanos { }; runCatching { first.requestFocus() } }

    picked?.let { f ->
        RestoreDialog(emptyList(), onClose = { picked = null }, picked = f)
        return
    }

    AlertDialog(
        onDismissRequest = onClose, containerColor = Fb.Superficie,
        title = { Text("Importar un backup", color = Fb.Texto) },
        text = {
            Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val p = place
                if (p == null) {
                    var firstSet = false
                    fun mod(): Modifier = if (!firstSet) { firstSet = true; Modifier.focusRequester(first) } else Modifier
                    if (canSystem) {
                        TextButton(onClick = { system.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                            modifier = mod().fillMaxWidth().focusRing()) { Text("📂  Elegir el archivo con Android…", modifier = Modifier.fillMaxWidth()) }
                    }
                    Text("O buscalo en:", color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
                    places.forEach { pl ->
                        TextButton(onClick = { place = pl; path = "" }, modifier = mod().fillMaxWidth().focusRing()) { Text(pl.label, modifier = Modifier.fillMaxWidth()) }
                    }
                    if (places.isEmpty() && !canSystem) Text("No encontré dónde buscar: enchufá un USB o agregá una carpeta de la PC en Index.", color = Fb.Texto2)
                } else {
                    Text(p.label + if (path.isEmpty()) "" else " / " + path.replace("/", " / "), color = Fb.AcentoSuave)
                    TextButton(
                        onClick = { if (path.isEmpty()) place = null else path = path.substringBeforeLast('/', "") },
                        modifier = Modifier.focusRequester(first).fillMaxWidth().focusRing(),
                    ) { Text("⬆  " + if (path.isEmpty()) "Volver a los lugares" else "Subir", modifier = Modifier.fillMaxWidth()) }
                    val l = listing
                    when {
                        error != null -> Text(error!!, color = Fb.Empezada)
                        l == null -> androidx.compose.material3.CircularProgressIndicator(color = Fb.Acento)
                        else -> {
                            l.second.forEach { z ->
                                val n = z.path.substringAfterLast('/')
                                TextButton(onClick = {
                                    val f = fs ?: return@TextButton
                                    picked = Backup.Found("«${p.label.drop(3)}»", n, z.modified) { f.read(z.path, 0, z.size.toInt()) }
                                }, modifier = Modifier.fillMaxWidth().focusRing()) {
                                    Text("🗜  $n" + if (z.modified > 0) " · " + dia.format(Date(z.modified)) else "", modifier = Modifier.fillMaxWidth())
                                }
                            }
                            l.first.forEach { d ->
                                TextButton(onClick = { path = d }, modifier = Modifier.fillMaxWidth().focusRing()) {
                                    Text("📁  " + d.substringAfterLast('/'), modifier = Modifier.fillMaxWidth())
                                }
                            }
                            if (l.first.isEmpty() && l.second.isEmpty()) Text("No hay subcarpetas ni archivos .zip acá.", color = Fb.Texto2)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose, modifier = Modifier.focusRing()) { Text("Cancelar") } },
    )
}
