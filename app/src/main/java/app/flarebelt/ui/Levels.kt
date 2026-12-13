package app.flarebelt.ui

import app.flarebelt.R
import app.flarebelt.t
import app.flarebelt.Lang
import app.flarebelt.tp

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PowerOff
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flarebelt.scan.Episode
import app.flarebelt.scan.Guess
import app.flarebelt.scan.Lib
import app.flarebelt.scan.Library
import app.flarebelt.scan.Movie
import app.flarebelt.scan.NameParser
import app.flarebelt.scan.OtherVideo
import app.flarebelt.scan.Suggestion
import app.flarebelt.scan.SuggestRepo
import app.flarebelt.scan.Show
import app.flarebelt.scan.Version
import app.flarebelt.scan.cleanTitle
import app.flarebelt.scan.humanSize
import app.flarebelt.tmdb.Tmdb
import app.flarebelt.play.Player
import app.flarebelt.data.WatchRow
import app.flarebelt.scan.clock
import app.flarebelt.scan.badges
import app.flarebelt.scan.resolutionLabel
import app.flarebelt.scan.hdrLabel
import app.flarebelt.scan.langName
import app.flarebelt.scan.channelsLabel
import androidx.compose.foundation.focusable
import androidx.compose.foundation.border
import app.flarebelt.scan.otherKey
import app.flarebelt.scan.unwatchedAired
import app.flarebelt.scan.unwatchedBefore
import app.flarebelt.scan.unwatchedInSeason
import app.flarebelt.scan.watchedAfter
import app.flarebelt.scan.watchedInSeason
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
    /** Nivel 3 (beta 49): una temporada de la serie [showKey], con sus capítulos. */
    data class SeasonL(val showKey: String, val season: Int) : Level
    /** Nivel 3: un capítulo de la serie [showKey]. */
    data class EpisodeL(val showKey: String, val season: Int, val number: Int) : Level
    /** Buscar en TMDb para [fps]. [query]/[year] arrancan con lo que dice el nombre del archivo. */
    data class SearchL(
        val fps: List<String>, val movie: Boolean, val query: String, val year: Int?, val from: String, val labels: List<String> = emptyList(),
        /** Beta 48: se busca la serie para asignarle esta carpeta (sin serie elegida todavía). */
        val folder: app.flarebelt.scan.FolderRule? = null,
    ) : Level
    /** Carpeta → serie (beta 48): vista previa de qué temporada y capítulo es cada archivo, y Aplicar. */
    data class FolderL(val rule: app.flarebelt.scan.FolderRule) : Level
    /** Una saga (beta 35): sus pelis del disco en orden de estreno. */
    data class SagaL(val id: Long) : Level
    /** Index → Otros videos: la lista de los que no son pelis ni series (beta 29). */
    data object OthersL : Level
    /** Index → Por confirmar: los «¿Es esta?» sin responder (beta 37). */
    data object ConfirmL : Level
    /** Explorar una fuente por dentro (beta 38): [dir] relativo a su raíz. */
    data class ExploreL(val sourceId: Long, val name: String, val dir: String) : Level
    /** Beta 61: elegir póster ([backdrop] = false) o fondo entre los de TMDb para el título [key] ("m123", "t456"). */
    data class ImagesL(val key: String, val tmdbId: Long, val movie: Boolean, val backdrop: Boolean, val title: String) : Level
    /** Beta 61: una persona del reparto y lo suyo que está en el disco. */
    data class PersonL(val id: Long, val name: String, val photo: String) : Level
    /** Beta 75: «Ver todas» de Recientes (Pelis): las agregadas en el último año. */
    data object RecentL : Level
    /** Beta 76: un género (Pelis), sus pelis del disco. */
    data class GenreL(val id: Int, val series: Boolean = false) : Level
}

object Nav {
    val stack = mutableStateListOf<Level>()
    /** Desde qué se abrió cada nivel (carátula, capítulo…), para devolverle el foco al volver. */
    private val froms = ArrayList<String?>()
    /** Lo que tiene que recibir el foco al volver un nivel (null = lo primero de la pantalla). */
    var returnKey by mutableStateOf<String?>(null)
    val returnFocus = FocusRequester()
    /** Se acaba de volver (Volver), no de abrir: el foco va a [returnKey]. */
    var cameBack by mutableStateOf(false); private set

    fun open(l: Level, fromKey: String? = null) {
        froms += fromKey
        // En el nivel 1 se guarda ya, así la carátula elegida sigue marcada.
        if (stack.isEmpty()) returnKey = fromKey
        cameBack = false
        stack += l
    }

    /** Volver: un nivel. Devuelve false si ya estaba en el nivel 1. */
    fun back(): Boolean {
        if (stack.isEmpty()) return false
        stack.removeAt(stack.lastIndex)
        returnKey = froms.removeLastOrNull()
        cameBack = true
        return true
    }

    /** Tocar una sección del menú: siempre al nivel 1 (aunque sea la misma sección). */
    fun clear() { stack.clear(); froms.clear(); returnKey = null; cameBack = false }

    /** La carátula que se abrió lleva este modificador (para volver a ella con Volver). */
    fun mark(key: String): Modifier = if (key == returnKey) Modifier.focusRequester(returnFocus) else Modifier
}

/** Lo que va encima de la lista cuando hay un nivel 2 o 3 abierto. */
@Composable
fun LevelScreen(lib: Lib, compact: Boolean) {
    val top = Nav.stack.lastOrNull() ?: return
    val first = remember(top) { FocusRequester() }
    // Al abrir: lo primero (Reproducir). Al volver de un nivel de abajo: lo que se había elegido.
    // Beta 51: al pasar a la ficha de algo recién identificado (Buscar en TMDb, «Sí»), la biblioteca tarda un
    // instante en tenerlo: se ve «ya no está» y el foco cae en su botón. Cuando aparece la ficha de verdad, se
    // vuelve a dar el foco (si no, al irse ese botón el foco caía en Inicio del menú).
    val ready = when (top) {
        is Level.MovieL -> lib.movies.any { it.key == top.key }
        is Level.ShowL -> lib.shows.any { it.key == top.key }
        is Level.SeasonL -> lib.shows.any { s -> s.key == top.showKey && s.episodes.any { it.season == top.season } }
        is Level.EpisodeL -> lib.shows.any { s -> s.key == top.showKey && s.episodes.any { it.season == top.season && it.number == top.number } }
        else -> true
    }
    LaunchedEffect(top, ready) {
        withFrameNanos { }; withFrameNanos { }
        if (!(Nav.cameBack && Nav.returnKey != null && runCatching { Nav.returnFocus.requestFocus() }.isSuccess)) runCatching { first.requestFocus() }
    }
    // Al volver del reproductor, el foco va al botón de reproducir (si no, Android lo tira al menú).
    LaunchedEffect(Player.returned) {
        if (Player.returned == 0) return@LaunchedEffect
        withFrameNanos { }; withFrameNanos { }
        runCatching { first.requestFocus() }
    }
    Box(
        Modifier
            .fillMaxSize()
            .spaceBackground()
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
            is Level.SeasonL -> lib.shows.firstOrNull { it.key == top.showKey }?.takeIf { s -> s.episodes.any { it.season == top.season } }
                ?.let { SeasonScreen(it, top.season, first, compact) } ?: Gone(first)
            is Level.EpisodeL -> lib.shows.firstOrNull { it.key == top.showKey }?.let { s ->
                s.episodes.firstOrNull { it.season == top.season && it.number == top.number }?.let { EpisodeScreen(s, it, first, compact) }
            } ?: Gone(first)
            is Level.SearchL -> SearchScreen(top, first)
            is Level.FolderL -> FolderScreen(top, first)
            Level.OthersL -> OthersScreen(lib, first)
            Level.ConfirmL -> ConfirmScreen(lib, first)
            is Level.ExploreL -> ExploreScreen(top, lib, first)
            is Level.ImagesL -> ImagesScreen(top, first)
            is Level.PersonL -> PersonScreen(top, lib, first, compact)
            Level.RecentL -> RecentScreen(lib, first, compact)
            is Level.GenreL -> (if (top.series) showGenresOf(lib.shows) else genresOf(lib.movies)).firstOrNull { it.id == top.id }?.let { GenreScreen(it, top.series, first, compact) } ?: Gone(first)
            is Level.SagaL -> app.flarebelt.scan.sagas(lib.movies, app.flarebelt.scan.SagaRepo.universes).firstOrNull { it.id == top.id }?.let { SagaScreen(it, first, compact) } ?: Gone(first)
        }
    }
}

/** Recientes del último año (beta 75): la más nueva primero. */
@Composable
private fun RecentScreen(lib: Lib, first: FocusRequester, compact: Boolean) {
    val list = recentYear(lib.movies)
    val cols = if (compact) 3 else 6
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize().fadeEdges(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { Text(t(R.string.recent), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto) }
        item { Text(tp(R.plurals.recent_count, list.size, list.size), color = Fb.Texto2) }
        if (list.isEmpty()) item { Gone(first) }
        val firstKey = list.firstOrNull()?.key
        posterGrid(list, cols, { "reciente/" + it.key }) { m, mod ->
            MoviePoster(m, mod, if (m.key == firstKey) Modifier.focusRequester(first) else Modifier)
        }
    }
}

/** Un género (beta 76): sus pelis del disco, la más nueva primero. */
@Composable
private fun GenreScreen(g: GenreGroup, series: Boolean, first: FocusRequester, compact: Boolean) {
    val cols = if (compact) 3 else 6
    // Beta 123 (Ber): orden y filtros como en Pelis y Series (compartidos con ellas) y, en la tele, fondo grande
    // al azar de lo que hay en el género, como Sagas o Rankings.
    val shown = shownWithFilters(series, g.items.filterIsInstance<Movie>(), g.items.filterIsInstance<Show>())
    val key = "genero/$series/${g.id}"
    val arts = remember(g) { g.items.map { if (it is Movie) it.backdrop else (it as Show).backdrop }.filter { it.isNotBlank() }.distinct() }
    val list = remember(key) { androidx.compose.foundation.lazy.LazyListState() }
    Box(Modifier.fillMaxSize()) {
        if (!compact && arts.isNotEmpty()) HeroBackdrop(key, "fondo", list, 28.dp)
        androidx.compose.foundation.lazy.LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().fadeEdges(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            if (!compact && arts.isNotEmpty()) item(key = "fondo") { ArtTitle(key, g.name, arts) }
            else item { Text(g.name, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto) }
            // Sin carátulas (un filtro deja vacío): el foco de entrada va al primer botón del orden.
            item(key = "orden") { SortBar(series, if (shown.isEmpty()) Modifier.focusRequester(first) else Modifier) }
            item(key = "cuenta") { FilterCount(series, t(if (series) R.string.genre_shows_count else R.string.genre_movies_count, shown.size, g.name.lowercase(Lang.locale()))) }
            if (shown.isEmpty()) item { Text(t(R.string.none_with_filter), color = Fb.Texto2) }
            val keyOf = { x: Any -> if (x is Movie) x.key else (x as Show).key }
            val firstKey = shown.firstOrNull()?.let(keyOf)
            posterGrid(shown, cols, { "genero/" + keyOf(it) }) { x, mod ->
                val f = if (keyOf(x) == firstKey) Modifier.focusRequester(first) else Modifier
                when (x) { is Movie -> MoviePoster(x, mod, f); is Show -> ShowPoster(x, mod, f) }
            }
        }
    }
}

