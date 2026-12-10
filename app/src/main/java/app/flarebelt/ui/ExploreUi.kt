package app.flarebelt.ui

import app.flarebelt.R
import app.flarebelt.t

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flarebelt.scan.Entry
import app.flarebelt.scan.FolderRepo
import app.flarebelt.scan.FolderRule
import app.flarebelt.scan.Guess
import app.flarebelt.scan.Lib
import app.flarebelt.scan.Library
import app.flarebelt.scan.NameParser
import app.flarebelt.scan.Remover
import app.flarebelt.scan.cleanTitle
import app.flarebelt.scan.humanSize
import app.flarebelt.tmdb.Tmdb
import coil.compose.AsyncImage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Lo que el índice sabe de un archivo: qué es, su portada y qué abre. */
private data class Known(val label: String, val poster: String, val open: Level)

private val Rojo = Color(0xFFFF5252)

/** Lo último que se vio de cada carpeta: al volver se muestra al toque y se pone al día atrás. */
private val cache = HashMap<String, Library.Explored>()

/**
 * Explorar (beta 38): recorrer una fuente por dentro con el control remoto. Carpetas primero, después archivos.
 * Indexado → portada chiquita y abre su ficha. Video sin indexar → se agrega buscando en TMDb.
 * Quitado → tachado con ✗ roja; al tocarlo pregunta si sacarlo de Excluidos. Lo que no es video, en gris.
 */
