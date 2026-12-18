package app.flarebelt.ui

import app.flarebelt.R
import app.flarebelt.t

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.SdCard
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Usb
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
import app.flarebelt.data.PcRow
import app.flarebelt.data.SourceRow
import app.flarebelt.scan.Discover
import app.flarebelt.scan.FoundPc
import androidx.compose.foundation.border
import app.flarebelt.diag.Crash
import app.flarebelt.scan.Library
import app.flarebelt.scan.LocalFs
import app.flarebelt.scan.MissingAsk
import app.flarebelt.scan.SmbBrowser
import app.flarebelt.scan.SourceFs
import app.flarebelt.scan.Volume
import app.flarebelt.scan.Volumes
import app.flarebelt.scan.joinPath
import app.flarebelt.scan.overlapping
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal sealed interface Dlg {
    data object NoPermission : Dlg
    data object PickVolume : Dlg
    data class BrowseLocal(val vol: Volume) : Dlg
    data object Discover : Dlg
    data class PcForm(val edit: PcRow?, val host: String = "", val name: String = "") : Dlg
    data class Connecting(val pc: PcRow) : Dlg
    data class BrowsePc(val pc: PcRow, val fs: SmbBrowser) : Dlg
    data class Error(val msg: String) : Dlg
    data class Remove(val s: SourceRow) : Dlg
    data class RemovePc(val pc: PcRow, val folders: Int) : Dlg
    data object Clean : Dlg
    /** La carpeta [row] se pisa con [other]: [inside] = queda adentro de esa. */
    data class Nested(val row: SourceRow, val other: SourceRow, val inside: Boolean) : Dlg
}

private val fecha get() = SimpleDateFormat("dd/MM HH:mm", app.flarebelt.Lang.locale())
private val btnRound = RoundedCornerShape(50)

/**
 * Beta 111: para abrir los diálogos de las fuentes desde otra pantalla (la bienvenida de Inicio y el aviso de USB nuevo).
 * [request]: "local" (¿De dónde?), "pc" (buscar PCs), "all:<volumen>" (indexar el volumen entero) o "pick:<volumen>".
 */
class SourceFlow {
    internal var dlg by mutableStateOf<Dlg?>(null)
    var request by mutableStateOf<String?>(null)
}

