package app.flarebelt.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.input.ImeAction
import kotlinx.coroutines.delay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.flarebelt.data.SourceRow
import app.flarebelt.diag.Crash
import app.flarebelt.scan.Library
import app.flarebelt.scan.LocalFs
import app.flarebelt.scan.MissingAsk
import app.flarebelt.scan.SmbBrowser
import app.flarebelt.scan.SourceFs
import app.flarebelt.scan.Volume
import app.flarebelt.scan.Volumes
import app.flarebelt.scan.joinPath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface Dlg {
    data object NoPermission : Dlg
    data object PickVolume : Dlg
    data class BrowseLocal(val vol: Volume) : Dlg
    data class SmbForm(val edit: SourceRow?) : Dlg
    data class BrowseSmb(val form: SourceRow, val fs: SmbBrowser) : Dlg
    data class Remove(val s: SourceRow) : Dlg
    data object Clean : Dlg
}

private fun kindLabel(k: String) = when (k) { "smb" -> "Carpeta de Windows"; "usb" -> "USB"; else -> "Memoria de la tele" }
private val fecha = SimpleDateFormat("dd/MM HH:mm", Locale("es"))

/** Ajustes → Fuentes de video. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourcesCard(sources: List<SourceRow>, counts: Map<Long, Int>) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var dlg by remember { mutableStateOf<Dlg?>(null) }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        dlg = if (ok || Volumes.canRead(ctx)) Dlg.PickVolume else Dlg.NoPermission
    }
    val busy = Library.status != null

    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Fuentes de video", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            if (sources.isEmpty()) Text(
                "Todavía no agregaste ninguna. Podés sumar carpetas de la memoria de la tele, de un USB o de una carpeta compartida de Windows.",
                color = Fb.Texto2,
            )
            sources.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, color = Fb.Texto, fontWeight = FontWeight.SemiBold)
                        val estado = if (s.connected) "Conectada" else "Desconectada"
                        val detalle = buildList {
                            add(kindLabel(s.kind)); add(estado); add("${counts[s.id] ?: 0} videos")
                            if (s.lastScan > 0) add("escaneada ${fecha.format(Date(s.lastScan))}")
                        }.joinToString(" · ")
                        Text(detalle, color = if (s.connected) Fb.Texto2 else Fb.Empezada, style = MaterialTheme.typography.bodySmall)
                        if (s.lastError.isNotBlank()) Text(s.lastError, color = Fb.Empezada, style = MaterialTheme.typography.bodySmall)
                    }
                    if (s.kind == "smb") TextButton(onClick = { dlg = Dlg.SmbForm(s) }, modifier = Modifier.focusRing(RoundedCornerShape(50))) { Text("Editar") }
                    TextButton(onClick = { dlg = Dlg.Remove(s) }, modifier = Modifier.focusRing(RoundedCornerShape(50))) { Text("Quitar") }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { if (Volumes.canRead(ctx)) dlg = Dlg.PickVolume else perm.launch(Volumes.readPermission) },
                    colors = ButtonDefaults.buttonColors(containerColor = Fb.Acento, contentColor = Color.White),
                    modifier = Modifier.focusRing(RoundedCornerShape(50)),
                ) { Text("Agregar de la tele o USB") }
                Button(
                    onClick = { dlg = Dlg.SmbForm(null) },
                    colors = ButtonDefaults.buttonColors(containerColor = Fb.Acento, contentColor = Color.White),
                    modifier = Modifier.focusRing(RoundedCornerShape(50)),
                ) { Text("Agregar carpeta de Windows") }
                if (sources.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { scope.launch { Library.scanAll(clean = false) } }, enabled = !busy,
                        modifier = Modifier.focusRing(RoundedCornerShape(50)),
                    ) { Text("Escanear ahora") }
                    OutlinedButton(
                        onClick = { dlg = Dlg.Clean }, enabled = !busy,
                        modifier = Modifier.focusRing(RoundedCornerShape(50)),
                    ) { Text("Reindexar y limpiar") }
                }
            }
            Library.status?.let {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(Modifier.padding(2.dp), strokeWidth = 2.dp, color = Fb.Acento)
                    Text(it, color = Fb.Texto2)
                }
            } ?: Library.summary?.let { Text(it, color = Fb.Texto2) }
        }
    }

    when (val d = dlg) {
        null -> {}
        Dlg.NoPermission -> AlertDialog(
            onDismissRequest = { dlg = null }, containerColor = Fb.Superficie,
            title = { Text("Falta el permiso") },
            text = { Text("FlareBelt necesita permiso para leer los videos. Si Android no te lo preguntó, activá \"Acceso a todos los archivos\" (o los permisos de la app) y volvé.") },
            confirmButton = { TextButton(onClick = { Volumes.openAllFilesAccess(ctx); dlg = null }, modifier = Modifier.focusRing()) { Text("Abrir permisos") } },
            dismissButton = { TextButton(onClick = { dlg = null }, modifier = Modifier.focusRing()) { Text("Cancelar") } },
        )
        Dlg.PickVolume -> {
            val vols = remember { Volumes.list(ctx) }
            AlertDialog(
                onDismissRequest = { dlg = null }, containerColor = Fb.Superficie,
                title = { Text("¿De dónde?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (vols.isEmpty()) Text("No encuentro ninguna memoria ni USB.", color = Fb.Texto2)
                        vols.forEach { v ->
                            PickRow((if (v.usb) "USB · " else "Memoria de la tele · ") + v.name) { dlg = Dlg.BrowseLocal(v) }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = { dlg = null }, modifier = Modifier.focusRing()) { Text("Cancelar") } },
            )
        }
        is Dlg.BrowseLocal -> FolderBrowser(
            title = d.vol.name,
            open = { LocalFs(d.vol.dir) },
            closeOnDismiss = true,
            rootPickable = true,
            start = "",
            onCancel = { dlg = null },
            onPick = { rel ->
                dlg = null
                scope.launch {
                    val id = Library.addSource(
                        SourceRow(
                            kind = if (d.vol.usb) "usb" else "local",
                            name = d.vol.name + " · " + rel.ifEmpty { "todo" }.substringAfterLast('/'),
                            volume = d.vol.id, root = rel,
                        ),
                    )
                    Library.scanAll(clean = false, only = id)
                }
            },
        )
        is Dlg.SmbForm -> SmbFormDialog(d.edit, onCancel = { dlg = null }, onSaved = { dlg = null }, onBrowse = { form, fs -> dlg = Dlg.BrowseSmb(form, fs) })
        is Dlg.BrowseSmb -> FolderBrowser(
            title = "\\\\${d.form.host}",
            open = { d.fs },
            closeOnDismiss = true,
            rootPickable = false,
            start = joinPath(d.form.share, d.form.root),
            onCancel = { dlg = null },
            onPick = { rel ->
                dlg = null
                scope.launch {
                    val share = rel.substringBefore('/')
                    val root = rel.substringAfter('/', "")
                    val auto = share + if (root.isEmpty()) "" else " · " + root.substringAfterLast('/')
                    val keepName = d.form.id != 0L && d.form.share == share && d.form.root == root
                    val s = d.form.copy(share = share, root = root, name = if (keepName && d.form.name.isNotBlank()) d.form.name else auto)
                    val id = if (s.id == 0L) Library.addSource(s) else { Library.updateSource(s); s.id }
                    Library.scanAll(clean = false, only = id)
                }
            },
        )
        is Dlg.Remove -> AlertDialog(
            onDismissRequest = { dlg = null }, containerColor = Fb.Superficie,
            title = { Text("¿Quitar «${d.s.name}»?") },
            text = { Text("Se saca la fuente y sus ${counts[d.s.id] ?: 0} videos del índice. Los archivos no se tocan.") },
            confirmButton = { TextButton(onClick = { scope.launch { Library.removeSource(d.s) }; dlg = null }, modifier = Modifier.focusRing()) { Text("Quitar") } },
            dismissButton = { TextButton(onClick = { dlg = null }, modifier = Modifier.focusRing()) { Text("Cancelar") } },
        )
        Dlg.Clean -> AlertDialog(
            onDismissRequest = { dlg = null }, containerColor = Fb.Superficie,
            title = { Text("Reindexar y limpiar") },
            text = {
                Text(
                    "Primero hago un backup del índice. Después saco, sin preguntar, lo que ya no está, " +
                        "pero solo en las fuentes conectadas ahora. Si alguna no responde, en esa no limpio nada y te aviso.",
                )
            },
            confirmButton = { TextButton(onClick = { scope.launch { Library.scanAll(clean = true) }; dlg = null }, modifier = Modifier.focusRing()) { Text("Dale") } },
            dismissButton = { TextButton(onClick = { dlg = null }, modifier = Modifier.focusRing()) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun PickRow(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Fb.Texto,
        modifier = Modifier.fillMaxWidth().focusRing(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

/** Selector de carpetas propio: muchas Android TV no traen el del sistema. */
@Composable
private fun FolderBrowser(
    title: String,
    open: () -> SourceFs,
    closeOnDismiss: Boolean,
    rootPickable: Boolean,
    start: String,
    onCancel: () -> Unit,
    onPick: (String) -> Unit,
) {
    var fs by remember { mutableStateOf<SourceFs?>(null) }
    var path by remember { mutableStateOf(start) }
    var dirs by remember { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var picked by remember { mutableStateOf(false) }

    LaunchedEffect(path) {
        dirs = null; error = null
        withContext(Dispatchers.IO) {
            runCatching {
                val f = fs ?: open().also { fs = it }
                f.listDirs(path)
            }.onSuccess { dirs = it }.onFailure { error = Library.friendly(it) }
        }
    }
    DisposableEffect(Unit) { onDispose { if (closeOnDismiss) fs?.let { f -> Thread { runCatching { f.close() } }.start() } } }

    AlertDialog(
        onDismissRequest = onCancel, containerColor = Fb.Superficie,
        title = { Text(if (!rootPickable && path.isEmpty()) "Carpetas compartidas" else "Elegí la carpeta") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title + if (path.isEmpty()) "" else " / " + path.replace("/", " / "), color = Fb.AcentoSuave)
                when {
                    error != null -> Column {
                        Text(error!!, color = Fb.Empezada)
                        if (path.isNotEmpty()) PickRow("⬆  Subir") { path = path.substringBeforeLast('/', "") }
                    }
                    dirs == null -> CircularProgressIndicator(color = Fb.Acento)
                    else -> LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        if (path.isNotEmpty()) item { PickRow("⬆  Subir") { path = path.substringBeforeLast('/', "") } }
                        if (dirs!!.isEmpty()) item {
                            Text(
                                if (!rootPickable && path.isEmpty()) "Esta PC no comparte ninguna carpeta (o el usuario no puede verlas)." else "No hay subcarpetas.",
                                color = Fb.Texto2, modifier = Modifier.padding(12.dp),
                            )
                        }
                        items(dirs!!) { d ->
                            // Como NOVA: entrar a explorarla o indexarla directamente.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { PickRow((if (!rootPickable && path.isEmpty()) "🖧  " else "📁  ") + d) { path = joinPath(path, d) } }
                                TextButton(
                                    enabled = !picked,
                                    onClick = { picked = true; onPick(joinPath(path, d)) },
                                    modifier = Modifier.focusRing(RoundedCornerShape(50)),
                                ) { Text("Indexar") }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = error == null && dirs != null && !picked && (rootPickable || path.isNotEmpty()),
                onClick = { picked = true; onPick(path) },
                modifier = Modifier.focusRing(),
            ) { Text("Indexar esta carpeta") }
        },
        dismissButton = { TextButton(onClick = onCancel, modifier = Modifier.focusRing()) { Text("Cancelar") } },
    )
}

/** Datos de la carpeta compartida de Windows. Editar sirve si cambia la IP de la PC: no se pierde nada. */
@Composable
private fun SmbFormDialog(
    edit: SourceRow?,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    onBrowse: (SourceRow, SmbBrowser) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var host by remember { mutableStateOf(edit?.host ?: "") }
    var user by remember { mutableStateOf(edit?.user ?: "") }
    var pass by remember { mutableStateOf(edit?.password ?: "") }
    var name by remember { mutableStateOf(edit?.name ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }

    val fHost = remember { FocusRequester() }
    var input by remember { mutableStateOf<Input?>(null) }
    LaunchedEffect(Unit) { delay(150); runCatching { fHost.requestFocus() } }

    fun form() = (edit ?: SourceRow(kind = "smb", name = "")).copy(
        host = host.trim().trimStart('\\', '/'), user = user.trim(), password = pass, name = name.trim(),
    )

    AlertDialog(
        onDismissRequest = { if (!working) onCancel() }, containerColor = Fb.Superficie,
        title = { Text(if (edit == null) "PC con Windows" else "Editar «${edit.name}»") },
        text = {
            // Sin campos de texto en el cartel (en la tele se enciman al abrirse el teclado):
            // cada renglón abre su propio cartelito con un solo campo.
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ValueRow("IP o nombre de la PC", host, me = fHost) { input = Input("IP o nombre de la PC", host, KeyboardType.Uri, false) { host = it } }
                ValueRow("Usuario", user.ifEmpty { "(sin usuario)" }) { input = Input("Usuario (vacío = sin usuario)", user, KeyboardType.Email, false) { user = it } }
                ValueRow("Contraseña", if (pass.isEmpty()) "(sin contraseña)" else "•".repeat(pass.length)) { input = Input("Contraseña", pass, KeyboardType.Password, true) { pass = it } }
                if (edit != null) ValueRow("Nombre en FlareBelt", name) { input = Input("Nombre en FlareBelt", name, KeyboardType.Text, false) { name = it } }
                Text(
                    "Con cuenta de Microsoft, el usuario es tu mail y la contraseña la de esa cuenta.",
                    color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
                )
                error?.let { Text(it, color = Fb.Empezada) }
                if (working) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = Fb.Acento)
                    Text("Conectando con la PC…", color = Fb.Texto2)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !working && host.isNotBlank(),
                modifier = Modifier.focusRing(),
                onClick = {
                    working = true; error = null
                    val f = form()
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { SmbBrowser(f.host, f.user, f.password) } }
                        working = false
                        r.onSuccess { onBrowse(f, it) }.onFailure {
                            error = Library.friendly(it) + "\n(" + it.javaClass.simpleName + ")"
                            runCatching { Crash.save(ctx, "Error al conectar con la PC (no se cerró)", it) }
                        }
                    }
                },
            ) { Text(if (edit == null) "Buscar carpetas compartidas" else "Cambiar carpeta") }
        },
        dismissButton = {
            Row {
                if (edit != null) TextButton(
                    enabled = !working && host.isNotBlank(),
                    modifier = Modifier.focusRing(),
                    onClick = {
                        val f = form().let { it.copy(name = it.name.ifBlank { edit.name }) }
                        scope.launch { Library.updateSource(f); onSaved(); Library.scanAll(clean = false, only = f.id) }
                    },
                ) { Text("Guardar") }
                TextButton(enabled = !working, onClick = onCancel, modifier = Modifier.focusRing()) { Text("Cancelar") }
            }
        },
    )
    input?.let { i -> InputDialog(i) { input = null } }
}

