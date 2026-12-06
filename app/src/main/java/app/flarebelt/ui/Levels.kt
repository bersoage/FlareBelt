package app.flarebelt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flarebelt.scan.Episode
import app.flarebelt.scan.Guess
import app.flarebelt.scan.Lib
import app.flarebelt.scan.Library
import app.flarebelt.scan.Movie
import app.flarebelt.scan.NameParser
import app.flarebelt.scan.OtherVideo
import app.flarebelt.scan.Show
import app.flarebelt.scan.Version
import app.flarebelt.scan.cleanTitle
import app.flarebelt.scan.humanSize
import app.flarebelt.tmdb.Tmdb
import app.flarebelt.play.Player
import app.flarebelt.data.WatchRow
import app.flarebelt.scan.clock
import app.flarebelt.scan.otherKey
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.util.Locale

/*
 * Niveles 2 y 3 (docs/UI.md, "Navegación con el control"): la ficha (peli, serie u otro video) y
 * "Buscar en TMDb" para corregir. Se dibujan encima de la lista; Volver sube un nivel y deja el foco
 * en lo que se había elegido.
 */

sealed interface Level {
    data class MovieL(val key: String) : Level
    data class ShowL(val key: String) : Level
    data class OtherL(val fingerprint: String) : Level
    /** Buscar en TMDb para [fps]. [query]/[year] arrancan con lo que dice el nombre del archivo. */
    data class SearchL(val fps: List<String>, val movie: Boolean, val query: String, val year: Int?, val from: String, val labels: List<String> = emptyList()) : Level
}

object Nav {
    val stack = mutableStateListOf<Level>()
    /** Clave de la carátula o el video que se abrió desde el nivel 1, para volver a dejarle el foco. */
    var returnKey by mutableStateOf<String?>(null)
    val returnFocus = FocusRequester()

    fun open(l: Level, fromKey: String? = null) {
        if (stack.isEmpty() && fromKey != null) returnKey = fromKey
        stack += l
    }

    /** Volver: un nivel. Devuelve false si ya estaba en el nivel 1. */
    fun back(): Boolean {
        if (stack.isEmpty()) return false
        stack.removeAt(stack.lastIndex)
        return true
    }

    fun clear() { stack.clear(); returnKey = null }

    /** La carátula que se abrió lleva este modificador (para volver a ella con Volver). */
    fun mark(key: String): Modifier = if (key == returnKey) Modifier.focusRequester(returnFocus) else Modifier
}

/** Lo que va encima de la lista cuando hay un nivel 2 o 3 abierto. */
@Composable
fun LevelScreen(lib: Lib, compact: Boolean) {
    val top = Nav.stack.lastOrNull() ?: return
    val first = remember(top) { FocusRequester() }
    LaunchedEffect(top) { withFrameNanos { }; runCatching { first.requestFocus() } }
    Box(
        Modifier
            .fillMaxSize()
            .background(Fb.Fondo)
            // Tapa la lista de abajo también para el dedo (teléfono).
            .clickable(indication = null, interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }) {},
    ) {
        when (top) {
            is Level.MovieL -> lib.movies.firstOrNull { it.key == top.key }?.let { MovieScreen(it, first, compact) } ?: Gone(first)
            is Level.ShowL -> lib.shows.firstOrNull { it.key == top.key }?.let { ShowScreen(it, first, compact) } ?: Gone(first)
            is Level.OtherL -> lib.others.firstOrNull { it.version.fingerprint == top.fingerprint }?.let { OtherScreen(it, first) }
                ?: lib.movies.firstOrNull { m -> m.versions.any { it.fingerprint == top.fingerprint } }?.let { MovieScreen(it, first, compact) }
                ?: lib.shows.firstOrNull { s -> top.fingerprint in s.fingerprints }?.let { ShowScreen(it, first, compact) }
                ?: Gone(first)
            is Level.SearchL -> SearchScreen(top, first)
        }
    }
}