/** Index → Fuentes de video: memoria de la tele y USB, y PCs en red con sus carpetas. [showCard] = false: solo los diálogos. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SourcesCard(sources: List<SourceRow>, pcs: List<PcRow>, counts: Map<Long, Int>, flow: SourceFlow = remember { SourceFlow() }, showCard: Boolean = true) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var dlg by flow::dlg
    // Beta 109: en el teléfono es «Memoria del teléfono», no «de la tele».
    val onTv = remember {
        ctx.getSystemService(android.app.UiModeManager::class.java)?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION ||
            ctx.packageManager.hasSystemFeature("android.software.leanback")
    }
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        dlg = if (ok || Volumes.canRead(ctx)) Dlg.PickVolume else Dlg.NoPermission
    }
    val busy = Library.scanning
    val local = sources.filter { it.kind != "smb" }
    val smb = sources.filter { it.kind == "smb" }
    val orphans = smb.filter { s -> pcs.none { it.id == s.pcId } }
    val close: () -> Unit = { dlg = null }
    // Beta 40: si la carpeta nueva se pisa con una ya indexada (adentro o afuera), primero se avisa.
    val add: (SourceRow) -> Unit = { row ->
        val o = overlapping(row, sources)
        if (o != null) dlg = Dlg.Nested(row, o.first, o.second)
        else scope.launch { val id = Library.addSource(row); app.flarebelt.scan.Backup.checkNewSource(Library.app, id); Library.scanAll(clean = false, only = id) }
    }
    // Pedidos desde Inicio (beta 111). Sin permiso para leer videos, primero se pide.
    LaunchedEffect(flow.request) {
        val req = flow.request ?: return@LaunchedEffect
        flow.request = null
        val vol = req.substringAfter(':', "").takeIf { it.isNotEmpty() }?.let { id -> Volumes.list(ctx).firstOrNull { it.id == id } }
        when {
            req == "pc" -> dlg = Dlg.Discover
            !Volumes.canRead(ctx) -> perm.launch(Volumes.readPermission)
            req.startsWith("all:") && vol != null -> add(SourceRow(kind = if (vol.usb) "usb" else "local", name = vol.name + t(R.string.all_suffix), volume = vol.id, root = ""))
            req.startsWith("pick:") && vol != null -> dlg = Dlg.BrowseLocal(vol)
            else -> dlg = Dlg.PickVolume
        }
    }

    if (showCard) Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(t(R.string.video_sources), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)

            // Memoria de la tele y USB
            Text(if (onTv) t(R.string.tv_storage_usb) else t(R.string.phone_storage_usb), color = Fb.AcentoSuave, fontWeight = FontWeight.SemiBold)
            if (local.isEmpty()) Text(t(R.string.no_folders_yet), color = Fb.Texto2)
            // Beta 135 (Ber): los botones de cada carpeta van a la derecha y los de agregar a la izquierda; con
            // arriba/abajo el control los salteaba. Se encadenan a mano: agregar ↔ Explorar de la carpeta vecina.
            val lastLocal = remember { FocusRequester() }
            val firstSmb = remember { FocusRequester() }
            val firstPcSmb = pcs.firstOrNull()?.let { pc -> smb.any { it.pcId == pc.id } } == true
            local.forEachIndexed { i, s -> SourceLine(s, counts, if (i == local.lastIndex) lastLocal else null) { dlg = Dlg.Remove(s) } }
            val fsA = rememberFill()
            Button(
                onClick = { if (Volumes.canRead(ctx)) dlg = Dlg.PickVolume else perm.launch(Volumes.readPermission) },
                colors = fillColors(fsA),
                modifier = Modifier.focusProperties {
                    if (local.isNotEmpty()) up = lastLocal
                    if (firstPcSmb) down = firstSmb
                }.fillFocus(fsA).focusRing(btnRound),
            ) { Text(if (onTv) t(R.string.add_from_tv) else t(R.string.add_from_phone)) }

            // PCs en red
            Text(t(R.string.network_pcs), color = Fb.AcentoSuave, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp))
            if (pcs.isEmpty() && orphans.isEmpty()) Text(t(R.string.no_pcs_yet), color = Fb.Texto2)
            pcs.forEachIndexed { pi, pc ->
                val mine = smb.filter { it.pcId == pc.id }
                val lastMine = remember(pc.id) { FocusRequester() }
                Column(
                    Modifier.fillMaxWidth().border(1.dp, Fb.Linea2, RoundedCornerShape(14.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("🖥  " + pc.name, color = Fb.Texto, fontWeight = FontWeight.SemiBold)
                    Text(
                        listOf(pc.host, if (pc.user.isBlank()) t(R.string.no_user) else t(R.string.user_x, pc.user)).joinToString(" · "),
                        color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
                    )
                    if (mine.isEmpty()) Text(t(R.string.no_indexed_folders), color = Fb.Texto2)
                    mine.forEachIndexed { i, s ->
                        SourceLine(
                            s, counts,
                            explore = if (i == mine.lastIndex) lastMine else null,
                            exploreFirst = if (pi == 0 && i == 0) firstSmb else null,
                        ) { dlg = Dlg.Remove(s) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val fsC = rememberFill()
                        Button(
                            onClick = { dlg = Dlg.Connecting(pc) },
                            colors = fillColors(fsC),
                            modifier = Modifier.focusProperties { if (mine.isNotEmpty()) up = lastMine }
                                .fillFocus(fsC).focusRing(btnRound),
                        ) { Text(t(R.string.add_folder)) }
                        OutlinedButton(onClick = { dlg = Dlg.PcForm(pc) }, modifier = Modifier.focusRing(btnRound)) { Text(t(R.string.edit_pc)) }
                        OutlinedButton(onClick = { dlg = Dlg.RemovePc(pc, mine.size) }, modifier = Modifier.focusRing(btnRound)) { Text(t(R.string.remove_pc)) }
                    }
                }
            }
            orphans.forEach { s -> SourceLine(s, counts) { dlg = Dlg.Remove(s) } }
            val fsD = rememberFill()
            Button(
                onClick = { dlg = Dlg.Discover },
                colors = fillColors(fsD),
                modifier = Modifier.fillFocus(fsD).focusRing(btnRound),
            ) { Text(t(R.string.add_network_pc)) }

            if (sources.isNotEmpty()) FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(onClick = { if (!busy) scope.launch { Library.scanAll(clean = false) } }, modifier = Modifier.focusRing(btnRound)) { Text(if (busy) t(R.string.scanning) else t(R.string.scan_now)) }
                OutlinedButton(onClick = { if (!busy) dlg = Dlg.Clean }, modifier = Modifier.focusRing(btnRound)) { Text(t(R.string.reindex_clean)) }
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
        Dlg.NoPermission -> SimpleDialog(
            t(R.string.permission_missing),
            t(R.string.permission_text),
            ok = t(R.string.open_permissions), onOk = { Volumes.openAllFilesAccess(ctx); close() }, onCancel = close,
        )
        Dlg.PickVolume -> {
            val vols = remember { Volumes.list(ctx) }
            AlertDialog(
                onDismissRequest = close, containerColor = Fb.Superficie,
                title = { Text(t(R.string.from_where_q)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (vols.isEmpty()) Text(t(R.string.no_storage_found), color = Fb.Texto2)
                        // Beta 114 (maqueta design/mockups/de-donde, opción B): un renglón por lugar, con ícono, tamaño y espacio libre.
                        vols.forEach { v -> VolumeRow(v, onTv) { dlg = Dlg.BrowseLocal(v) } }
                    }
                },
                confirmButton = {},
                dismissButton = { TextButton(onClick = close, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) } },
            )
        }
        is Dlg.BrowseLocal -> FolderBrowser(
            title = d.vol.name, open = { LocalFs(d.vol.dir) }, closeOnDismiss = true, rootPickable = true, start = "",
            marked = local.filter { it.volume == d.vol.id }.map { it.root }.toSet(),
            onCancel = close,
            onPick = { rel ->
                close()
                add(
                    SourceRow(
                        kind = if (d.vol.usb) "usb" else "local",
                        name = d.vol.name + " · " + rel.ifEmpty { "todo" }.substringAfterLast('/'),
                        volume = d.vol.id, root = rel,
                    ),
                )
            },
        )
        Dlg.Discover -> DiscoverDialog(
            known = pcs.map { it.host.lowercase() }.toSet(),
            onCancel = close,
            onPick = { host, name -> dlg = Dlg.PcForm(null, host, name) },
        )
        is Dlg.PcForm -> PcFormDialog(
            d.edit, d.host, d.name, onCancel = close,
            onSaved = {
                close()
                scope.launch { Library.scanAll(clean = false) }
            },
            onConnected = { pc, fs -> dlg = Dlg.BrowsePc(pc, fs) },
        )
        is Dlg.Connecting -> ConnectingDialog(d.pc, onCancel = close, onOk = { fs -> dlg = Dlg.BrowsePc(d.pc, fs) }, onError = { dlg = Dlg.Error(it) })
        is Dlg.BrowsePc -> FolderBrowser(
            title = d.pc.name, open = { d.fs }, closeOnDismiss = true, rootPickable = false, start = "",
            marked = smb.filter { it.pcId == d.pc.id }.map { joinPath(it.share, it.root) }.toSet(),
            onCancel = close,
            onPick = { rel ->
                close()
                val share = rel.substringBefore('/')
                val root = rel.substringAfter('/', "")
                add(
                    SourceRow(
                        kind = "smb", pcId = d.pc.id,
                        name = share + if (root.isEmpty()) "" else " · " + root.substringAfterLast('/'),
                        host = d.pc.host, user = d.pc.user, password = d.pc.password, share = share, root = root,
                    ),
                )
            },
        )
        is Dlg.Nested -> SimpleDialog(
            if (d.inside) t(R.string.already_in, d.other.name) else t(R.string.contains_x, d.other.name),
            (if (d.inside) t(R.string.already_indexed_part, d.other.name)
            else t(R.string.contains_indexed, d.other.name)) +
                t(R.string.add_anyway_text),
            ok = t(R.string.add_anyway),
            onOk = { val row = d.row; close(); scope.launch { val id = Library.addSource(row); app.flarebelt.scan.Backup.checkNewSource(Library.app, id); Library.scanAll(clean = false, only = id) } },
            onCancel = close,
        )
        is Dlg.Error -> SimpleDialog(t(R.string.couldnt_connect), d.msg, ok = t(R.string.got_it), onOk = close, onCancel = null)
        is Dlg.Remove -> SimpleDialog(
            t(R.string.remove_x_q, d.s.name), t(R.string.remove_folder_text, counts[d.s.id] ?: 0),
            ok = t(R.string.remove), onOk = { scope.launch { Library.removeSource(d.s) }; close() }, onCancel = close,
        )
        is Dlg.RemovePc -> SimpleDialog(
            t(R.string.remove_x_q, d.pc.name), t(R.string.remove_pc_text, d.folders),
            ok = t(R.string.remove), onOk = { scope.launch { Library.removePc(d.pc) }; close() }, onCancel = close,
        )
        Dlg.Clean -> SimpleDialog(
            t(R.string.reindex_clean),
            t(R.string.reindex_text1) +
                t(R.string.reindex_text2),
            ok = t(R.string.go_ahead), onOk = { scope.launch { Library.scanAll(clean = true) }; close() }, onCancel = close,
        )
    }
}

/** Una carpeta indexada con su estado. */
@Composable
private fun SourceLine(
    s: SourceRow, counts: Map<Long, Int>,
    explore: FocusRequester? = null, exploreFirst: FocusRequester? = null, onRemove: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("📁  " + s.name, color = Fb.Texto)
            val detalle = buildList {
                add(if (s.connected) t(R.string.online) else t(R.string.offline)); add(t(R.string.videos_n, counts[s.id] ?: 0))
                if (s.lastScan > 0) add(t(R.string.scanned_at, fecha.format(Date(s.lastScan))))
            }.joinToString(" · ")
            Text(detalle, color = if (s.connected) Fb.Texto2 else Fb.Empezada, style = MaterialTheme.typography.bodySmall)
            if (s.lastError.isNotBlank()) Text(s.lastError, color = Fb.Empezada, style = MaterialTheme.typography.bodySmall)
            Library.runs[s.id]?.takeIf { it.running }?.let { Text(it.detail, color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall) }
        }
        TextButton(
            onClick = { Nav.open(Level.ExploreL(s.id, s.name, ""), "src/x/${s.id}") },
            modifier = Nav.mark("src/x/${s.id}")
                .then(if (explore != null) Modifier.focusRequester(explore) else Modifier)
                .then(if (exploreFirst != null) Modifier.focusRequester(exploreFirst) else Modifier)
                .focusRing(btnRound),
        ) { Text(t(R.string.explore)) }
        // Beta 59: escanear solo esta carpeta. Siempre el mismo botón (solo cambia el texto): el foco no se va.
        val scope = rememberCoroutineScope()
        val running = Library.runs[s.id]?.running == true
        TextButton(
            onClick = { if (!running) scope.launch { Library.scanAll(clean = false, only = s.id) } },
            modifier = Modifier.focusRing(btnRound),
        ) { Text(if (running) t(R.string.scanning) else t(R.string.scan)) }
        TextButton(onClick = onRemove, modifier = Modifier.focusRing(btnRound)) { Text(t(R.string.remove)) }
    }
}