/** Una saga (nivel 2 de Pelis o Inicio, beta 35): título, cuántas hay y sus pelis en orden de estreno. */
@Composable
private fun SagaScreen(s: app.flarebelt.scan.Saga, first: FocusRequester, compact: Boolean) {
    val info = app.flarebelt.scan.SagaRepo.info[s.id]
    val n = s.movies.size
    val cols = if (compact) 3 else 6
    Screen(info?.backdrop.orEmpty(), scroll = false) {
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item { Text(s.name, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto) }
            item {
                Text(
                    listOfNotNull(
                        if (info != null && info.released >= n) t(R.string.saga_on_disk_of, n, info.released) else tp(R.plurals.movies_on_disk, n, n),
                        tp(R.plurals.watched_f, s.watched, s.watched),
                        t(R.string.release_order),
                    ).joinToString(" · "),
                    color = Fb.Texto2,
                )
            }
            val firstKey = s.movies.first().key
            posterGrid(s.movies, cols, { "saga/" + it.key }) { m, mod ->
                MoviePoster(m, mod, if (m.key == firstKey) Modifier.focusRequester(first) else Modifier)
            }
        }
    }
}

/**
 * Otros videos (nivel 2 de Index): por carpeta, el más nuevo primero. Volver sube a Index.
 * Beta 59: arriba, «Volver a buscar los no reconocidos» con la fecha de la última búsqueda. El foco arranca ahí y,
 * si las filas se van (TMDb las reconoce), vuelve ahí: está siempre, con la lista vacía o llena.
 */
@Composable
private fun OthersScreen(lib: Lib, first: FocusRequester) {
    val others = lib.others
    val scope = rememberCoroutineScope()
    val busy = Library.tmdbBusy
    val day = remember { java.text.SimpleDateFormat("d/M HH:mm", app.flarebelt.Lang.locale()) }
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "titulo") { Text(t(R.string.other_videos), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto) }
        item(key = "buscar") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(
                    if (busy) t(R.string.searching_tmdb) else t(R.string.retry_unmatched),
                    Modifier.focusRequester(first).keep("o/buscar"),
                ) { if (!busy && Tmdb.hasKey) scope.launch { Library.reidentify() } }
                Text(
                    (Library.tmdb ?: (if (Library.lastRetry > 0) t(R.string.last_search, day.format(java.util.Date(Library.lastRetry))) else t(R.string.not_retried_yet))) +
                        t(R.string.retry_note),
                    color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (others.isEmpty()) {
            item(key = "vacio") {
                Text(t(R.string.others_empty), color = Fb.Texto2)
            }
            return@LazyColumn
        }
        item(key = "cuenta") { Text(tp(R.plurals.others_count, others.size, others.size), color = Fb.Texto2) }
        others.groupBy { it.folder }.forEach { (folder, list) ->
            item(key = "f/" + folder) {
                Text(folder.ifEmpty { t(R.string.root) }, style = MaterialTheme.typography.titleLarge, color = Fb.Texto, modifier = Modifier.padding(top = 8.dp))
            }
            items(list.size, key = { "o" + list[it].version.fingerprint }) { i ->
                // Si TMDb lo reconoce y se va a Pelis, el foco pasa al de al lado (beta 21); si no queda ninguno, al botón.
                val fp = list[i].version.fingerprint
                Box(Modifier.keep("o$fp", list.getOrNull(i + 1)?.let { "o" + it.version.fingerprint }, list.getOrNull(i - 1)?.let { "o" + it.version.fingerprint }, "o/buscar")) {
                    OtherRow(list[i], Modifier)
                }
            }
        }
    }
}