/** Mientras el índice se pone al día (o si lo que se abrió ya no está). */
@Composable
private fun Gone(first: FocusRequester) {
    Column(Modifier.padding(36.dp)) {
        Text("Actualizando…", style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
        OutlinedButton(onClick = { Nav.back() }, modifier = Modifier.padding(top = 16.dp).focusRequester(first).focusRing(RoundedCornerShape(50))) { Text("Volver") }
    }
}

@Composable
private fun Big(poster: String, title: String, compact: Boolean) {
    Box(
        Modifier.width(if (compact) 120.dp else 230.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(Fb.Superficie),
    ) {
        if (poster.isNotBlank()) AsyncImage(Tmdb.poster(poster, 500), title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text(title, color = Fb.Texto2, modifier = Modifier.align(Alignment.Center).padding(10.dp))
    }
}

@Composable
private fun Pill(text: String, me: Modifier = Modifier, strong: Boolean = false, onClick: () -> Unit) {
    if (strong) Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Fb.Acento, contentColor = Color.White),
        modifier = me.focusRing(RoundedCornerShape(50)),
    ) { Text(text) }
    else OutlinedButton(onClick = onClick, modifier = me.focusRing(RoundedCornerShape(50))) { Text(text) }
}

/** Cabecera común de la ficha: póster a la izquierda, datos y botones a la derecha. */
@Composable
private fun Head(poster: String, title: String, lines: List<String>, overview: String, compact: Boolean, buttons: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Big(poster, title, compact)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto, maxLines = 2, overflow = TextOverflow.Ellipsis)
            lines.forEach { Text(it, color = Fb.Texto2) }
            if (overview.isNotBlank()) Text(overview, color = Fb.Texto, maxLines = if (compact) 6 else 7, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp).widthIn(max = 900.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 12.dp)) { buttons() }
        }
    }
}

@Composable
private fun Screen(backdrop: String = "", content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // Fondo de TMDb arriba a la derecha, fundido con el fondo de la app (docs/UI.md, ficha de película).
        if (backdrop.isNotBlank()) Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.68f).aspectRatio(16f / 9f)) {
            AsyncImage(
                model = Tmdb.backdrop(backdrop), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(0.5f),
            )
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Fb.Fondo, 0.45f to Fb.Fondo.copy(alpha = 0.6f), 1f to Color.Transparent)))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to Fb.Fondo)))
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 36.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { content() }
    }
}

private fun versionText(v: Version) = listOfNotNull(
    v.quality.ifEmpty { null }, humanSize(v.size), v.sources.joinToString(" y "), if (v.available) null else "desconectada",
).joinToString(" · ")