@Composable
private fun SimpleDialog(title: String, text: String, ok: String, onOk: () -> Unit, onCancel: (() -> Unit)?) {
    AlertDialog(
        onDismissRequest = { (onCancel ?: onOk)() }, containerColor = Fb.Superficie,
        title = { Text(title) }, text = { Text(text) },
        confirmButton = { TextButton(onClick = onOk, modifier = Modifier.focusRing()) { Text(ok) } },
        dismissButton = { if (onCancel != null) TextButton(onClick = onCancel, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) } },
    )
}

/** Busca PCs con carpetas compartidas en la red, como NOVA. Siempre se puede cargar a mano. */
@Composable
private fun DiscoverDialog(known: Set<String>, onCancel: () -> Unit, onPick: (String, String) -> Unit) {
    var found by remember { mutableStateOf<List<FoundPc>?>(null) }
    var progress by remember { mutableStateOf(0 to 0) }
    LaunchedEffect(Unit) {
        found = runCatching { Discover.scan { d, t -> progress = d to t } }.getOrDefault(emptyList())
    }
    AlertDialog(
        onDismissRequest = onCancel, containerColor = Fb.Superficie,
        title = { Text(t(R.string.pcs_on_network)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                PickRow(t(R.string.enter_manually)) { onPick("", "") }
                val f = found
                if (f == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(strokeWidth = 2.dp, color = Fb.Acento)
                    Text(if (progress.second > 0) t(R.string.searching_of, progress.first, progress.second) else t(R.string.searching), color = Fb.Texto2)
                } else if (f.isEmpty()) Text(
                    t(R.string.no_pcs_found),
                    color = Fb.Texto2,
                ) else LazyColumn(Modifier.heightIn(max = 300.dp)) {
                    items(f) { pc ->
                        val already = pc.ip in known || (pc.name?.lowercase() ?: "") in known
                        val label = (pc.name ?: "PC") + " · " + pc.ip + if (already) t(R.string.already_added) else ""
                        PickRow("🖥  $label") { onPick(pc.ip, pc.name ?: pc.ip) }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) } },
    )
}

/** Conecta con una PC ya agregada y abre sus carpetas compartidas. */
@Composable
private fun ConnectingDialog(pc: PcRow, onCancel: () -> Unit, onOk: (SmbBrowser) -> Unit, onError: (String) -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(pc) {
        val r = withContext(Dispatchers.IO) { runCatching { SmbBrowser(pc.host, pc.user, pc.password) } }
        r.onSuccess(onOk).onFailure {
            runCatching { Crash.save(ctx, "Error al conectar con la PC (no se cerró)", it) }
            onError(Library.friendly(it) + "\n(" + it.javaClass.simpleName + ")\n\n" + t(R.string.pc_changed_hint))
        }
    }
    AlertDialog(
        onDismissRequest = onCancel, containerColor = Fb.Superficie,
        title = { Text(pc.name) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(strokeWidth = 2.dp, color = Fb.Acento)
                Text(t(R.string.connecting_pc), color = Fb.Texto2)
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) } },
    )
}