/** Un dato a editar en su propio cartelito. */
private class Input(val label: String, val value: String, val type: KeyboardType, val password: Boolean, val onOk: (String) -> Unit)

/** Renglón que muestra un dato; con OK se edita. */
@Composable
private fun ValueRow(label: String, value: String, me: FocusRequester? = null, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (me != null) Modifier.focusRequester(me) else Modifier)
            .focusRing(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(label, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        Text(value.ifEmpty { "—" }, color = Fb.Texto)
    }
}

/** Un solo campo de texto: en la tele es lo único que anda bien con el teclado en pantalla. */
@Composable
private fun InputDialog(i: Input, onClose: () -> Unit) {
    var v by remember { mutableStateOf(i.value) }
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { f.requestFocus() } }
    AlertDialog(
        onDismissRequest = onClose, containerColor = Fb.Superficie,
        title = { Text(i.label) },
        text = {
            OutlinedTextField(
                value = v, onValueChange = { v = it }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = i.type, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { i.onOk(v.trim().takeIf { !i.password } ?: v); onClose() }),
                visualTransformation = if (i.password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                modifier = Modifier.fillMaxWidth().focusRequester(f),
            )
        },
        confirmButton = { TextButton(onClick = { i.onOk(if (i.password) v else v.trim()); onClose() }, modifier = Modifier.focusRing()) { Text("Aceptar") } },
        dismissButton = { TextButton(onClick = onClose, modifier = Modifier.focusRing()) { Text("Cancelar") } },
    )
}