/** Tarjeta de una versión (enfocable, para leer el nombre del archivo). */
@Composable
private fun VersionCard(v: Version, extra: String? = null, onClick: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(12.dp))
            .background(Fb.Superficie).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(listOfNotNull(extra, versionText(v)).joinToString(" · "), color = if (v.available) Fb.Texto else Fb.Empezada, fontWeight = FontWeight.SemiBold)
        Text(v.fileName, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Tercera línea: dónde está cada copia, con la carpeta completa (una línea por fuente).
        v.locations.forEach {
            Text(it, color = Fb.Texto2, style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun guessOf(path: String) = NameParser.parse(path)

/** "Vista ✓" o "Empezada 22%" (null = sin ver). */
private fun watchBadge(w: WatchRow?): String? = when {
    w == null -> null
    w.watched -> "Vista ✓"
    w.started -> "Empezada ${w.percent}%"
    else -> null
}

private fun watchLine(w: WatchRow?): String? = when {
    w == null -> null
    w.watched -> "Vista el ${java.text.SimpleDateFormat("d MMM yyyy", Locale("es")).format(java.util.Date(w.watchedAt.takeIf { it > 0 } ?: w.lastPlayed))}"
    w.started -> "Empezada: vas por ${clock(w.position)}" + (if (w.duration > 0) " de ${clock(w.duration)} (${w.percent}%)" else "")
    else -> null
}

@Composable
private fun MovieScreen(m: Movie, first: FocusRequester, compact: Boolean) {
    val scope = rememberCoroutineScope()
    val fps = m.versions.map { it.fingerprint }
    Screen(m.backdrop) {
        Head(
            m.poster, m.title,
            listOfNotNull(
                listOfNotNull(m.year.ifEmpty { null }, if (m.rating > 0) "★ %.1f".format(Locale("es"), m.rating) else null).joinToString(" · ").ifEmpty { null },
                if (m.original.isNotBlank() && m.original != m.title) "Título original: ${m.original}" else null,
                if (m.releaseDate.isNotBlank()) "Estreno: ${fecha(m.releaseDate)}" else null,
                if (m.manual) "Corregida a mano" else null,
            ),
            m.overview, compact,
        ) {
            // Reproducir usa la mejor versión disponible (docs/REQUISITOS.md §13).
            val best = m.versions.firstOrNull { it.available } ?: m.versions.first()
            val w = m.watch
            if (w?.started == true) {
                Pill("Retomar desde ${clock(w.position)}", Modifier.focusRequester(first), strong = true) { scope.launch { Player.play(best, m.key, m.title) } }
                Pill("Desde el principio") { scope.launch { Player.play(best, m.key, m.title, fromStart = true) } }
            } else {
                Pill("Reproducir", Modifier.focusRequester(first), strong = true) { scope.launch { Player.play(best, m.key, m.title) } }
            }
            Pill(if (m.watched) "Marcar no vista" else "Marcar vista") { scope.launch { Player.mark(m.key, !m.watched) } }
            Pill("Buscar en TMDb") {
                val g = guessOf(m.versions.first().path) as? Guess.Movie
                Nav.open(Level.SearchL(fps, true, g?.title ?: m.title, g?.year ?: m.year.toIntOrNull(), m.key, m.versions.map { versionText(it) + " · " + it.fileName }))
            }
            if (m.manual) Pill("Volver a lo automático") { scope.launch { Library.automatic(fps); Nav.back() } }
        }
        watchLine(m.watch)?.let { Text(it, color = Fb.AcentoSuave) }
        Text(if (m.versions.size == 1) "Versión" else "Versiones (${m.versions.size}), la mejor primero · OK sobre una para reproducirla", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
        m.versions.forEach { v -> VersionCard(v) { scope.launch { Player.play(v, m.key, m.title) } } }
    }
}

@Composable
private fun ShowScreen(s: Show, first: FocusRequester, compact: Boolean) {
    val scope = rememberCoroutineScope()
    var fix by remember { mutableStateOf<Pair<Episode, Version>?>(null) }
    Screen(s.backdrop) {
        Head(
            s.poster, s.title,
            listOfNotNull(
                listOfNotNull(s.year.ifEmpty { null }, if (s.rating > 0) "★ %.1f".format(Locale("es"), s.rating) else null).joinToString(" · ").ifEmpty { null },
                if (s.original.isNotBlank() && s.original != s.title) "Título original: ${s.original}" else null,
                "${s.episodes.size} capítulos en ${s.seasons.size} temporadas · ${s.watchedCount} vistos",
                if (s.manual) "Corregida a mano" else null,
            ),
            s.overview, compact,
        ) {
            // Seguir: el último empezado; si no, el primero sin ver.
            val next = s.episodes.filter { it.started }.maxByOrNull { it.watch?.lastPlayed ?: 0 } ?: s.episodes.firstOrNull { !it.watched }
            if (next != null) {
                val label = "T${next.season} E${next.number}"
                Pill(if (next.started) "Retomar $label desde ${clock(next.watch!!.position)}" else "Reproducir $label", Modifier.focusRequester(first), strong = true) {
                    scope.launch { Player.play(next.versions.first(), next.key, "${s.title} · $label") }
                }
            }
            Pill("Buscar en TMDb", if (next == null) Modifier.focusRequester(first) else Modifier, strong = next == null) {
                val g = guessOf(s.episodes.first().versions.first().path) as? Guess.Episode
                Nav.open(Level.SearchL(s.fingerprints, false, g?.show ?: s.title, g?.year, s.key))
            }
            if (s.manual) Pill("Volver a lo automático") { scope.launch { Library.automatic(s.fingerprints); Nav.back() } }
        }
        s.episodes.groupBy { it.season }.toSortedMap().forEach { (season, eps) ->
            Text("Temporada $season", style = MaterialTheme.typography.titleLarge, color = Fb.Texto, modifier = Modifier.padding(top = 6.dp))
            eps.forEach { e ->
                e.versions.forEach { v ->
                    val label = "T${e.season} E${e.number}"
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            VersionCard(v, listOfNotNull("Capítulo ${e.number}", watchBadge(e.watch)).joinToString(" · ")) {
                                scope.launch { Player.play(v, e.key, "${s.title} · $label") }
                            }
                        }
                        Pill(if (e.watched) "No vista" else "Vista") { scope.launch { Player.mark(e.key, !e.watched) } }
                        Pill("Corregir") { fix = e to v }
                    }
                }
            }
        }
        Text("OK sobre un capítulo: reproducir (retoma donde quedó).", color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall)
    }
    fix?.let { (e, v) -> EpisodeFix(e, v) { fix = null } }
}

/** Corregir temporada y capítulo de un archivo. */
@Composable
private fun EpisodeFix(e: Episode, v: Version, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var season by remember { mutableStateOf(e.season.toString()) }
    var number by remember { mutableStateOf(e.number.toString()) }
    var edit by remember { mutableStateOf<Input?>(null) }
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { f.requestFocus() } }
    AlertDialog(
        onDismissRequest = close, containerColor = Fb.Superficie,
        title = { Text("Corregir capítulo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(v.fileName, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
                ValueRow("Temporada", season, f) { edit = Input("Temporada", season, KeyboardType.Number, false) { season = it } }
                ValueRow("Capítulo", number) { edit = Input("Capítulo", number, KeyboardType.Number, false) { number = it } }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val sn = season.toIntOrNull(); val ep = number.toIntOrNull()
                if (sn != null && ep != null) scope.launch { Library.setEpisode(v.fingerprint, sn, ep); close() }
            }, modifier = Modifier.focusRing()) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = close, modifier = Modifier.focusRing()) { Text("Cancelar") } },
    )
    edit?.let { InputDialog(it) { edit = null } }
}