/** Datos de la PC. Al editar, la IP, el usuario y la contraseña valen para todas sus carpetas. */
@Composable
private fun PcFormDialog(
    edit: PcRow?,
    host0: String,
    name0: String,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
    onConnected: (PcRow, SmbBrowser) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var host by remember { mutableStateOf(edit?.host ?: host0) }
    var user by remember { mutableStateOf(edit?.user ?: "") }
    var pass by remember { mutableStateOf(edit?.password ?: "") }
    var name by remember { mutableStateOf(edit?.name ?: name0) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val fFirst = remember { FocusRequester() }
    var input by remember { mutableStateOf<Input?>(null) }
    LaunchedEffect(Unit) { delay(150); runCatching { fFirst.requestFocus() } }

    fun pc() = (edit ?: PcRow(name = "", host = "")).copy(
        host = host.trim().trimStart('\\', '/'), user = user.trim(), password = pass,
        name = name.trim().ifEmpty { host.trim().trimStart('\\', '/') },
    )

    AlertDialog(
        onDismissRequest = { if (!working) onCancel() }, containerColor = Fb.Superficie,
        title = { Text(if (edit == null) t(R.string.add_pc) else t(R.string.edit_x, edit.name)) },
        text = {
            // Sin campos de texto en el cartel (en la tele se enciman al abrirse el teclado):
            // cada renglón abre su propio cartelito con un solo campo.
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                ValueRow(t(R.string.pc_ip_name), host, me = fFirst) { input = Input(t(R.string.pc_ip_name), host, KeyboardType.Uri, false) { host = it } }
                ValueRow(t(R.string.user), user.ifEmpty { t(R.string.no_user_paren) }) { input = Input(t(R.string.user_empty_none), user, KeyboardType.Email, false) { user = it } }
                ValueRow(t(R.string.password), if (pass.isEmpty()) t(R.string.no_password_paren) else "•".repeat(pass.length)) { input = Input(t(R.string.password), pass, KeyboardType.Password, true) { pass = it } }
                ValueRow(t(R.string.name_in_fb), name.ifEmpty { t(R.string.pcs_own) }) { input = Input(t(R.string.name_in_fb), name, KeyboardType.Text, false) { name = it } }
                Text(
                    t(R.string.ms_account_hint),
                    color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
                )
                error?.let { Text(it, color = Fb.Empezada) }
                if (working) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(color = Fb.Acento)
                    Text(t(R.string.connecting_pc), color = Fb.Texto2)
                }
            }
        },
        confirmButton = {
            TextButton(
                modifier = Modifier.focusRing(),
                onClick = {
                    if (working) return@TextButton
                    if (host.isBlank()) { error = t(R.string.missing_ip); return@TextButton }
                    working = true; error = null
                    val p = pc()
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { SmbBrowser(p.host, p.user, p.password) } }
                        r.onSuccess { fs ->
                            val id = Library.savePc(p)
                            working = false
                            if (edit == null) onConnected(p.copy(id = id), fs)
                            else { withContext(Dispatchers.IO) { runCatching { fs.close() } }; onSaved() }
                        }.onFailure {
                            working = false
                            error = Library.friendly(it) + "\n(" + it.javaClass.simpleName + ")"
                            runCatching { Crash.save(ctx, "Error al conectar con la PC (no se cerró)", it) }
                        }
                    }
                },
            ) { Text(if (working) t(R.string.connecting) else if (edit == null) t(R.string.connect_choose) else t(R.string.test_save)) }
        },
        dismissButton = {
            Row {
                if (edit != null) TextButton(
                    modifier = Modifier.focusRing(),
                    onClick = {
                        if (working) return@TextButton
                        if (host.isBlank()) { error = t(R.string.missing_ip); return@TextButton }
                        val p = pc(); scope.launch { Library.savePc(p); onSaved() }
                    },
                ) { Text(t(R.string.save_no_test)) }
                TextButton(onClick = { if (!working) onCancel() }, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) }
            }
        },
    )
    input?.let { i -> InputDialog(i) { input = null } }
}