/** Pregunta antes de sacar del índice lo que falta (escaneo automático). */
@Composable
fun MissingDialog(a: MissingAsk) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = {}, containerColor = Fb.Superficie,
        title = { Text(if (a.wholeFolder) "No está la carpeta de «${a.sourceName}»" else "Faltan ${a.ids.size} videos en «${a.sourceName}»") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (a.wholeFolder) "La fuente responde pero la carpeta no aparece. ¿Puede ser un disco desenchufado? ¿Saco sus ${a.ids.size} videos del índice?"
                    else "Están en el índice pero ya no aparecen en la carpeta. ¿Los saco?",
                    color = Fb.Texto2,
                )
                if (!a.wholeFolder) LazyColumn(Modifier.heightIn(max = 200.dp)) {
                    items(a.names.take(50)) { Text("• $it", color = Fb.Texto) }
                    if (a.names.size > 50) item { Text("… y ${a.names.size - 50} más", color = Fb.Texto2) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { scope.launch { Library.answer(a, remove = true) } }, modifier = Modifier.focusRing()) { Text("Sacarlos") } },
        dismissButton = { TextButton(onClick = { scope.launch { Library.answer(a, remove = false) } }, modifier = Modifier.focusRing()) { Text("Dejarlos") } },
    )
}