@Composable
fun ExploreScreen(l: Level.ExploreL, lib: Lib, first: FocusRequester) {
    val scope = rememberCoroutineScope()
    val ck = "${l.sourceId}|${l.dir}"
    var data by remember(ck) { mutableStateOf(cache[ck]) }
    var excluded by remember { mutableStateOf<Set<String>>(emptySet()) }
    var refresh by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var ask by remember { mutableStateOf<Entry?>(null) }
    // Al volver de una subcarpeta o una ficha, la lista arranca donde estaba lo elegido (si no, esa fila no existe
    // todavía y el foco se escapa al menú).
    val state = remember(ck) {
        val back = Nav.returnKey?.takeIf { Nav.cameBack && it.startsWith("x/") }
        val i = back?.let { k -> data?.entries?.indexOfFirst { "x/" + it.path == k } } ?: -1
        androidx.compose.foundation.lazy.LazyListState(firstVisibleItemIndex = if (i >= 0) i + 1 else 0)
    }

    // Al terminar un escaneo de carpeta, la lista se pone al día.
    LaunchedEffect(Library.folderScansDone) { if (Library.folderScansDone > 0) refresh++ }
    LaunchedEffect(ck, refresh) {
        excluded = Library.dao.excluded().first().mapTo(HashSet()) { it.fingerprint }
        val r = Library.explore(l.sourceId, l.dir)
        val wasEmpty = data == null
        cache[ck] = r
        data = r
        // Al entrar (no al volver de una ficha), el foco va a lo primero de la lista.
        if (wasEmpty && r.entries.isNotEmpty()) { withFrameNanos { }; withFrameNanos { }; runCatching { first.requestFocus() } }
    }

    val known = remember(lib) {
        val m = HashMap<String, Known>()
        lib.movies.forEach { mv ->
            val label = mv.title + (mv.releaseDate.take(4).takeIf { it.isNotBlank() }?.let { " ($it)" } ?: "")
            mv.versions.forEach { m[it.fingerprint] = Known(label, mv.poster, Level.MovieL(mv.key)) }
        }
        lib.shows.forEach { s ->
            s.episodes.forEach { e ->
                e.versions.forEach { m[it.fingerprint] = Known(t(R.string.show_se, s.title, e.season, e.number), s.poster, Level.EpisodeL(s.key, e.season, e.number)) }
            }
        }
        lib.others.forEach { o -> m[o.version.fingerprint] = Known(t(R.string.other_video), "", Level.OtherL(o.version.fingerprint)) }
        m
    }

    fun addAndSearch(e: Entry) {
        if (busy != null) return
        busy = e.path; error = null
        scope.launch {
            runCatching { Library.addOne(l.sourceId, e.path, e.size) }
                .onSuccess { fp ->
                    refresh++
                    // Se abre su ficha de Otro video y encima la búsqueda: al elegir, la ficha pasa a ser la peli o la serie.
                    Nav.open(Level.OtherL(fp), "x/" + e.path)
                    Nav.open(
                        when (val g = NameParser.parse(e.path)) {
                            is Guess.Episode -> Level.SearchL(listOf(fp), false, g.show, g.year, fp)
                            is Guess.Movie -> Level.SearchL(listOf(fp), true, g.title, g.year, fp)
                            Guess.Personal -> Level.SearchL(listOf(fp), true, cleanTitle(e.name), null, fp)
                        },
                    )
                }
                .onFailure { error = t(R.string.cant_read_named, e.name, Library.friendly(it)) }
            busy = null
        }
    }

    val entries = data?.entries.orEmpty()
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t(R.string.explore), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
                Text("📁  " + l.name + (if (l.dir.isEmpty()) "" else " / " + l.dir.replace("/", " / ")), color = Fb.Texto2)
                val d = data
                when {
                    d == null -> Text(t(R.string.reading_folder), color = Fb.Texto2)
                    d.offline -> Text(t(R.string.explore_offline, d.error), color = Fb.Empezada)
                    entries.isEmpty() -> Text(t(R.string.empty_folder), color = Fb.Texto2)
                    else -> {
                        val dirs = entries.count { it.dir }
                        val vids = entries.filter { it.video }
                        val sin = vids.count { it.fingerprint == null }
                        Text(
                            listOfNotNull(
                                if (dirs > 0) t(R.string.folders_n, dirs) else null,
                                t(R.string.videos_n, vids.size),
                                if (sin > 0) t(R.string.unindexed_n, sin) else null,
                            ).joinToString(" · "),
                            color = Fb.Texto2,
                        )
                    }
                }
                error?.let { Text(it, color = Fb.Empezada) }
                // Beta 57: volver a escanear solo esta carpeta. Mismo botón mientras escanea (solo cambia el texto: el foco no se mueve).
                val run = Library.runs[l.sourceId]
                Pill(if (run?.running == true) t(R.string.scanning) else t(R.string.rescan_folder), me = Modifier.keep("x/escanear", "x/serie")) {
                    if (run?.running == true) return@Pill
                    if (!Library.scanFolder(l.sourceId, l.name, l.dir)) Aviso.show(t(R.string.already_scanning))
                }
                if (run?.running == true) Text(run.detail, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
                else Library.folderLines[l.sourceId]?.let { Text(it, color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall) }
                // Carpeta → serie (beta 48): esta carpeta (o una de arriba) asignada, o el botón para asignarla.
                if (l.dir.isNotEmpty()) {
                    val r = FolderRepo.ruleFor(l.sourceId, l.dir + "/x")
                    if (r != null) {
                        Text(t(R.string.assigned_to, r.title) + (if (r.dir != l.dir) t(R.string.from_dir, r.dir.substringAfterLast('/')) else ""), color = Fb.AcentoSuave)
                        if (r.dir == l.dir) Pill(t(R.string.review_assignment), me = Nav.mark("x/serie")) { Nav.open(Level.FolderL(r), "x/serie") }
                    } else {
                        Pill(t(R.string.is_a_show), me = Nav.mark("x/serie")) {
                            val folder = l.dir.substringAfterLast('/')
                            val year = Regex("""(?<!\d)((?:19|20)\d{2})(?!\d)""").find(folder)?.groupValues?.get(1)?.toIntOrNull()
                            Nav.open(
                                Level.SearchL(
                                    emptyList(), false, folderQuery(folder).ifBlank { folder }, year, "x/serie",
                                    folder = FolderRule(l.sourceId, l.name, l.dir, 0, ""),
                                ),
                                "x/serie",
                            )
                        }
                    }
                }
                // Mientras lee, algo tiene que tener el foco.
                if (d == null || entries.isEmpty()) Pill(t(R.string.back), me = Modifier.focusRequester(first)) { Nav.back() }
            }
        }
        items(entries.size, key = { "x/" + entries[it].path }) { i ->
            val e = entries[i]
            val k = known[e.fingerprint]
            val isOut = e.fingerprint != null && e.fingerprint in excluded
            // La primera fila es "lo primero" del nivel: si no se puede volver a lo elegido, el foco cae acá (nunca al menú).
            val me = Modifier.then(if (i == 0) Modifier.focusRequester(first) else Modifier)
            ExploreRow(e, k, isOut, busy == e.path, me) {
                when {
                    e.dir -> Nav.open(Level.ExploreL(l.sourceId, l.name, e.path), "x/" + e.path)
                    isOut -> ask = e
                    k != null -> Nav.open(k.open, "x/" + e.path)
                    e.video && e.fingerprint == null -> addAndSearch(e)
                    e.video -> refresh++ // indexado pero todavía no figura en la biblioteca: se pone al día
                    else -> {}
                }
            }
        }
    }

    ask?.let { e ->
        Ask(
            t(R.string.back_to_library_text), t(R.string.yes), t(R.string.no),
            onYes = {
                ask = null
                scope.launch {
                    e.fingerprint?.let { Remover.include(it) }
                    Aviso.show(t(R.string.back_in_library, cleanTitle(e.name)))
                    refresh++
                }
            },
            onNo = { ask = null },
            title = t(R.string.unexclude_q),
        )
    }
}