@Composable
private fun PickRow(text: String, onClick: () -> Unit) {
    Text(
        text,
        color = Fb.Texto,
        modifier = Modifier.fillMaxWidth().focusRing(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
    )
}

private fun bytes(b: Long): String = when {
    b >= 1_000_000_000_000 -> String.format(app.flarebelt.Lang.locale(), "%.1f TB", b / 1e12)
    b >= 1_000_000_000 -> "${(b / 1e9).toLong()} GB"
    else -> "${(b / 1e6).toLong()} MB"
}

/** Renglón de «¿De dónde?»: ícono, nombre, tamaño, lo que queda libre, barrita de uso y flechita. */
@Composable
private fun VolumeRow(v: Volume, tv: Boolean, onClick: () -> Unit) {
    val total = remember(v.id) { runCatching { v.dir.totalSpace }.getOrDefault(0L) }
    val free = remember(v.id) { runCatching { v.dir.freeSpace }.getOrDefault(0L) }
    val sd = v.usb && v.name.contains("SD", ignoreCase = true)
    val icon = when {
        !v.usb -> if (tv) androidx.compose.material.icons.Icons.Outlined.Tv else androidx.compose.material.icons.Icons.Outlined.PhoneAndroid
        sd -> androidx.compose.material.icons.Icons.Outlined.SdCard
        else -> androidx.compose.material.icons.Icons.Outlined.Usb
    }
    val title = when { !v.usb -> if (tv) t(R.string.tv_storage) else t(R.string.phone_storage); sd -> t(R.string.sd_card, v.name); else -> t(R.string.usb_x, v.name) }
    val detail = listOfNotNull(
        if (!v.usb) v.name else t(R.string.plugged_in),
        total.takeIf { it > 0 }?.let { bytes(it) },
        free.takeIf { total > 0 }?.let { t(R.string.free_x, bytes(it)) },
    ).joinToString(" · ")
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().focusRing(shape).clip(shape)
            .background(Color(0x0FFFFFFF)).border(1.dp, Color(0x24FFFFFF), shape)
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        androidx.compose.material3.Icon(icon, null, tint = Color(0xFF8FD0FF), modifier = Modifier.size(44.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = Fb.Texto, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text(detail, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            if (total > 0) Box(Modifier.padding(top = 4.dp).fillMaxWidth(0.7f).height(6.dp).clip(RoundedCornerShape(50)).background(Color(0x24FFFFFF))) {
                Box(
                    Modifier.fillMaxWidth(((total - free).toFloat() / total).coerceIn(0f, 1f)).fillMaxHeight()
                        .background(androidx.compose.ui.graphics.Brush.horizontalGradient(listOf(Color(0xFF2E8BFF), Color(0xFF58E1FF))), RoundedCornerShape(50)),
                )
            }
        }
        Text("›", color = Color(0xFF5FB0FF), style = MaterialTheme.typography.headlineMedium)
    }
}

/** Selector de carpetas propio: muchas Android TV no traen el del sistema. */
@Composable
private fun FolderBrowser(
    title: String,
    open: () -> SourceFs,
    closeOnDismiss: Boolean,
    rootPickable: Boolean,
    start: String,
    marked: Set<String> = emptySet(),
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
        title = { Text(if (!rootPickable && path.isEmpty()) t(R.string.shared_folders) else t(R.string.choose_folder)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title + if (path.isEmpty()) "" else " / " + path.replace("/", " / "), color = Fb.AcentoSuave)
                when {
                    error != null -> Column {
                        Text(error!!, color = Fb.Empezada)
                        if (path.isNotEmpty()) PickRow(t(R.string.go_up)) { path = path.substringBeforeLast('/', "") }
                    }
                    dirs == null -> CircularProgressIndicator(color = Fb.Acento)
                    // Beta 109: la lista se lee una vez acá. Con dirs!! adentro del LazyColumn, al entrar a una carpeta
                    // (dirs pasa a null mientras carga) la lista se redibujaba antes y la app se cerraba.
                    else -> { val list = dirs.orEmpty(); LazyColumn(Modifier.heightIn(max = 320.dp)) {
                        if (path.isNotEmpty()) item { PickRow(t(R.string.go_up)) { path = path.substringBeforeLast('/', "") } }
                        if (list.isEmpty()) item {
                            Text(
                                if (!rootPickable && path.isEmpty()) t(R.string.pc_no_shares) else t(R.string.no_subfolders),
                                color = Fb.Texto2, modifier = Modifier.padding(12.dp),
                            )
                        }
                        items(list) { d ->
                            // Como NOVA: entrar a explorarla o indexarla directamente.
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { PickRow((if (!rootPickable && path.isEmpty()) "🖧  " else "📁  ") + d + if (joinPath(path, d) in marked) "  ✓" else "") { path = joinPath(path, d) } }
                                TextButton(
                                    onClick = { if (!picked) { picked = true; onPick(joinPath(path, d)) } },
                                    modifier = Modifier.focusRing(RoundedCornerShape(50)),
                                ) { Text(t(R.string.index_verb)) }
                            }
                        }
                    } }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { if (error == null && dirs != null && !picked && (rootPickable || path.isNotEmpty())) { picked = true; onPick(path) } },
                modifier = Modifier.focusRing(),
            ) { Text(t(R.string.index_this_folder)) }
        },
        dismissButton = { TextButton(onClick = onCancel, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) } },
    )
}