/** Mientras el índice se pone al día (o si lo que se abrió ya no está). */
@Composable
private fun Gone(first: FocusRequester) {
    Column(Modifier.padding(36.dp)) {
        Text(t(R.string.updating), style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
        OutlinedButton(onClick = { Nav.back() }, modifier = Modifier.padding(top = 16.dp).focusRequester(first).focusRing(RoundedCornerShape(50))) { Text(t(R.string.back)) }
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

/** Siempre el mismo botón (si cambiara de tipo, el foco se escapa al menú): solo cambian colores y borde. */
@Composable
internal fun Pill(text: String, me: Modifier = Modifier, strong: Boolean = false, onClick: () -> Unit) {
    val fs = rememberFill()
    Button(
        onClick = onClick,
        colors = if (strong) fillColors(fs)
        else ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = Fb.AcentoSuave),
        border = if (strong) null else androidx.compose.foundation.BorderStroke(1.dp, Fb.AcentoSuave.copy(alpha = 0.6f)),
        modifier = me.fillFocus(fs).focusRing(RoundedCornerShape(50)),
    ) { Text(text) }
}

/** Cabecera común de la ficha: póster a la izquierda, datos y botones a la derecha. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Head(
    poster: String, title: String, lines: List<String>, overview: String, compact: Boolean,
    below: @Composable () -> Unit = {}, info: @Composable () -> Unit = {}, buttons: @Composable () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Big(poster, title, compact)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto, maxLines = 2, overflow = TextOverflow.Ellipsis)
            info()
            lines.forEach { Text(it, color = Fb.Texto2) }
            if (overview.isNotBlank()) Text(overview, color = Fb.Texto, maxLines = if (compact) 6 else 7, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp).widthIn(max = 900.dp))
            // Si no entran en un renglón, bajan al siguiente (beta 26: la serie tiene más botones).
            // Beta 134 (Ber, tele vieja): con el foco en estos botones la ficha vuelve al tope, para que se vea el
            // título; solo baja lo justo si los botones no entran en la pantalla. Antes Compose la corría para
            // acomodar «Reproducir» y el título quedaba cortado arriba.
            val fs = LocalFichaScroll.current
            val scope = rememberCoroutineScope()
            val density = androidx.compose.ui.platform.LocalDensity.current
            var rowAt by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
            var had by remember { mutableStateOf(false) }
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 12.dp)
                    .onGloballyPositioned { rowAt = it }
                    .onFocusChanged { f ->
                        val now = f.hasFocus
                        if (now && !had && fs != null) scope.launch {
                            withFrameNanos { }; withFrameNanos { }; withFrameNanos { }
                            fs.top(rowAt, with(density) { 24.dp.toPx() })
                        }
                        had = now
                    },
            ) { buttons() }
            below()
        }
    }
}

@Composable
private fun Screen(backdrop: String = "", scroll: Boolean = true, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        // Fondo de TMDb arriba a la derecha, fundido con el fondo de la app (docs/UI.md, ficha de película).
        // Beta 97 (Ber): el fondo ocupa toda la pantalla y se funde recién abajo; a la izquierda se oscurece
        // (dentro de la imagen) para que el texto se lea. Antes: 68% del ancho, 16:9, arriba a la derecha.
        if (backdrop.isNotBlank()) Box(Modifier.fillMaxSize()) {
            AsyncImage(
                model = Tmdb.backdrop(backdrop), contentDescription = null, contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
                    .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen; alpha = 0.6f }
                    .drawWithContent {
                        drawContent()
                        drawRect(Brush.horizontalGradient(0f to Color(0xE6000000), 0.4f to Color(0x88000000), 0.72f to Color.Transparent))
                        drawRect(Brush.verticalGradient(0f to Color.Black, 0.6f to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                    },
            )
        }
        // Sin scroll propio cuando adentro va una lista que ya se desplaza (saga, beta 35).
        if (!scroll) content()
        else {
            val fs = remember { FichaScroll(androidx.compose.foundation.ScrollState(0)) }
            androidx.compose.runtime.CompositionLocalProvider(LocalFichaScroll provides fs) {
                Column(
                    Modifier.fillMaxSize().onGloballyPositioned { fs.view = it }
                        .verticalScroll(fs.state).padding(horizontal = 36.dp, vertical = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { content() }
            }
        }
    }
}

/** El desplazamiento de la ficha, para que los botones de arriba la vuelvan al tope (beta 134). */
private class FichaScroll(val state: androidx.compose.foundation.ScrollState) {
    var view: androidx.compose.ui.layout.LayoutCoordinates? = null

    /** Al tope; si el renglón [row] no entra entero, baja lo justo para que se vea (con [margin] abajo). */
    suspend fun top(row: androidx.compose.ui.layout.LayoutCoordinates?, margin: Float) {
        val v = view
        var to = 0
        if (v != null && row != null && v.isAttached && row.isAttached) {
            val bottom = v.localBoundingBoxOf(row, clipBounds = false).bottom + state.value
            to = (bottom + margin - v.size.height).toInt().coerceAtLeast(0)
        }
        if (state.value != to) state.animateScrollTo(to)
    }
}

private val LocalFichaScroll = androidx.compose.runtime.staticCompositionLocalOf<FichaScroll?> { null }

private fun versionText(v: Version) = listOfNotNull(
    v.quality.ifEmpty { null }, humanSize(v.size), v.sources.joinToString(t(R.string.and_join)), if (v.available) null else t(R.string.disconnected),
).joinToString(" · ")

/**
 * Elegir versión, en el encabezado: un botón por archivo ("4K DV", "1080p"). Siempre hay una elegida
 * (la única o la mejor disponible); "Reproducir" y los datos técnicos de abajo son de esa.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun VersionPicker(vs: List<Version>, sel: Version, onPick: (Version) -> Unit) {
    // Beta 127 (maqueta design/mockups/versiones): tarjetas, no píldoras, para no confundirlas con las acciones.
    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            t(R.string.versions_title).uppercase(Lang.locale()), color = Fb.Texto2,
            style = MaterialTheme.typography.labelLarge, letterSpacing = 2.sp,
        )
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
            // Lugar para el tilde, que asoma por arriba a la derecha.
            modifier = Modifier.padding(top = 6.dp, end = 10.dp),
        ) {
            vs.forEach { v -> VersionCard(v, v == sel) { onPick(v) } }
        }
    }
}

/**
 * Una versión: ícono de película con el formato (MKV, MP4), la calidad grande y el tamaño abajo.
 * La elegida lleva borde de luz y tilde; las desconectadas, atenuadas. Es siempre el mismo botón (el foco no se escapa).
 */
@Composable
private fun VersionCard(v: Version, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    val fs = rememberFill()
    val edge = if (on) Brush.linearGradient(listOf(Fb.AcentoSuave, Fb.Acento, Color(0xFF6A5CFF))) else glassEdge
    Box {
        Button(
            onClick = onClick, shape = shape,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (fs.focused) Color(0xFF16233A) else Fb.Superficie.copy(alpha = 0.9f), contentColor = Fb.Texto,
            ),
            border = androidx.compose.foundation.BorderStroke(if (on) 2.dp else 1.dp, edge),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 22.dp, top = 10.dp, bottom = 10.dp),
            modifier = Modifier.fillFocus(fs).focusRing(shape),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.alpha(if (v.available) 1f else 0.55f),
            ) {
                FormatIcon(v.fileName)
                Column {
                    Text(qualityLabel(v) ?: t(R.string.version), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(humanSize(v.size), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        if (!v.available) {
                            Icon(androidx.compose.material.icons.Icons.Outlined.PowerOff, null, tint = Fb.Texto2, modifier = Modifier.size(16.dp))
                            Text(t(R.string.disconnected), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                    }
                }
            }
        }
        if (on) Box(
            Modifier.align(Alignment.TopEnd).offset(x = 9.dp, y = (-9).dp).size(24.dp)
                .background(Fb.Acento, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text("✓", color = Fb.Fondo, fontSize = 14.sp, fontWeight = FontWeight.Bold, lineHeight = 14.sp) }
    }
}

/** Ícono de película con la etiqueta del formato del archivo (MKV celeste, MP4 amarillo, otros celeste). */
@Composable
private fun FormatIcon(fileName: String) {
    val ext = fileName.substringAfterLast('.', "").uppercase().take(4)
    Box(Modifier.size(width = 40.dp, height = 42.dp)) {
        Icon(
            androidx.compose.material.icons.Icons.Outlined.Movie, null, tint = Fb.AcentoSuave,
            modifier = Modifier.size(34.dp).align(Alignment.TopCenter),
        )
        if (ext.isNotEmpty()) Text(
            ext, color = Fb.Fondo, fontSize = 10.sp, fontWeight = FontWeight.Bold, lineHeight = 11.sp, maxLines = 1,
            modifier = Modifier.align(Alignment.BottomCenter)
                .background(if (ext == "MP4") Fb.Empezada else Fb.Acento, RoundedCornerShape(3.dp)).padding(horizontal = 4.dp),
        )
    }
}

/** "4K DV", y si dos versiones dicen lo mismo, con el tamaño. Las desconectadas lo avisan. */
private fun versionChip(v: Version, all: List<Version>): String {
    val base = qualityLabel(v) ?: t(R.string.version)
    val twin = all.count { (qualityLabel(it) ?: t(R.string.version)) == base } > 1
    return base + (if (twin) " · " + humanSize(v.size) else "") + if (v.available) "" else t(R.string.disconnected_suffix)
}

/** Un cuadro de datos: título y renglones enfocables (así el control baja y la pantalla se desplaza). */
@Composable
private fun InfoBox(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Fb.Superficie.copy(alpha = 0.86f))
            .border(1.dp, glassEdge, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Fb.Texto, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    // Beta 93: la fila se ilumina entera, pero para el control está a la izquierda (lo enfocable es el nombre):
    // así, al bajar, el foco va a lo de abajo a la izquierda (un botón chico) y no a la fila siguiente del medio.
    Row(Modifier.fillMaxWidth().focusRing(RoundedCornerShape(8.dp)).padding(vertical = 3.dp, horizontal = 4.dp)) {
        Text(label, color = Fb.Texto2, modifier = Modifier.width(150.dp).focusable())
        Text(value, color = Fb.Texto, modifier = Modifier.weight(1f))
    }
}

/** Tabla: una fila por pista, en columnas. */
@Composable
private fun Table(head: List<String>, weights: List<Float>, rows: List<List<String>>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        head.forEachIndexed { i, h -> Text(h, color = Fb.Texto2, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(weights[i])) }
    }
    rows.forEach { r ->
        Row(Modifier.fillMaxWidth().focusRing(RoundedCornerShape(8.dp)).padding(vertical = 4.dp, horizontal = 4.dp)) {
            r.forEachIndexed { i, c -> Text(c, color = Fb.Texto, modifier = Modifier.weight(weights[i]).then(if (i == 0) Modifier.focusable() else Modifier)) }
        }
    }
}

/** Todo lo técnico de la versión elegida: Video, Audio, Subtítulos (cuadro aparte) y Archivo. */
@Composable
private fun TechPanel(v: Version) {
    val t = v.tech
    // Sin foco: cuando llega el análisis este renglón se reemplaza, y si tuviera el foco se iría al menú.
    if (t == null) InfoBox(t(R.string.video_audio)) { Text(t(R.string.not_analyzed), color = Fb.Texto2) }
    t?.video?.let { vi ->
        InfoBox(t(R.string.video)) {
            InfoLine(t(R.string.resolution), listOfNotNull(resolutionLabel(vi.width, vi.height).ifEmpty { null }, if (vi.width > 0) "${vi.width}×${vi.height}" else null).joinToString(" · "))
            InfoLine("HDR", hdrLabel(vi).ifEmpty { t(R.string.no_sdr) } + if (vi.dvProfile > 0 && vi.dvCompat == 1) t(R.string.hdr10_compatible) else "")
            InfoLine(t(R.string.codec), listOfNotNull(vi.codec.ifEmpty { null }, if (vi.bits > 0) t(R.string.bits, vi.bits) else null).joinToString(" · "))
            if (vi.fps > 0) InfoLine(t(R.string.frame_rate), "%.3f".format(app.flarebelt.Lang.locale(), vi.fps).trimEnd('0').trimEnd(',', '.') + t(R.string.fps_suffix))
            if (t.durationMs > 0) InfoLine(t(R.string.duration), clock(t.durationMs))
        }
    }
    if (t != null && t.audio.isNotEmpty()) InfoBox(t(R.string.audio_n, t.audio.size)) {
        Table(
            listOf(t(R.string.language), t(R.string.codec), t(R.string.channels), "", t(R.string.name)), listOf(1.2f, 1f, 0.8f, 1.2f, 1.8f),
            t.audio.map { a ->
                listOf(
                    langName(a.lang).ifEmpty { t(R.string.no_language) }, a.codec, channelsLabel(a.channels),
                    listOfNotNull(if (a.atmos) "Atmos" else null, if (a.default) t(R.string.default_cap) else null).joinToString(" · "), a.name,
                )
            },
        )
    }
    val ext by androidx.compose.runtime.produceState<List<app.flarebelt.scan.ExternalSub>>(emptyList(), v.fingerprint, app.flarebelt.scan.OpenSubs.saves) {
        value = runCatching { Library.externalSubsOf(v.fingerprint) }.getOrDefault(emptyList())
    }
    // Beta 68: subtítulos online. Al cerrar la ventanita, el foco vuelve al botón.
    var online by remember(v.fingerprint) { mutableStateOf(false) }
    val onlineBtn = remember { FocusRequester() }
    val panelScope = rememberCoroutineScope()
    if (online) OnlineSubsDialog(v) {
        online = false
        panelScope.launch { kotlinx.coroutines.delay(150); runCatching { onlineBtn.requestFocus() } }
    }
    if (t != null || ext.isNotEmpty() || app.flarebelt.scan.OpenSubs.configured) InfoBox(t(R.string.subs_n, (t?.subs?.size ?: 0) + ext.size)) {
        // Externos (beta 43): «Peli.es.srt» al lado del video.
        if (ext.isNotEmpty()) InfoLine(
            t(R.string.external),
            ext.joinToString(" · ") { x ->
                langName(x.lang).ifEmpty { t(R.string.no_language) } + (if (x.forced) t(R.string.forced_suffix) else "") + " (.${x.format})"
            },
        )
        if (t == null) Unit
        else if (t.subs.isEmpty()) InfoLine(t(R.string.embedded), t(R.string.none_has))
        else {
            // Solo el idioma, en 3 columnas llenadas de arriba abajo (beta 22): la lista queda tres veces más corta.
            val cells = t.subs.map { x ->
                langName(x.lang).ifEmpty { t(R.string.no_language) } +
                    listOfNotNull(if (x.forced) "forzados" else null, if (x.default) t(R.string.default_low) else null).joinToString("") { " · $it" }
            }
            // Beta 61: primero los idiomas preferidos (Ajustes); el resto, plegado en «+N idiomas más».
            val (mine, rest) = app.flarebelt.scan.splitPreferred(t.subs.map { it.lang }, SubsPref.langs)
            var open by remember(v.fingerprint) { mutableStateOf(false) }
            @Composable fun grid(idx: List<Int>) {
                val rows = (idx.size + 2) / 3
                for (r in 0 until rows) {
                    Row(Modifier.fillMaxWidth().focusRing(RoundedCornerShape(8.dp)).padding(vertical = 4.dp, horizontal = 4.dp)) {
                        for (c in 0 until 3) Text(idx.getOrNull(c * rows + r)?.let { cells[it] }.orEmpty(), color = Fb.Texto, modifier = Modifier.weight(1f).then(if (c == 0) Modifier.focusable() else Modifier))
                    }
                }
            }
            if (mine.isEmpty()) InfoLine(t(R.string.in_your_languages), t(R.string.none_m)) else grid(mine)
            if (rest.isNotEmpty()) {
                // Siempre el mismo botón (solo cambia el texto): el foco no se va.
                Pill(if (open) t(R.string.hide_other_languages) else tp(R.plurals.more_languages, rest.size, rest.size), Modifier.padding(top = 4.dp)) { open = !open }
                if (open) grid(rest)
            }
        }
        if (app.flarebelt.scan.OpenSubs.configured && v.available) {
            Pill(t(R.string.search_subs_online), Modifier.focusRequester(onlineBtn).padding(top = 4.dp)) { online = true }
        }
    }
    InfoBox(t(R.string.file)) {
        InfoLine(t(R.string.name), v.fileName)
        InfoLine(t(R.string.size), humanSize(v.size))
        InfoLine(t(R.string.source), v.sources.joinToString(t(R.string.and_join)) + if (v.available) "" else t(R.string.disconnected_suffix))
        v.locations.forEachIndexed { i, l -> InfoLine(if (i == 0) t(R.string.location) else "", l) }
    }
}

private fun guessOf(path: String) = NameParser.parse(path)

/** "Vista ✓" o "Empezada 22%" (null = sin ver). */
private fun watchBadge(w: WatchRow?): String? = when {
    w == null -> null
    w.watched -> t(R.string.watched_check)
    w.started -> t(R.string.started_pct, w.percent)
    else -> null
}

private fun watchLine(w: WatchRow?): String? = when {
    w == null -> null
    w.watched -> t(R.string.watched_on, java.text.SimpleDateFormat("d MMM yyyy", Lang.locale()).format(java.util.Date(w.watchedAt.takeIf { it > 0 } ?: w.lastPlayed)))
    w.started -> t(R.string.started_at, clock(w.position)) + (if (w.duration > 0) t(R.string.of_duration_pct, clock(w.duration), w.percent) else "")
    else -> null
}

@Composable
private fun MovieScreen(m: Movie, first: FocusRequester, compact: Boolean) {
    val scope = rememberCoroutineScope()
    val fps = m.versions.map { it.fingerprint }
    // La versión elegida: arranca en la mejor (o la única).
    var pick by remember(m.key) { mutableStateOf(bestOf(m.versions).fingerprint) }
    val sel = m.versions.firstOrNull { it.fingerprint == pick } ?: bestOf(m.versions)
    Screen(m.backdrop) {
        Head(
            m.poster, m.title,
            listOfNotNull(
                if (m.original.isNotBlank() && m.original != m.title) t(R.string.original_title, m.original) else null,
                if (m.releaseDate.isNotBlank()) t(R.string.release_date, fecha(m.releaseDate)) else null,
                if (m.manual) t(R.string.fixed_manually) else null,
            ),
            m.overview, compact,
            below = { VersionPicker(m.versions, sel) { pick = it.fingerprint } },
            // Beta 81: año · género · duración e insignias, como en el destacado.
            info = {
                InfoLine(m.year, app.flarebelt.scan.GenreRepo.byMovie[m.tmdbId]?.mapNotNull { app.flarebelt.scan.GenreRepo.names[it] }?.take(2)?.joinToString(", ")?.ifEmpty { null }, sel.tech?.durationMs ?: 0, m.rating)
                InfoBadges(sel, Modifier.padding(top = 4.dp, bottom = 4.dp))
            },
        ) {
            PlayButtons(sel, m.watch, m.key, m.title, first, scope)
            Pill(if (m.watched) t(R.string.mark_unwatched) else t(R.string.mark_watched)) { scope.launch { Player.mark(m.key, !m.watched) } }
            Pill(t(R.string.search_tmdb)) {
                val g = guessOf(m.versions.first().path) as? Guess.Movie
                Nav.open(Level.SearchL(fps, true, g?.title ?: m.title, g?.year ?: m.year.toIntOrNull(), m.key, m.versions.map { versionText(it) + " · " + it.fileName }))
            }
            if (m.manual) Pill(t(R.string.back_to_auto)) { scope.launch { Library.automatic(fps); Nav.back() } }
            SimklLink(m.tmdbId, show = false)
        }
        watchLine(m.watch)?.let { Text(it, color = Fb.AcentoSuave) }
        StarRow(m.key, m.title, compact)
        TechPanel(sel)
        CastRow(m.tmdbId, movie = true)
        ImagesBox("m${m.tmdbId}", m.tmdbId, true, m.title)
        RemoveBox(sel, last = m.versions.size == 1) { Library.markOther(fps) }
    }
}

@Composable
private fun ShowScreen(s: Show, first: FocusRequester, compact: Boolean) {
    val scope = rememberCoroutineScope()
    // Marcar en bloque (beta 26): qué botón está trabajando, la pregunta de "Al día" y lo que deshace.
    var busy by remember(s.key) { mutableStateOf<String?>(null) }
    var askAll by remember(s.key) { mutableStateOf<List<String>?>(null) }
    var undo by remember(s.key) { mutableStateOf<List<WatchRow>?>(null) }
    var unassign by remember(s.key) { mutableStateOf<List<app.flarebelt.scan.FolderRule>?>(null) }
    var quitShow by remember(s.key) { mutableStateOf(false) }
    LaunchedEffect(s.tmdbId) { SeasonInfos.load(s.tmdbId) }
    suspend fun watches() = Library.dao.watchesStarting("${s.key}:")
    fun work(tag: String, f: suspend () -> Unit) {
        if (busy != null) return
        busy = tag
        scope.launch { try { f() } finally { busy = null } }
    }
    Screen(s.backdrop) {
        Head(
            s.poster, s.title,
            listOfNotNull(
                listOfNotNull(s.year.ifEmpty { null }, if (s.rating > 0) "★ %.1f".format(app.flarebelt.Lang.locale(), s.rating) else null).joinToString(" · ").ifEmpty { null },
                if (s.original.isNotBlank() && s.original != s.title) t(R.string.original_title, s.original) else null,
                t(R.string.eps_in_seasons, s.episodes.size, s.seasons.size) + if (s.upToDate) t(R.string.caught_up) else tp(R.plurals.watched_m, s.watchedCount, s.watchedCount),
                if (s.manual) t(R.string.fixed_manually) else null,
            ),
            s.overview, compact,
        ) {
            // Seguir: el último empezado; si no, el primero sin ver.
            val next = s.episodes.filter { it.started }.maxByOrNull { it.watch?.lastPlayed ?: 0 } ?: s.episodes.firstOrNull { !it.watched }
            if (next != null) {
                val label = t(R.string.se_short, next.season, next.number)
                val v = bestOf(next.versions)
                val q = qualityLabel(v)?.let { " · $it" } ?: ""
                Pill(if (next.started) t(R.string.resume_label_from, label, "", clock(next.watch!!.position)) else t(R.string.play_label, label, ""), Modifier.focusRequester(first), strong = true) {
                    scope.launch { Player.play(v, next.key, "${s.title} · $label$q") }
                }
            }
            Pill(t(R.string.search_tmdb), if (next == null) Modifier.focusRequester(first) else Modifier, strong = next == null) {
                val g = guessOf(s.episodes.first().versions.first().path) as? Guess.Episode
                Nav.open(Level.SearchL(s.fingerprints, false, g?.show ?: s.title, g?.year, s.key))
            }
            // Interruptor «Próximamente» (beta 32): la serie entra en la pantalla Próximamente. Mismo botón, cambia el texto.
            if (s.tmdbId > 0) Pill(if (app.flarebelt.scan.SoonRepo.isPinned(s.tmdbId)) t(R.string.upcoming_check) else t(R.string.upcoming), Modifier.keep("serie/prox", "serie/aldia")) {
                val on = !app.flarebelt.scan.SoonRepo.isPinned(s.tmdbId)
                app.flarebelt.scan.SoonRepo.toggle(s.tmdbId)
                Aviso.show(if (on) t(R.string.will_show_upcoming) else t(R.string.not_in_upcoming))
            }
            // "Al día" y su "Deshacer" son el mismo botón (si cambiara de tipo, el foco se escapa).
            Pill(
                when { busy == "todo" -> t(R.string.searching_episodes); undo != null -> t(R.string.undo_caught_up); else -> t(R.string.caught_up) },
                Modifier.keep("serie/aldia", "serie/orden"),
            ) {
                val u = undo
                if (u != null) work("todo") { Player.restore(u); undo = null }
                else work("todo") {
                    val list = unwatchedAired(s.key, Library.episodesFor(s) { it > 0 }, watches().associateBy { it.key })
                    if (list.isEmpty()) Player.notice = t(R.string.all_caught_up) else askAll = list
                }
            }
            if (s.manual) Pill(t(R.string.back_to_auto)) { scope.launch { Library.automatic(s.fingerprints); Nav.back() } }
            SimklLink(s.tmdbId, show = true)
        }
        StarRow(s.key, s.title, compact)
        // Beta 49: con más de una temporada, acá van las tarjetas de temporada (nivel 3 = la temporada). Con una sola, los capítulos directo.
        val multi = s.seasons.size > 1
        if (multi) SeasonCards(s)
        // Orden de los capítulos (beta 26): del primero o del más nuevo arriba. Vale para todas las series.
        val newest = ViewPrefs.episodesNewest
        val groups = s.episodes.groupBy { it.season }.toSortedMap().entries.map { it.key to it.value }
            .let { g -> if (newest) g.reversed().map { (n, l) -> n to l.reversed() } else g }
        // Cada temporada y capítulo por su número: si entra uno nuevo, el foco sigue en el mismo (beta 21).
        val all = if (multi) emptyList() else groups.flatMap { (_, l) -> l.map { it.key } }
        if (!multi) Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t(R.string.episodes), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Pill(if (newest) t(R.string.order_newest) else t(R.string.order_first), Modifier.keep("serie/orden", "serie/aldia", all.firstOrNull())) {
                ViewPrefs.toggleEpisodeOrder()
            }
        }
        if (!multi) groups.forEach { (season, eps) ->
            key(t(R.string.s_short, season)) {
                val seen = eps.all { it.watched }
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text(if (season == 0) t(R.string.specials) else t(R.string.season_n, season), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
                    Pill(
                        when { busy == t(R.string.s_short, season) -> t(R.string.marking); seen -> t(R.string.mark_season_unwatched); else -> t(R.string.mark_season_watched) },
                        Modifier.keep("T$season/marcar", eps.firstOrNull()?.key, "serie/orden"),
                    ) {
                        work(t(R.string.s_short, season)) {
                            val w = watches()
                            if (seen) Player.markMany(watchedInSeason(s.key, season, w), false)
                            else Player.markMany(unwatchedInSeason(s.key, season, Library.episodesFor(s) { it == season }, w.associateBy { it.key }), true)
                        }
                    }
                }
                eps.forEach { e ->
                    key(e.key) {
                        val i = all.indexOf(e.key)
                        EpisodeRow(e, Modifier.keep(e.key, all.getOrNull(i + 1), all.getOrNull(i - 1)), seasonPoster(s, e.season))
                    }
                }
            }
        }
        // Próximamente (beta 41, REQUISITOS §9): con el interruptor prendido, lo que todavía no salió, apagado y en gris.
        if (s.tmdbId > 0 && app.flarebelt.scan.SoonRepo.isPinned(s.tmdbId)) UpcomingSection(s)
        // Carpeta asignada (beta 48): de dónde salen los capítulos, y cómo deshacerlo.
        val rules = app.flarebelt.scan.FolderRepo.forShow(s.tmdbId)
        if (rules.isNotEmpty()) InfoBox(t(R.string.assigned_folder)) {
            rules.forEach { r ->
                Text("📁 ${r.sourceName}" + (if (r.dir.isEmpty()) "" else " / " + r.dir.replace("/", " / ")), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            }
            Text(t(R.string.assigned_folder_text), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            Pill(t(R.string.remove_assignment), Modifier.padding(top = 6.dp).keep("serie/carpeta", all.lastOrNull(), "serie/orden")) { unassign = rules }
        }
        CastRow(s.tmdbId, movie = false)
        ImagesBox("t${s.tmdbId}", s.tmdbId, false, s.title)
        // Beta 60: quitar la serie entera (opción A de Ber): solo de FlareBelt, sin tocar archivos ni Simkl.
        InfoBox(t(R.string.remove_show)) {
            Text(t(R.string.remove_show_text, s.fingerprints.size) +
                t(R.string.new_episode_enters), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            Pill(t(R.string.remove_show_library), Modifier.padding(top = 6.dp).keep("serie/quitar", "serie/carpeta", all.lastOrNull(), "serie/orden")) { quitShow = true }
        }
        Text(if (multi) t(R.string.hint_ok_season) else t(R.string.hint_ok_episode), color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall)
    }
    if (quitShow) Ask(
        t(R.string.remove_show_confirm, s.fingerprints.size, s.title),
        t(R.string.yes_remove), t(R.string.no),
        title = t(R.string.remove_show_q),
        note = t(R.string.show_again_hint),
        danger = true,
        onYes = {
            quitShow = false
            val fps = s.fingerprints
            val title = s.title
            Nav.back()
            app.flarebelt.scan.Remover.excludeShow(fps, title) { Aviso.show(t(R.string.show_removed)) }
        },
        onNo = { quitShow = false },
    )
    unassign?.let { rules ->
        Ask(
            t(R.string.unassign_text),
            t(R.string.yes), t(R.string.no),
            title = t(R.string.unassign_q),
            onYes = {
                unassign = null
                scope.launch {
                    rules.forEach { Library.unassignFolder(it) }
                    Aviso.show(t(R.string.unassigned, s.title))
                    Nav.back()
                }
            },
            onNo = { unassign = null },
        )
    }
    askAll?.let { list ->
        Ask(
            if (list.size == 1) t(R.string.mark_missing_one_q) else t(R.string.mark_missing_n_q, list.size),
            t(R.string.yes_caught_up), t(R.string.cancel),
            onYes = { askAll = null; work("todo") { undo = Player.markMany(list, true) } },
            onNo = { askAll = null },
        )
    }
}

/** Temporadas según TMDb (beta 49), en memoria: una consulta por serie mientras la app está abierta. */
private object SeasonInfos {
    val map = androidx.compose.runtime.mutableStateMapOf<Long, List<Tmdb.SeasonInfo>>()
    private val asked = HashSet<Long>()
    private var lang = ""
    suspend fun load(id: Long) {
        if (id <= 0 || !Tmdb.hasKey) return
        // Si cambió el idioma (2026-12-10), lo guardado en memoria queda viejo.
        val l = Tmdb.lang()
        if (l != lang) { lang = l; synchronized(asked) { asked.clear() }; map.clear() }
        if (!synchronized(asked) { asked.add(id) }) return
        runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Tmdb.seasonsInfo(id) } }
            .onSuccess { map[id] = it }
            .onFailure { synchronized(asked) { asked.remove(id) } }
    }
}

/** Póster de la temporada (TMDb); si no hay, el de la serie. */
private fun seasonPoster(s: Show, season: Int): String =
    SeasonInfos.map[s.tmdbId]?.firstOrNull { it.number == season }?.poster?.ifBlank { null } ?: s.poster

private fun seasonName(n: Int, info: Tmdb.SeasonInfo?) =
    if (n == 0) t(R.string.specials) else info?.name?.takeIf { it.isNotBlank() && !Regex("(?i)^(temporada|season) \\d+$").matches(it) }?.let { t(R.string.season_n_dot, n, it) } ?: t(R.string.season_n, n)

/** Nivel 2 de la serie (beta 49): una tarjeta por temporada con su póster y cuánto se vio. OK abre la temporada. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SeasonCards(s: Show) {
    LaunchedEffect(s.tmdbId) { SeasonInfos.load(s.tmdbId) }
    val infos = SeasonInfos.map[s.tmdbId].orEmpty().associateBy { it.number }
    val newest = ViewPrefs.episodesNewest
    val seasons = s.seasons.let { if (newest) it.reversed() else it }
    val keys = seasons.map { t(R.string.s_short, it) }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(t(R.string.seasons), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
        Pill(if (newest) t(R.string.order_newest) else t(R.string.order_first), Modifier.keep("serie/orden", "serie/aldia", keys.firstOrNull())) {
            ViewPrefs.toggleEpisodeOrder()
        }
    }
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        seasons.forEachIndexed { i, n ->
            key("T$n") {
                val eps = s.episodes.filter { it.season == n }
                val seen = eps.count { it.watched }
                val info = infos[n]
                Column(
                    Modifier.width(150.dp).then(Nav.mark("T$n")).keep("T$n", keys.getOrNull(i + 1), keys.getOrNull(i - 1))
                        .focusRing(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(10.dp)).glass(RoundedCornerShape(10.dp))
                        .clickable { Nav.open(Level.SeasonL(s.key, n), "T$n") },
                ) {
                    Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).background(Fb.Linea)) {
                        val p = info?.poster?.ifBlank { null } ?: s.poster
                        if (p.isNotBlank()) AsyncImage(Tmdb.poster(p, 185), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        // Beta 90: temporada vista = «Vista» arriba a la izquierda, como en los pósters.
                        if (eps.isNotEmpty() && seen == eps.size) Text(
                            t(R.string.watched_f1), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
                            modifier = Modifier.align(Alignment.TopStart).background(Fb.Acento, RoundedCornerShape(bottomEnd = 8.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
                        )
                    }
                    // Barra de lo visto.
                    Box(Modifier.fillMaxWidth().height(4.dp).background(Fb.Linea)) {
                        if (seen > 0) Box(Modifier.fillMaxWidth(seen.toFloat() / eps.size.coerceAtLeast(1)).height(4.dp).background(Fb.Acento))
                    }
                    Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(if (n == 0) t(R.string.specials) else t(R.string.season_n, n), color = Fb.Texto, fontWeight = FontWeight.SemiBold, maxLines = 1)
                        Text(
                            tp(R.plurals.eps_short, eps.size, eps.size) + if (seen == eps.size) "vista" else tp(R.plurals.watched_m, seen, seen),
                            color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Nivel 3 (beta 49): una temporada. Seguir con el siguiente de esta temporada, marcarla y sus capítulos del disco. */
@Composable
private fun SeasonScreen(s: Show, season: Int, first: FocusRequester, compact: Boolean) {
    val scope = rememberCoroutineScope()
    var busy by remember(s.key, season) { mutableStateOf(false) }
    LaunchedEffect(s.tmdbId) { SeasonInfos.load(s.tmdbId) }
    val info = SeasonInfos.map[s.tmdbId]?.firstOrNull { it.number == season }
    val newest = ViewPrefs.episodesNewest
    val eps = s.episodes.filter { it.season == season }.let { if (newest) it.reversed() else it }
    val keys = eps.map { it.key }
    val seen = eps.all { it.watched }
    Screen(s.backdrop) {
        Head(
            info?.poster?.ifBlank { null } ?: s.poster, s.title + " · " + seasonName(season, info),
            listOfNotNull(
                info?.airDate?.take(4)?.ifBlank { null },
                tp(R.plurals.eps_on_disk, eps.size, eps.size) + if (seen) t(R.string.watched_f1) else eps.count { it.watched }.let { tp(R.plurals.watched_m, it, it) },
            ),
            info?.overview.orEmpty(), compact,
        ) {
            val next = eps.filter { it.started }.maxByOrNull { it.watch?.lastPlayed ?: 0 }
                ?: eps.sortedBy { it.number }.firstOrNull { !it.watched }
            if (next != null) {
                val label = t(R.string.se_short, next.season, next.number)
                val v = bestOf(next.versions)
                val q = qualityLabel(v)?.let { " · $it" } ?: ""
                Pill(if (next.started) t(R.string.resume_label_from, label, "", clock(next.watch!!.position)) else t(R.string.play_label, label, ""), Modifier.focusRequester(first), strong = true) {
                    scope.launch { Player.play(v, next.key, "${s.title} · $label$q") }
                }
            }
            // Mismo botón para marcar y desmarcar: el foco no se mueve.
            Pill(
                when { busy -> t(R.string.marking); seen -> t(R.string.mark_season_unwatched); else -> t(R.string.mark_season_watched) },
                (if (next == null) Modifier.focusRequester(first) else Modifier).keep("temp/marcar", "temp/orden"),
            ) {
                if (busy) return@Pill
                busy = true
                scope.launch {
                    try {
                        val w = Library.dao.watchesStarting("${s.key}:")
                        if (seen) Player.markMany(watchedInSeason(s.key, season, w), false)
                        else Player.markMany(unwatchedInSeason(s.key, season, Library.episodesFor(s) { it == season }, w.associateBy { it.key }), true)
                    } finally { busy = false }
                }
            }
            Pill(if (newest) t(R.string.order_newest) else t(R.string.order_first), Modifier.keep("temp/orden", "temp/marcar", keys.firstOrNull())) {
                ViewPrefs.toggleEpisodeOrder()
            }
        }
        eps.forEachIndexed { i, e ->
            key(e.key) { EpisodeRow(e, Modifier.keep(e.key, keys.getOrNull(i + 1), keys.getOrNull(i - 1)), seasonPoster(s, season)) }
        }
        Text(t(R.string.hint_ok_episode), color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall)
    }
}

/** Capítulos por salir: no se reproducen ni se marcan. Se pueden enfocar solo para que la lista baje hasta ellos. */
@Composable
private fun UpcomingSection(s: Show) {
    val list by androidx.compose.runtime.produceState<List<app.flarebelt.data.EpisodeInfoRow>?>(null, s.key, s.episodes.size) {
        value = runCatching { Library.upcomingFor(s) }.getOrDefault(emptyList())
    }
    val today = remember { java.time.LocalDate.now() }
    Text(t(R.string.upcoming), style = MaterialTheme.typography.titleLarge, color = Fb.Texto2, modifier = Modifier.padding(top = 10.dp))
    val l = list
    when {
        l == null -> Text(t(R.string.searching_tmdb), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        l.isEmpty() -> Text(t(R.string.no_new_episodes), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        else -> l.forEach { e ->
            key("prox/${e.season}/${e.episode}") {
                Text(
                    app.flarebelt.scan.upcomingLine(e, today), color = Fb.Texto2.copy(alpha = 0.7f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(12.dp))
                        .border(1.dp, Fb.Linea2, RoundedCornerShape(12.dp))
                        .focusable().padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        }
    }
}

/**
 * Pregunta con dos botones; el foco arranca en "sí" (beta 26).
 * [note] va en un renglón aparte y resaltado. [danger]: lo que no se deshace, el foco arranca en "no" (beta 27).
 */
@Composable
internal fun Ask(
    text: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit,
    title: String? = null, note: String? = null, danger: Boolean = false,
) {
    val f = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onNo, containerColor = Fb.Superficie,
        title = title?.let { { Text(it, color = Fb.Texto) } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(text, color = Fb.Texto2)
                if (note != null) Text(note, color = if (danger) Fb.Empezada else Fb.AcentoSuave, fontWeight = FontWeight.SemiBold)
            }
        },
        confirmButton = {
            TextButton(onClick = onYes, modifier = (if (danger) Modifier else Modifier.focusRequester(f)).focusRing()) {
                Text(yes, color = if (danger) Fb.Empezada else Color.Unspecified)
            }
        },
        dismissButton = {
            TextButton(onClick = onNo, modifier = (if (danger) Modifier.focusRequester(f) else Modifier).focusRing()) { Text(no) }
        },
    )
    LaunchedEffect(Unit) { withFrameNanos { }; withFrameNanos { }; runCatching { f.requestFocus() } }
}

/** Un capítulo en la lista de la serie (nivel 2): abre el nivel 3. */
@Composable
private fun EpisodeRow(e: Episode, keep: Modifier, fallback: String = "") {
    val qs = e.versions.map { it.quality }.filter { it.isNotEmpty() }.distinct()
    Row(
        keep.then(Nav.mark(e.key)).fillMaxWidth().focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(12.dp))
            .glass(RoundedCornerShape(12.dp)).clickable { Nav.open(Level.EpisodeL(e.key.substringBefore(':'), e.season, e.number), e.key) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        // Beta 50: la imagen del capítulo (TMDb); si no tiene, el póster de la temporada (o de la serie). Visto = más apagada.
        Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Fb.Linea)) {
            val dim = if (e.watched) Modifier.alpha(0.55f) else Modifier
            if (e.still.isNotBlank()) AsyncImage(Tmdb.poster(e.still, 300), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().then(dim))
            else if (fallback.isNotBlank()) AsyncImage(Tmdb.poster(fallback, 185), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize().then(dim))
        }
        Column(Modifier.weight(1f)) {
            Text(
                t(R.string.episode_n, e.number) + if (e.name.isNotBlank()) " · ${e.name}" else "",
                color = if (e.versions.any { it.available }) Fb.Texto else Fb.Empezada, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (e.airDate.isNotBlank()) Text(t(R.string.release_date, dayLabel(e.airDate)), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        }
        if (qs.isNotEmpty()) Text(qs.joinToString(" · ") + if (e.versions.size > 1) t(R.string.versions_suffix, e.versions.size) else "", color = Fb.Texto2)
        watchBadge(e.watch)?.let { Text(it, color = if (e.watched) Fb.AcentoSuave else Fb.Empezada) }
    }
}

/** Nivel 3: un capítulo, con reproducir, sus versiones y corregir. */
@Composable
private fun EpisodeScreen(s: Show, e: Episode, first: FocusRequester, compact: Boolean) {
    val scope = rememberCoroutineScope()
    var fix by remember { mutableStateOf(false) }
    // Beta 26: al marcar, ofrece los anteriores; al desmarcar, los siguientes.
    var more by remember(e.key) { mutableStateOf<Pair<Boolean, List<String>>?>(null) }
    val label = t(R.string.se_short, e.season, e.number)
    var pick by remember(e.key) { mutableStateOf(bestOf(e.versions).fingerprint) }
    val sel = e.versions.firstOrNull { it.fingerprint == pick } ?: bestOf(e.versions)
    LaunchedEffect(s.tmdbId) { SeasonInfos.load(s.tmdbId) }
    Screen(e.still.ifBlank { s.backdrop }) {
        Head(
            seasonPoster(s, e.season), "$label · " + e.name.ifBlank { t(R.string.episode_n, e.number) },
            listOfNotNull(s.title, t(R.string.season_n, e.season), if (e.airDate.isNotBlank()) t(R.string.release_date, dayLabel(e.airDate)) else null),
            e.overview, compact,
            below = { VersionPicker(e.versions, sel) { pick = it.fingerprint } },
        ) {
            PlayButtons(sel, e.watch, e.key, "${s.title} · $label", first, scope)
            Pill(if (e.watched) t(R.string.mark_unwatched_m) else t(R.string.mark_watched_m)) {
                val to = !e.watched
                scope.launch {
                    Player.mark(e.key, to)
                    val w = Library.dao.watchesStarting("${s.key}:")
                    val list = if (to) unwatchedBefore(
                        s.key, e.season, e.number,
                        Library.episodesFor(s) { if (e.season == 0) it == 0 else it in 1..e.season }, w.associateBy { it.key },
                    ) else watchedAfter(s.key, e.season, e.number, w)
                    if (list.isNotEmpty()) more = to to list
                }
            }
            Pill(t(R.string.fix_season_episode)) { fix = true }
        }
        watchLine(e.watch)?.let { Text(it, color = Fb.AcentoSuave) }
        TechPanel(sel)
        RemoveBox(sel, last = e.versions.size == 1) { Library.markOther(e.versions.map { it.fingerprint }) }
    }
    more?.let { (to, list) ->
        val n = list.size
        Ask(
            when {
                to && n == 1 -> t(R.string.mark_prev_one_q)
                to -> t(R.string.mark_prev_n_q, n)
                n == 1 -> t(R.string.unmark_next_one_q)
                else -> t(R.string.unmark_next_n_q, n)
            },
            t(R.string.yes_all), t(R.string.only_this),
            onYes = { more = null; scope.launch { Player.markMany(list, to) } },
            onNo = { more = null },
        )
    }
    if (fix) EpisodeFix(e, e.versions.map { it.fingerprint }) {
        fix = false
        // Cambió de número: el capítulo ya no está acá; se vuelve a la serie.
        Nav.back()
    }
}

/**
 * Quitar o borrar la versión elegida (beta 23, docs/REQUISITOS.md §13). [notVideo]: "No es peli ni serie"
 * (no aparece en Otros videos). [last]: era la única versión, así que al quitarla o borrarla se vuelve atrás.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun RemoveBox(v: Version, last: Boolean, notVideo: (suspend () -> Unit)?) {
    val scope = rememberCoroutineScope()
    var quit by remember { mutableStateOf(false) }
    var copies by remember { mutableStateOf<List<app.flarebelt.scan.Remover.Copy>?>(null) }
    var sure by remember { mutableStateOf<app.flarebelt.scan.Remover.Copy?>(null) }
    var result by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    InfoBox(t(R.string.remove_or_delete)) {
        Text(t(R.string.for_version, versionChip(v, listOf(v)), v.fileName), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        // Beta 114: en el teléfono no entran los tres en un renglón; bajan al siguiente (antes «Eliminar archivo» quedaba de a una letra).
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp),
        ) {
            if (notVideo != null) Pill(t(R.string.not_movie_show)) { scope.launch { notVideo(); Nav.back() } }
            Pill(t(R.string.remove_from_library)) { quit = true }
            Pill(if (checking) t(R.string.checking) else t(R.string.delete_file)) {
                if (!checking) scope.launch { checking = true; copies = app.flarebelt.scan.Remover.copies(v.fingerprint); checking = false }
            }
        }
    }
    // Sí / No con el camino de vuelta a la vista, y aviso al terminar (beta 27).
    if (quit) Ask(
        t(R.string.remove_file_text, v.fileName),
        t(R.string.yes), t(R.string.no),
        title = t(R.string.remove_it_q),
        note = t(R.string.show_again_hint),
        onYes = {
            quit = false
            scope.launch {
                app.flarebelt.scan.Remover.exclude(listOf(v.fingerprint), v.fileName)
                Aviso.show(t(R.string.removed_hint))
                if (last) Nav.back()
            }
        },
        onNo = { quit = false },
    )
    copies?.let { list ->
        // Beta 72: el foco arranca en «Cancelar», no en «Borrar de…» (un OK de más no tiene que llevar a borrar).
        val cancel = remember { FocusRequester() }
        LaunchedEffect(list) { kotlinx.coroutines.delay(150); runCatching { cancel.requestFocus() } }
        AlertDialog(
            onDismissRequest = { copies = null }, containerColor = Fb.Superficie, tonalElevation = 0.dp,
            title = { Text(t(R.string.delete_file), color = Fb.Texto) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(t(R.string.two_dot, v.fileName, humanSize(v.size)), color = Fb.Texto)
                    if (list.isEmpty()) Text(t(R.string.not_in_connected), color = Fb.Empezada)
                    else if (list.size > 1) Text(t(R.string.in_n_places, list.size), color = Fb.Texto2)
                    list.forEach { c ->
                        // Beta 92: la fuente en letra normal y la ruta entera abajo, bien chica (antes no entraba).
                        if (c.canDelete) {
                            val source = c.where.substringBefore(": ")
                            val path = c.where.substringAfter(": ", "")
                            Column(
                                Modifier.fillMaxWidth().focusRing(RoundedCornerShape(12.dp)).clip(RoundedCornerShape(12.dp))
                                    .glass(RoundedCornerShape(12.dp)).clickable { copies = null; sure = c }
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                Text(t(R.string.delete_from, source), color = Fb.AcentoSuave, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                                if (path.isNotBlank()) Text(path, color = Fb.Texto2, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                        else Text(t(R.string.cant_delete, c.where, c.why), color = Fb.Empezada, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { copies = null }, modifier = Modifier.focusRequester(cancel).focusRing()) { Text(t(R.string.cancel)) } },
        )
    }
    // Sí / No con el foco en "No": un OK de más con el control no borra nada (beta 27).
    sure?.let { c ->
        Ask(
            t(R.string.delete_disk_text, c.where),
            t(R.string.yes), t(R.string.no),
            title = t(R.string.delete_file_q),
            note = t(R.string.cant_undo),
            danger = true,
            onYes = {
                sure = null
                scope.launch {
                    val err = app.flarebelt.scan.Remover.delete(c)
                    result = err ?: t(R.string.deleted_done)
                }
            },
            onNo = { sure = null },
        )
    }
    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null }, containerColor = Fb.Superficie,
            text = { Text(r, color = Fb.Texto) },
            confirmButton = {
                TextButton(onClick = {
                    result = null
                    if (r == t(R.string.deleted_done) && last) Nav.back()
                }, modifier = Modifier.focusRing()) { Text(t(R.string.got_it)) }
            },
        )
    }
}

/** "Ver en Simkl": la página de Simkl de esa peli o serie (lo piden las reglas de Simkl). */
@Composable
private fun SimklLink(tmdbId: Long, show: Boolean) {
    if (!app.flarebelt.simkl.Simkl.hasId || tmdbId <= 0) return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Pill(t(R.string.see_simkl)) {
        val url = app.flarebelt.simkl.Simkl.pageUrl(tmdbId, show)
        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
            .onFailure { Player.notice = t(R.string.no_browser_simkl) }
    }
}

/** "2025-03-12" → "12/03/2025". */
internal fun dayLabel(iso: String): String {
    val p = iso.split('-')
    return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso
}

/** La versión que usa "Reproducir": la mejor disponible (docs/REQUISITOS.md §13). */
private fun bestOf(vs: List<Version>) = vs.firstOrNull { it.available } ?: vs.first()

/** Calidad para mostrar en el botón y mandar al reproductor ("4K DV", "1080p HDR10"). */
private fun qualityLabel(v: Version) = (v.tech?.badges()?.take(2)?.joinToString(" ")?.ifEmpty { null }) ?: v.quality.ifEmpty { null }

/**
 * Reproducir / Retomar desde… con la versión que usa. Es UN solo botón que cambia el texto: si se reemplazara por otro,
 * el foco se escaparía al menú al volver del reproductor.
 */
@Composable
private fun PlayButtons(best: Version, w: WatchRow?, key: String, title: String, first: FocusRequester, scope: kotlinx.coroutines.CoroutineScope) {
    val q = qualityLabel(best)
    // Beta 126: se retoma si hay posición guardada, aunque esté vista (un recap a medias).
    val started = w?.resumable == true
    val playTitle = listOfNotNull(title, q).joinToString(" · ")
    // Beta 127 (Ber): sin el formato; las versiones ya se ven abajo.
    Pill(
        (if (started) t(R.string.resume) else t(R.string.play)) + if (started) t(R.string.from_time, clock(w!!.position)) else "",
        Modifier.focusRequester(first), strong = true,
    ) { scope.launch { Player.play(best, key, playTitle) } }
    if (started) Pill(t(R.string.from_start)) { scope.launch { Player.play(best, key, playTitle, fromStart = true) } }
}

/** Corregir temporada y capítulo de un archivo. */
@Composable
private fun EpisodeFix(e: Episode, fps: List<String>, close: () -> Unit) {
    val scope = rememberCoroutineScope()
    var season by remember { mutableStateOf(e.season.toString()) }
    var number by remember { mutableStateOf(e.number.toString()) }
    var edit by remember { mutableStateOf<Input?>(null) }
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { f.requestFocus() } }
    AlertDialog(
        onDismissRequest = close, containerColor = Fb.Superficie,
        title = { Text(t(R.string.fix_episode)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (fps.size > 1) t(R.string.fix_versions, fps.size) else "", color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
                ValueRow(t(R.string.season), season, f) { edit = Input(t(R.string.season), season, KeyboardType.Number, false) { season = it } }
                ValueRow(t(R.string.episode), number) { edit = Input(t(R.string.episode), number, KeyboardType.Number, false) { number = it } }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val sn = season.toIntOrNull(); val ep = number.toIntOrNull()
                if (sn != null && ep != null) scope.launch { fps.forEach { Library.setEpisode(it, sn, ep) }; close() }
            }, modifier = Modifier.focusRing()) { Text(t(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = close, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) } },
    )
    edit?.let { InputDialog(it) { edit = null } }
}

@Composable
private fun OtherScreen(o: OtherVideo, first: FocusRequester) {
    val scope = rememberCoroutineScope()
    val v = o.version
    Screen {
        Text(cleanTitle(v.fileName), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
        Text(t(R.string.folder_colon) + o.folder.ifEmpty { t(R.string.source_root) }, color = Fb.Texto2)
        val sug = suggestionOf(o)
        Text(
            when {
                o.pending -> t(R.string.not_searched_tmdb)
                o.manual -> t(R.string.marked_not_movie)
                sug != null -> t(R.string.tmdb_similar)
                else -> t(R.string.tmdb_unmatched)
            },
            color = Fb.Texto2,
        )
        // Beta 53: por qué no se reconoció (cómo se buscó y qué contestó TMDb).
        if (!o.manual && !o.pending) app.flarebelt.scan.WhyRepo.items[v.fingerprint]?.let {
            Text(it, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        }
        if (sug != null) SuggestBox(v, sug, first, inFicha = true)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PlayButtons(v, o.watch, otherKey(v.fingerprint), cleanTitle(v.fileName), first, scope)
            Pill(t(R.string.search_tmdb)) { openSearch(v) }
            if (o.manual) Pill(t(R.string.back_to_auto)) { scope.launch { Library.automatic(listOf(v.fingerprint)) } }
            val k = otherKey(v.fingerprint)
            Pill(if (o.watch?.watched == true) t(R.string.mark_unwatched_m) else t(R.string.mark_watched_m)) { scope.launch { Player.mark(k, o.watch?.watched != true) } }
        }
        watchLine(o.watch)?.let { Text(it, color = Fb.AcentoSuave) }
        TechPanel(v)
        RemoveBox(v, last = true, notVideo = null)
    }
}

internal fun openSearch(v: Version) {
    Nav.open(
        when (val g = guessOf(v.path)) {
            is Guess.Episode -> Level.SearchL(listOf(v.fingerprint), false, g.show, g.year, v.fingerprint)
            is Guess.Movie -> Level.SearchL(listOf(v.fingerprint), true, g.title, g.year, v.fingerprint)
            Guess.Personal -> Level.SearchL(listOf(v.fingerprint), true, cleanTitle(v.fileName), null, v.fingerprint)
        },
    )
}

/** La sugerencia de TMDb para un Otro video, si hay y no se respondió (beta 37). */
fun suggestionOf(o: OtherVideo): Suggestion? = if (o.manual || o.pending) null else SuggestRepo.items[o.version.fingerprint]

/** Los Otros videos con «¿Es esta?» sin responder. */
fun toConfirm(lib: Lib): List<Pair<OtherVideo, Suggestion>> = lib.others.mapNotNull { o -> suggestionOf(o)?.let { o to it } }

/**
 * «¿Es **X** (Original, año)?» con su carátula y Sí / No / Buscar otra (beta 37).
 * Sí → pasa a Pelis o Series. No → no se pregunta más por este archivo. En la ficha ([inFicha]), Sí abre la ficha nueva.
 */
@Composable
private fun SuggestBox(
    v: Version, s: Suggestion, first: FocusRequester?, inFicha: Boolean, me: Modifier = Modifier,
    onAnswer: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val fp = v.fingerprint
    Row(
        Modifier.clip(RoundedCornerShape(14.dp)).background(Fb.Superficie).padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(70.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(Fb.Linea)) {
            if (s.poster.isNotBlank()) AsyncImage(Tmdb.poster(s.poster, 185), s.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Beta 109: el nombre completo del archivo, con el formato, para saber cuál es.
            if (!inFicha) Text(v.fileName, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val extra = listOfNotNull(s.original.takeIf { it.isNotBlank() && it != s.title }, s.date.take(4).ifBlank { null }).joinToString(", ")
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    append(t(R.string.is_it_prefix))
                    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)); append(s.title); pop()
                    if (extra.isNotEmpty()) append(" ($extra)")
                    append(if (s.movie) "?" else t(R.string.show_q_suffix))
                },
                color = Fb.Texto, style = MaterialTheme.typography.titleMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pill(if (busy) t(R.string.saving) else t(R.string.yes), me, strong = true) {
                    if (busy) return@Pill
                    onAnswer?.invoke()
                    busy = true; error = null
                    scope.launch {
                        runCatching { Library.correct(listOf(fp), s.movie, s.id) }
                            .onSuccess { key ->
                                if (inFicha && Nav.stack.isNotEmpty()) Nav.stack[Nav.stack.lastIndex] = if (s.movie) Level.MovieL(key) else Level.ShowL(key)
                                Aviso.show(t(R.string.moved_to_section, s.title, t(if (s.movie) R.string.movies else R.string.shows)) + Library.followed.let { if (it > 0) t(R.string.with_more_eps, it) else "" })
                            }
                            .onFailure { error = Library.friendly(it) }
                        busy = false
                    }
                }
                Pill(t(R.string.no)) {
                    onAnswer?.invoke()
                    SuggestRepo.refuse(fp)
                    if (first != null) scope.launch { kotlinx.coroutines.delay(80); runCatching { first.requestFocus() } }
                }
                Pill(if (inFicha) t(R.string.search_another) else t(R.string.see_details)) { if (inFicha) openSearch(v) else Nav.open(Level.OtherL(fp), "c$fp") }
            }
            error?.let { Text(it, color = Fb.Empezada, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** Index → Por confirmar (beta 37): todos los «¿Es esta?» juntos. */
@Composable
private fun ConfirmScreen(lib: Lib, first: FocusRequester) {
    val list = toConfirm(lib)
    // Beta 47: al responder Sí o No la fila se va con el foco adentro y caía al menú. Ahora, antes de que se vaya,
    // el foco pasa al Sí de la de abajo (o la de arriba); si era la última, a "Volver".
    val yes = remember { HashMap<String, FocusRequester>() }
    var emptied by remember { mutableStateOf(false) }
    var want by remember { mutableStateOf<String?>(null) }
    val state = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(list.isEmpty()) {
        if (list.isEmpty() && emptied) { withFrameNanos { }; withFrameNanos { }; runCatching { first.requestFocus() } }
    }
    // Segundo intento, ya con la lista nueva: si la vecina no estaba en pantalla, se la trae y se le da el foco.
    LaunchedEffect(list.size, want) {
        val w = want ?: return@LaunchedEffect
        val idx = list.indexOfFirst { it.first.version.fingerprint == w }
        if (idx < 0) return@LaunchedEffect
        withFrameNanos { }; withFrameNanos { }
        if (state.layoutInfo.visibleItemsInfo.none { it.key == "c$w" }) { runCatching { state.scrollToItem(idx + 2) }; withFrameNanos { } }
        runCatching { yes[w]?.requestFocus() }
        want = null
    }
    if (list.isEmpty()) {
        Column(Modifier.padding(36.dp)) {
            Text(t(R.string.to_confirm), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
            Text(t(R.string.confirm_empty),
                color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp))
            OutlinedButton(onClick = { Nav.back() }, modifier = Modifier.padding(top = 16.dp).focusRequester(first).focusRing(RoundedCornerShape(50))) { Text(t(R.string.back)) }
        }
        return
    }
    val firstFp = list.first().first.version.fingerprint
    androidx.compose.foundation.lazy.LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item { Text(t(R.string.to_confirm), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto) }
        item { Text(tp(R.plurals.confirm_count, list.size, list.size), color = Fb.Texto2) }
        items(list.size, key = { "c" + list[it].first.version.fingerprint }) { i ->
            val (o, s) = list[i]
            val fp = o.version.fingerprint
            // Al responder, la fila se va y el foco pasa a la de al lado.
            Box(Modifier.then(Nav.mark("c$fp")).keep("c$fp", list.getOrNull(i + 1)?.let { "c" + it.first.version.fingerprint }, list.getOrNull(i - 1)?.let { "c" + it.first.version.fingerprint })) {
                val mine = yes.getOrPut(fp) { FocusRequester() }
                SuggestBox(
                    o.version, s, null, inFicha = false,
                    me = Modifier.focusRequester(mine).then(if (fp == firstFp) Modifier.focusRequester(first) else Modifier),
                    onAnswer = {
                        val next = (list.getOrNull(i + 1) ?: list.getOrNull(i - 1))?.first?.version?.fingerprint
                        if (next == null) emptied = true
                        else { runCatching { yes[next]?.requestFocus() }; want = next }
                    },
                )
            }
        }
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
        // Asignar carpeta: la búsqueda se cambia por la vista previa (Volver desde ahí vuelve a Explorar).
        l.folder?.let { r ->
            val name = h.title + if (h.date.length >= 4) " (${h.date.take(4)})" else ""
            Nav.stack[Nav.stack.lastIndex] = Level.FolderL(r.copy(tmdbId = h.id, title = name))
            return
        }
        if (applying) return
        applying = true
        scope.launch {
            runCatching { Library.correct(fps, movie, h.id) }
                .onSuccess { key ->
                    Nav.back() // sale de la búsqueda
                    // Beta 110: los demás capítulos con el mismo nombre de serie pasaron solos.
                    Library.followed.let { if (it > 0) Aviso.show(t(R.string.also_moved_eps, it)) }
                    // La ficha que estaba abierta pasa a ser la correcta.
                    if (Nav.stack.isNotEmpty()) Nav.stack[Nav.stack.lastIndex] = if (movie) Level.MovieL(key) else Level.ShowL(key)
                }
                .onFailure { error = Library.friendly(it) }
            applying = false
        }
    }

    Screen {
        Text(t(R.string.search_tmdb), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
        val f = l.folder
        Text(
            when {
                f != null -> t(R.string.which_show_folder, f.dir.substringAfterLast('/').ifEmpty { f.sourceName })
                l.fps.size == 1 -> t(R.string.for_one_file)
                else -> t(R.string.for_n_files, l.fps.size)
            },
            color = Fb.Texto2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                ValueRow(t(R.string.title), query, first) { edit = Input(t(R.string.title), query, KeyboardType.Text, false) { query = it; run() } }
            }
            Box(Modifier.width(140.dp)) {
                ValueRow(t(R.string.year_optional), year) { edit = Input(t(R.string.year), year, KeyboardType.Number, false) { year = it; run() } }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (f == null) listOf(true to t(R.string.movie), false to t(R.string.show)).forEach { (v, label) ->
                Pill(if (movie == v) t(R.string.check_label, label) else label, strong = movie == v) { if (movie != v) { movie = v; hits = null; run() } }
            }
            Pill(if (busy) t(R.string.searching) else t(R.string.search)) { run() }
            if (f == null) Pill(t(R.string.not_movie_show)) { scope.launch { Library.markOther(l.fps); Nav.back(); Nav.back() } }
        }
        if (!Tmdb.hasKey) Text(t(R.string.no_tmdb_key), color = Fb.Empezada)
        error?.let { Text(it, color = Fb.Empezada) }
        if (applying) Text(t(R.string.saving), color = Fb.AcentoSuave)
        hits?.let { list ->
            if (list.isEmpty()) Text(t(R.string.nothing_found), color = Fb.Texto2)
            list.take(20).forEach { h -> HitCard(h) { if (l.fps.size > 1 && movie) scopeAsk = h else choose(h, l.fps) } }
        }
    }
    edit?.let { InputDialog(it) { edit = null } }
    scopeAsk?.let { h ->
        AlertDialog(
            onDismissRequest = { scopeAsk = null }, containerColor = Fb.Superficie,
            title = { Text(t(R.string.for_which_q)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(t(R.string.versions_move_q, l.fps.size, h.title), color = Fb.Texto2)
                    l.fps.forEachIndexed { i, fp ->
                        TextButton(onClick = { scopeAsk = null; choose(h, listOf(fp)) }, modifier = Modifier.fillMaxWidth().focusRing()) {
                            Text(t(R.string.only_colon) + (l.labels.getOrNull(i) ?: t(R.string.version_n, i + 1)), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { scopeAsk = null; choose(h, l.fps) }, modifier = Modifier.focusRing()) { Text(t(R.string.all_f)) } },
            dismissButton = { TextButton(onClick = { scopeAsk = null }, modifier = Modifier.focusRing()) { Text(t(R.string.cancel)) } },
        )
    }
}

/**
 * Carpeta → serie (beta 48): qué temporada y capítulo sale de cada archivo, antes de cambiar nada.
 * Las subcarpetas sin número se resuelven acá (una temporada o Ignorar). Aplicar guarda la regla para siempre.
 */
@Composable
private fun FolderScreen(l: Level.FolderL, first: FocusRequester) {
    val scope = rememberCoroutineScope()
    var rule by remember(l) { mutableStateOf(l.rule) }
    var plan by remember(l) { mutableStateOf<List<Library.Planned>?>(null) }
    var applying by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Input?>(null) }
    LaunchedEffect(rule) { plan = Library.folderPlan(rule) }
    // Al resolver una subcarpeta su fila se va: el foco vuelve a Aplicar (nunca al menú).
    fun refocus() = scope.launch { withFrameNanos { }; withFrameNanos { }; withFrameNanos { }; runCatching { first.requestFocus() } }
    val p = plan
    val ok = p.orEmpty().filter { it.item.season != null && it.item.episode != null }
    val pending = p?.let { app.flarebelt.scan.unresolvedSubs(rule, it.map { x -> x.item }) }.orEmpty()
    val noNumber = p.orEmpty().filter { it.item.season != null && it.item.episode == null || (it.item.season == null && it.item.sub.isEmpty()) }
    val ignored = p.orEmpty().filter { rule.seasons[it.item.sub] == -1 }

    Screen {
        Text(t(R.string.assign_folder), style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
        Text("📁 ${rule.sourceName}" + (if (rule.dir.isEmpty()) "" else " / " + rule.dir.replace("/", " / ")) + "  →  " + rule.title, color = Fb.Texto2)
        when {
            p == null -> Text(t(R.string.reading_folder), color = Fb.Texto2)
            p.isEmpty() -> Text(t(R.string.no_indexed_folder), color = Fb.Empezada)
            else -> Text(t(R.string.eps_in_seasons_plain, ok.size, ok.map { it.item.season }.distinct().size) +
                (if (pending.isNotEmpty()) t(R.string.folders_no_season, pending.size) else "") +
                (if (noNumber.isNotEmpty()) t(R.string.without_number, noNumber.size) else ""), color = Fb.Texto)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (ok.isNotEmpty()) Pill(if (applying) t(R.string.applying) else t(R.string.apply_eps, ok.size), Modifier.focusRequester(first), strong = true) {
                if (applying) return@Pill
                applying = true
                scope.launch {
                    runCatching { Library.assignFolder(rule) }
                        .onSuccess { n -> Aviso.show(t(R.string.eps_moved_to, n, rule.title)); Nav.back() }
                        .onFailure { Aviso.show(t(R.string.couldnt, Library.friendly(it))) }
                    applying = false
                }
            }
            Pill(t(R.string.cancel), if (ok.isEmpty()) Modifier.focusRequester(first) else Modifier) { Nav.back() }
        }
        if (pending.isNotEmpty()) InfoBox(t(R.string.folders_no_season_title)) {
            pending.forEach { sub ->
                key(sub) {
                    val n = p.orEmpty().count { it.item.sub == sub }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        Text(t(R.string.folder_files, sub, n), color = Fb.Texto, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Pill(t(R.string.is_season)) {
                            edit = Input(t(R.string.season_of, sub), "", KeyboardType.Number, false) { v ->
                                v.trim().toIntOrNull()?.takeIf { it in 0..99 }?.let { rule = rule.copy(seasons = rule.seasons + (sub to it)); refocus() }
                            }
                        }
                        Pill(t(R.string.ignore)) { rule = rule.copy(seasons = rule.seasons + (sub to -1)); refocus() }
                    }
                }
            }
        }
        if (ok.isNotEmpty()) InfoBox(t(R.string.result_preview)) {
            ok.groupBy { it.item.season!! }.toSortedMap().forEach { (season, l) ->
                val eps = l.map { it.item.episode!! }
                val dup = eps.size - eps.distinct().size
                Text(
                    (if (season == 0) t(R.string.specials) else t(R.string.season_n, season)) + t(R.string.eps_range, eps.distinct().size, eps.min(), eps.max()) +
                        (if (dup > 0) t(R.string.dups_versions, dup) else ""),
                    color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (noNumber.isNotEmpty()) InfoBox(t(R.string.no_ep_number)) {
            noNumber.take(12).forEach { Text(it.item.path.substringAfterLast('/'), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (noNumber.size > 12) Text(t(R.string.and_n_more, noNumber.size - 12), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        }
        if (ignored.isNotEmpty()) Text(t(R.string.ignored_files, ignored.size), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
    }
    edit?.let { InputDialog(it) { edit = null; refocus() } }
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
            if (h.date.isNotBlank()) Text(t(R.string.release_colon) + fecha(h.date), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        }
    }
}


// ---------------- Ficha completa (beta 61, docs/REQUISITOS.md §13) ----------------

/** Reparto e imágenes de TMDb, en memoria mientras la app está abierta (una consulta por título). */
private object Extras {
    val cast = androidx.compose.runtime.mutableStateMapOf<String, List<Tmdb.Person>>()
    val images = androidx.compose.runtime.mutableStateMapOf<String, Tmdb.Images>()
    val credits = androidx.compose.runtime.mutableStateMapOf<Long, Pair<Set<Long>, Set<Long>>>()
    private val asked = HashSet<String>()
    private var lang = ""
    private fun once(k: String): Boolean {
        if (!Tmdb.hasKey) return false
        // Si cambió el idioma (2026-12-10), el reparto guardado en memoria queda viejo.
        val l = Tmdb.lang()
        if (l != lang) { lang = l; synchronized(asked) { asked.clear() }; cast.clear(); images.clear() }
        return synchronized(asked) { asked.add(k) }
    }
    private suspend fun <T> io(f: () -> T): T? = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { f() } }
        .getOrNull()

    suspend fun loadCast(id: Long, movie: Boolean) {
        val k = (if (movie) "m" else "t") + id
        if (id <= 0 || !once("c$k")) return
        io { Tmdb.cast(id, movie) }?.let { cast[k] = it } ?: synchronized(asked) { asked.remove("c$k") }
    }
    suspend fun loadImages(id: Long, movie: Boolean) {
        val k = (if (movie) "m" else "t") + id
        if (id <= 0 || !once("i$k")) return
        io { Tmdb.images(id, movie) }?.let { images[k] = it } ?: synchronized(asked) { asked.remove("i$k") }
    }
    suspend fun loadCredits(person: Long) {
        if (!once("p$person")) return
        io { Tmdb.credits(person) }?.let { credits[person] = it } ?: synchronized(asked) { asked.remove("p$person") }
    }
}

/** Fila de fotos del reparto: nombre y personaje. OK sobre una persona: lo suyo que está en el disco. */
@Composable
private fun CastRow(tmdbId: Long, movie: Boolean) {
    val k = (if (movie) "m" else "t") + tmdbId
    LaunchedEffect(k) { Extras.loadCast(tmdbId, movie) }
    val list = Extras.cast[k].orEmpty()
    if (list.isEmpty()) return
    Text(t(R.string.cast), style = MaterialTheme.typography.titleMedium, color = Fb.Texto, fontWeight = FontWeight.SemiBold)
    androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(list.size, key = { list[it].id }) { i ->
            val p = list[i]
            Column(
                Modifier.width(112.dp).then(Nav.mark("cast/${p.id}")).focusRing(RoundedCornerShape(12.dp), grow = true)
                    .clickable { Nav.open(Level.PersonL(p.id, p.name, p.photo), "cast/${p.id}") }.padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(Fb.Superficie)) {
                    if (p.photo.isNotBlank()) AsyncImage(Tmdb.poster(p.photo, 185), p.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Text(p.name.split(' ').mapNotNull { it.firstOrNull()?.toString() }.take(2).joinToString(""),
                        color = Fb.Texto2, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.align(Alignment.Center))
                }
                Text(p.name, color = Fb.Texto, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (p.character.isNotBlank()) Text(p.character, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Elegir póster y fondo entre los de TMDb (quedan guardados por título: sobreviven a renombres y van en el backup). */
@Composable
private fun ImagesBox(key: String, tmdbId: Long, movie: Boolean, title: String) {
    if (tmdbId <= 0) return
    val art = app.flarebelt.scan.ArtRepo.flow.collectAsState().value[key]
    InfoBox(t(R.string.images)) {
        Text(
            if (art == null) t(R.string.images_text)
            else t(R.string.you_chose) + listOfNotNull(if (art.poster.isNotBlank()) t(R.string.the_poster) else null, if (art.backdrop.isNotBlank()) t(R.string.the_backdrop) else null).joinToString(t(R.string.and_join)) + t(R.string.by_hand),
            color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
            Pill(t(R.string.choose_poster), Nav.mark("img/p/$key")) { Nav.open(Level.ImagesL(key, tmdbId, movie, false, title), "img/p/$key") }
            Pill(t(R.string.choose_backdrop), Nav.mark("img/b/$key")) { Nav.open(Level.ImagesL(key, tmdbId, movie, true, title), "img/b/$key") }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ImagesScreen(l: Level.ImagesL, first: FocusRequester) {
    LaunchedEffect(l) { Extras.loadImages(l.tmdbId, l.movie) }
    val imgs = Extras.images[(if (l.movie) "m" else "t") + l.tmdbId]
    val list = if (l.backdrop) imgs?.backdrops.orEmpty() else imgs?.posters.orEmpty()
    val art = app.flarebelt.scan.ArtRepo.flow.collectAsState().value[l.key]
    val chosen = if (l.backdrop) art?.backdrop.orEmpty() else art?.poster.orEmpty()
    fun pick(path: String) {
        if (l.backdrop) app.flarebelt.scan.ArtRepo.set(l.key, backdrop = path) else app.flarebelt.scan.ArtRepo.set(l.key, poster = path)
        Aviso.show(if (path.isEmpty()) t(R.string.tmdb_back) else if (l.backdrop) t(R.string.backdrop_chosen) else t(R.string.poster_chosen))
        Nav.back()
    }
    Screen {
        Text((if (l.backdrop) t(R.string.choose_backdrop) else t(R.string.choose_poster)) + " · ${l.title}", style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
        Text(
            when {
                imgs == null -> t(R.string.searching_tmdb)
                list.isEmpty() -> t(R.string.no_other_images)
                else -> t(R.string.n_from_tmdb, list.size) + if (!l.backdrop) t(R.string.spanish_first) else t(R.string.textless_first)
            },
            color = Fb.Texto2,
        )
        // Siempre está (con la lista cargando o vacía): el foco arranca acá y nunca se queda sin dónde estar.
        Pill(if (chosen.isEmpty()) t(R.string.tmdb_check) else t(R.string.back_to_tmdb), Modifier.focusRequester(first)) { pick("") }
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            list.forEach { path ->
                val on = path == chosen
                Box(
                    Modifier.width(if (l.backdrop) 280.dp else 150.dp).aspectRatio(if (l.backdrop) 16f / 9f else 2f / 3f)
                        .focusRing(RoundedCornerShape(12.dp), grow = true).clip(RoundedCornerShape(10.dp)).background(Fb.Superficie)
                        .then(if (on) Modifier.border(3.dp, Fb.Acento, RoundedCornerShape(10.dp)) else Modifier)
                        .clickable { pick(path) },
                ) {
                    AsyncImage(if (l.backdrop) Tmdb.poster(path, 500) else Tmdb.poster(path, 342), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    if (on) Text("✓", color = Color.White, style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).background(Fb.Acento, RoundedCornerShape(50)).padding(horizontal = 8.dp))
                }
            }
        }
    }
}

/** Una persona del reparto: sus pelis y series que están en el disco. */
@Composable
private fun PersonScreen(l: Level.PersonL, lib: Lib, first: FocusRequester, compact: Boolean) {
    LaunchedEffect(l.id) { Extras.loadCredits(l.id) }
    val c = Extras.credits[l.id]
    val movies = if (c == null) emptyList() else lib.movies.filter { it.tmdbId in c.first }.sortedByDescending { it.releaseDate }
    val shows = if (c == null) emptyList() else lib.shows.filter { it.tmdbId in c.second }.sortedByDescending { it.firstAired }
    val cols = if (compact) 3 else 6
    androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 36.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "cabeza") {
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(110.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(12.dp)).background(Fb.Superficie)) {
                    if (l.photo.isNotBlank()) AsyncImage(Tmdb.poster(l.photo, 185), l.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(l.name, style = MaterialTheme.typography.headlineLarge, color = Fb.Texto)
                    Text(
                        if (c == null) t(R.string.searching_tmdb) else t(R.string.movies_shows_disk, movies.size, shows.size),
                        color = Fb.Texto2,
                    )
                    // Siempre está: el foco arranca acá (las carátulas llegan después).
                    Pill(t(R.string.back), Modifier.focusRequester(first)) { Nav.back() }
                }
            }
        }
        if (movies.isNotEmpty()) {
            item(key = "hp") { Text(t(R.string.movies), style = MaterialTheme.typography.titleLarge, color = Fb.Texto) }
            posterGrid(movies, cols, { "pp/" + it.key }, "gm") { m, mod -> MoviePoster(m, mod) }
        }
        if (shows.isNotEmpty()) {
            item(key = "hs") { Text(t(R.string.shows), style = MaterialTheme.typography.titleLarge, color = Fb.Texto) }
            posterGrid(shows, cols, { "ps/" + it.key }, "gs") { x, mod -> ShowPoster(x, mod) }
        }
    }
}


/** Las palabras de Simkl para cada puntaje. */
private fun starWord(n: Int) = when (n) {
    10 -> t(R.string.r10); 9 -> t(R.string.r9); 8 -> t(R.string.r8); 7 -> t(R.string.r7); 6 -> t(R.string.r6)
    5 -> t(R.string.r5); 4 -> t(R.string.r4); 3 -> t(R.string.r3); 2 -> t(R.string.r2); else -> t(R.string.r1)
}

/**
 * Beta 115 (Ber): «Tu puntaje», 10 estrellas en la ficha de la peli o la serie. Al enfocar una se iluminan hasta ahí
 * (así se ve qué se va a poner) y con OK queda: primero en el aparato, después en Simkl. Tocar la que ya estaba lo saca.
 * Las estrellas son siempre las mismas: el foco no se va al menú.
 */
@Composable
private fun StarRow(key: String, title: String, compact: Boolean) {
    val cur = app.flarebelt.simkl.Ratings.items[key] ?: 0
    var preview by remember { mutableStateOf(0) }
    var ask by remember { mutableStateOf(false) }
    val shown = if (preview > 0) preview else cur
    val gold = Color(0xFFFFC94D)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            t(R.string.your_rating) + if (shown > 0) ":  $shown · ${starWord(shown)}" else t(R.string.not_rated),
            color = if (preview > 0) Fb.AcentoSuave else Fb.Texto2,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 4.dp)) {
            (1..10).forEach { n ->
                val on = n <= shown
                Box(
                    Modifier.size(if (compact) 32.dp else 46.dp)
                        .onFocusChanged { if (it.isFocused) preview = n else if (preview == n) preview = 0 }
                        .focusRing(androidx.compose.foundation.shape.CircleShape)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .clickable {
                            if (n == cur) ask = true
                            else {
                                app.flarebelt.simkl.Ratings.rate(key, n)
                                app.flarebelt.simkl.Simkl.rated()
                                Aviso.show(t(R.string.your_rating_n, n, starWord(n)))
                            }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Icon(
                        if (on) androidx.compose.material.icons.Icons.Filled.Star else androidx.compose.material.icons.Icons.Outlined.StarOutline,
                        contentDescription = "$n",
                        tint = if (on) gold else Fb.Texto2,
                        modifier = Modifier.size(if (compact) 26.dp else 36.dp),
                    )
                }
            }
        }
    }
    if (ask) Ask(
        title, t(R.string.remove_it), t(R.string.keep_it),
        title = t(R.string.remove_rating_q),
        onYes = { ask = false; app.flarebelt.simkl.Ratings.rate(key, 0); app.flarebelt.simkl.Simkl.rated(); Aviso.show(t(R.string.rating_removed)) },
        onNo = { ask = false },
    )
}