@Composable
private fun ExploreRow(e: Entry, k: Known?, isOut: Boolean, loading: Boolean, me: Modifier, onClick: () -> Unit) {
    val dim = !e.dir && !e.video
    Row(
        me.then(Nav.mark("x/" + e.path)).fillMaxWidth().focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(12.dp))
            .background(Fb.Superficie).clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(36.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(6.dp)).background(if (k?.poster?.isNotBlank() == true) Fb.Linea else Color.Transparent)) {
            when {
                k != null && k.poster.isNotBlank() && !isOut ->
                    AsyncImage(Tmdb.poster(k.poster, 92), k.label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                isOut -> Text("✗", color = Rojo, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, modifier = Modifier.align(Alignment.Center))
                e.dir -> Text("📁", modifier = Modifier.align(Alignment.Center))
                e.video -> Text("🎬", modifier = Modifier.align(Alignment.Center))
                else -> Text("📄", color = Fb.Texto2, modifier = Modifier.align(Alignment.Center))
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                e.name, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = when { isOut -> Rojo; dim -> Fb.Texto2.copy(alpha = 0.6f); else -> Fb.Texto },
                fontWeight = if (e.dir) FontWeight.SemiBold else FontWeight.Normal,
                textDecoration = if (isOut) TextDecoration.LineThrough else null,
            )
            val sub = when {
                e.dir -> null
                loading -> t(R.string.reading_file)
                isOut -> t(R.string.removed_tap)
                k != null -> k.label + " · " + humanSize(e.size)
                e.video && e.fingerprint == null -> t(R.string.not_in_lib_tap) + humanSize(e.size)
                e.video -> t(R.string.indexed_matching) + humanSize(e.size)
                else -> t(R.string.not_video) + humanSize(e.size)
            }
            if (sub != null) Text(
                sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                color = when { isOut -> Rojo.copy(alpha = 0.8f); k != null -> Fb.AcentoSuave; e.video -> Fb.Empezada; else -> Fb.Texto2.copy(alpha = 0.6f) },
            )
        }
    }
}

/** Lo que se busca en TMDb a partir del nombre de la carpeta: sin corchetes, año, puntos ni «Temporadas 1-30» / «Complete». */
private fun folderQuery(folder: String): String =
    folder.replace(Regex("""[\[(][^\])]*[\])]"""), " ")
        .replace(Regex("[._]+"), " ")
        .replace(Regex("""(?i)(?<![\p{L}\d])(?:s\d{1,2}(?:\s*-\s*s?\d{1,2})?|seasons?|temporadas?|complete|completa|1080p|720p|2160p|4k)(?![\p{L}\d]).*$"""), " ")
        .replace(Regex("""(?<!\d)(?:19|20)\d{2}(?!\d)"""), " ")
        .replace(Regex("""\s+"""), " ").trim()