@Composable
private fun OtherScreen(o: OtherVideo, first: FocusRequester) {
    val scope = rememberCoroutineScope()
    val v = o.version
    Screen {
        Text(cleanTitle(v.fileName), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
        Text("Carpeta: " + o.folder.ifEmpty { "(raíz de la fuente)" }, color = Fb.Texto2)
        Text(
            when {
                o.pending -> "Todavía no se buscó en TMDb."
                o.manual -> "Lo marcaste como «no es peli ni serie»."
                else -> "TMDb no lo reconoció. Si es una peli o una serie, buscala."
            },
            color = Fb.Texto2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill("Buscar en TMDb", Modifier.focusRequester(first), strong = true) {
                val g = guessOf(v.path)
                Nav.open(
                    when (g) {
                        is Guess.Episode -> Level.SearchL(listOf(v.fingerprint), false, g.show, g.year, v.fingerprint)
                        is Guess.Movie -> Level.SearchL(listOf(v.fingerprint), true, g.title, g.year, v.fingerprint)
                        Guess.Personal -> Level.SearchL(listOf(v.fingerprint), true, cleanTitle(v.fileName), null, v.fingerprint)
                    },
                )
            }
            if (o.manual) Pill("Volver a lo automático") { scope.launch { Library.automatic(listOf(v.fingerprint)) } }
            val k = otherKey(v.fingerprint)
            Pill(if (o.watch?.watched == true) "Marcar no visto" else "Marcar visto") { scope.launch { Player.mark(k, o.watch?.watched != true) } }
        }
        watchLine(o.watch)?.let { Text(it, color = Fb.AcentoSuave) }
        VersionCard(v, watchBadge(o.watch)) { scope.launch { Player.play(v, otherKey(v.fingerprint), cleanTitle(v.fileName)) } }
    }
}

/** Nivel 3: buscar en TMDb y elegir (como "Buscar información" de NOVA). */
@Composable
private fun SearchScreen(l: Level.SearchL, first: FocusRequester) {
    val scope = rememberCoroutineScope()
    var query by remember(l) { mutableStateOf(l.query) }
    var year by remember(l) { mutableStateOf(l.year?.toString().orEmpty()) }
    var movie by remember(l) { mutableStateOf(l.movie) }
    var hits by remember(l) { mutableStateOf<List<Tmdb.Hit>?>(null) }
    var error by remember(l) { mutableStateOf<String?>(null) }
    var busy by remember(l) { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Input?>(null) }
    var scopeAsk by remember { mutableStateOf<Tmdb.Hit?>(null) }
    var applying by remember { mutableStateOf(false) }

    fun run() {
        if (busy) return
        busy = true; error = null
        scope.launch {
            Library.search(query.trim(), year.trim().toIntOrNull(), movie)
                .onSuccess { hits = it }.onFailure { error = Library.friendly(it) }
            busy = false
        }
    }
    LaunchedEffect(l) { if (Tmdb.hasKey && query.isNotBlank()) run() }

    fun choose(h: Tmdb.Hit, fps: List<String>) {
        if (applying) return
        applying = true
        scope.launch {
            runCatching { Library.correct(fps, movie, h.id) }
                .onSuccess { key ->
                    Nav.back() // sale de la búsqueda
                    // La ficha que estaba abierta pasa a ser la correcta.
                    if (Nav.stack.isNotEmpty()) Nav.stack[Nav.stack.lastIndex] = if (movie) Level.MovieL(key) else Level.ShowL(key)
                }
                .onFailure { error = Library.friendly(it) }
            applying = false
        }
    }

    Screen {
        Text("Buscar en TMDb", style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
        Text(if (l.fps.size == 1) "Para 1 archivo." else "Para ${l.fps.size} archivos.", color = Fb.Texto2)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                ValueRow("Título", query, first) { edit = Input("Título", query, KeyboardType.Text, false) { query = it; run() } }
            }
            Box(Modifier.width(140.dp)) {
                ValueRow("Año (opcional)", year) { edit = Input("Año", year, KeyboardType.Number, false) { year = it; run() } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(true to "Peli", false to "Serie").forEach { (v, label) ->
                Pill(if (movie == v) "✓ $label" else label, strong = movie == v) { if (movie != v) { movie = v; hits = null; run() } }
            }
            Pill(if (busy) "Buscando…" else "Buscar") { run() }
            Pill("No es peli ni serie") { scope.launch { Library.markOther(l.fps); Nav.back(); Nav.back() } }
        }
        if (!Tmdb.hasKey) Text("Esta compilación no tiene clave de TMDb.", color = Fb.Empezada)
        error?.let { Text(it, color = Fb.Empezada) }
        if (applying) Text("Guardando…", color = Fb.AcentoSuave)
        hits?.let { list ->
            if (list.isEmpty()) Text("No encontré nada. Probá con otro título, sin año o en inglés.", color = Fb.Texto2)
            list.take(20).forEach { h -> HitCard(h) { if (l.fps.size > 1 && movie) scopeAsk = h else choose(h, l.fps) } }
        }
    }
    edit?.let { InputDialog(it) { edit = null } }
    scopeAsk?.let { h ->
        AlertDialog(
            onDismissRequest = { scopeAsk = null }, containerColor = Fb.Superficie,
            title = { Text("¿Para cuáles?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Esta peli tiene ${l.fps.size} versiones. ¿Paso todas a «${h.title}» o solo una?", color = Fb.Texto2)
                    l.fps.forEachIndexed { i, fp ->
                        TextButton(onClick = { scopeAsk = null; choose(h, listOf(fp)) }, modifier = Modifier.fillMaxWidth().focusRing()) {
                            Text("Solo: " + (l.labels.getOrNull(i) ?: "versión ${i + 1}"), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { scopeAsk = null; choose(h, l.fps) }, modifier = Modifier.focusRing()) { Text("Todas") } },
            dismissButton = { TextButton(onClick = { scopeAsk = null }, modifier = Modifier.focusRing()) { Text("Cancelar") } },
        )
    }
}

/** Un resultado de TMDb: póster chico, título, año, título original y el principio del argumento. */
@Composable
private fun HitCard(h: Tmdb.Hit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(12.dp))
            .background(Fb.Superficie).clickable(onClick = onClick).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.width(70.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(Fb.Fondo)) {
            if (h.poster.isNotBlank()) AsyncImage(Tmdb.poster(h.poster, 154), h.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Text(h.title + if (h.date.length >= 4) " (${h.date.take(4)})" else "", color = Fb.Texto, fontWeight = FontWeight.SemiBold)
            if (h.original.isNotBlank() && h.original != h.title) Text(h.original, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            if (h.overview.isNotBlank()) Text(h.overview, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (h.date.isNotBlank()) Text("Estreno: " + fecha(h.date), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        }
    }
}