/** Un dato a editar en su propio cartelito. */
class Input(val label: String, val value: String, val type: KeyboardType, val password: Boolean, val onOk: (String) -> Unit)

/**
 * Renglón para escribir un dato; con OK se abre el teclado. Beta 73: tiene forma de campo de texto (caja con borde,
 * texto de ejemplo y lápiz), como el buscador, para que se note que ahí se escribe.
 */
@Composable
fun ValueRow(label: String, value: String, me: FocusRequester? = null, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 6.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (me != null) Modifier.focusRequester(me) else Modifier)
                .focusRing(RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(Fb.Fondo)
                .border(1.dp, Fb.Linea2, RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value.ifEmpty { t(R.string.press_ok_type) },
                color = if (value.isEmpty()) Fb.Texto2 else Fb.Texto,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Edit, null, tint = Fb.AcentoSuave)
        }
    }
}

/** Un solo campo de texto: en la tele es lo único que anda bien con el teclado en pantalla. */
@Composable
fun InputDialog(i: Input, onClose: () -> Unit) {
    var v by remember { mutableStateOf(i.value) }
    val f = remember { FocusRequester() }
    val ok = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { f.requestFocus() } }
    // Beta 62: al tocar «Aceptar» con el teclado de la tele abierto, quedaba pegado a un campo que ya no existe y la
    // app parecía colgada. Ahora se cierra el teclado primero.
    val kb = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val done: (String) -> Unit = { value -> kb?.hide(); i.onOk(value); onClose() }
    val close: () -> Unit = { kb?.hide(); onClose() }
    AlertDialog(
        onDismissRequest = close, containerColor = Fb.Superficie,
        title = { Text(i.label) },
        text = {
            OutlinedTextField(
                value = v, onValueChange = { v = it }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = i.type, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { done(if (i.password) v else v.trim()) }),
                visualTransformation = if (i.password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                // Beta 65: con el teclado cerrado, el campo se quedaba con todas las teclas y no se podía salir.
                // Abajo va a «Aceptar», OK vuelve a abrir el teclado y Atrás cierra la ventanita.
                modifier = Modifier.fillMaxWidth().focusRequester(f).onPreviewKeyEvent { e ->
                    when (e.key) {
                        Key.DirectionDown -> { if (e.type == KeyEventType.KeyDown) runCatching { ok.requestFocus() }; true }
                        Key.DirectionCenter, Key.Enter, Key.NumPadEnter -> { if (e.type == KeyEventType.KeyUp) kb?.show(); true }
                        Key.Back, Key.Escape -> { if (e.type == KeyEventType.KeyUp) close(); true }
                        else -> false
                    }
                },
            )
        },
        confirmButton = { TextButton(onClick = { done(if (i.password) v else v.trim()) }, modifier = Modifier.focusRequester(ok).focusRing()) { Text(t(R.string.ok)) } },
        dismissButton = { TextButton(onClick = close, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) } },
    )
}

/** Pregunta antes de sacar del índice lo que falta (escaneo automático). */
@Composable
fun MissingDialog(a: MissingAsk) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = {}, containerColor = Fb.Superficie,
        title = { Text(if (a.wholeFolder) t(R.string.folder_missing_x, a.sourceName) else t(R.string.videos_missing_x, a.ids.size, a.sourceName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    if (a.wholeFolder) t(R.string.folder_missing_text, a.ids.size)
                    else t(R.string.videos_missing_text),
                    color = Fb.Texto2,
                )
                if (!a.wholeFolder) LazyColumn(Modifier.heightIn(max = 200.dp)) {
                    items(a.names.take(50)) { Text("• $it", color = Fb.Texto) }
                    if (a.names.size > 50) item { Text(t(R.string.and_more_dots, a.names.size - 50), color = Fb.Texto2) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { scope.launch { Library.answer(a, remove = true) } }, modifier = Modifier.focusRing()) { Text(t(R.string.remove_them)) } },
        dismissButton = { TextButton(onClick = { scope.launch { Library.answer(a, remove = false) } }, modifier = Modifier.focusRing()) { Text(t(R.string.keep_them)) } },
    )
}
