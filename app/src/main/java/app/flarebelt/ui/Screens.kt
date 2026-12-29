package app.flarebelt.ui

import app.flarebelt.t
import app.flarebelt.tp

import app.flarebelt.scan.Saga
import app.flarebelt.scan.sagas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SortByAlpha
import androidx.compose.material.icons.outlined.CreateNewFolder
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Leaderboard
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import app.flarebelt.R
import app.flarebelt.data.PcRow
import app.flarebelt.data.SourceRow
import app.flarebelt.scan.Lib
import app.flarebelt.scan.Library
import app.flarebelt.scan.Movie
import app.flarebelt.scan.Show
import app.flarebelt.scan.MovieSort
import app.flarebelt.scan.ShowSort
import app.flarebelt.scan.WatchFilter
import app.flarebelt.scan.is4K
import app.flarebelt.scan.FormatFilter
import app.flarebelt.scan.HdrFilter
import app.flarebelt.scan.QualityFilter
import app.flarebelt.scan.keeps
import app.flarebelt.scan.spanishAudio
import app.flarebelt.scan.sortMovies
import app.flarebelt.scan.sortShows
import app.flarebelt.scan.SubFilter
import app.flarebelt.scan.keeps
import app.flarebelt.scan.subsIn
import app.flarebelt.scan.langBase
import androidx.compose.material3.OutlinedButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import app.flarebelt.update.UpdateState
import app.flarebelt.update.Updater
import kotlinx.coroutines.launch

/** Secciones del menú (docs/UI.md). */
enum class Section(@androidx.annotation.StringRes private val labelId: Int, val icon: ImageVector, @androidx.annotation.StringRes private val soonId: Int, @androidx.annotation.StringRes private val titleId: Int = labelId) {
    INICIO(R.string.home, Icons.Outlined.Home, R.string.home_desc),
    PELIS(R.string.movies, Icons.Outlined.Movie, R.string.movies_desc),
    SERIES(R.string.shows, Icons.Outlined.Tv, R.string.shows_desc),
    SAGAS(R.string.sagas, Icons.Outlined.CollectionsBookmark, 0),
    EMPEZADAS(R.string.started, Icons.Outlined.History, R.string.started_desc),
    PROXIMAMENTE(R.string.upcoming, Icons.Outlined.CalendarMonth, 0),
    // Beta 108 (Ber): tus puntajes de Simkl, solo de lo que está en el disco.
    RANKINGS(R.string.rankings, Icons.Outlined.Leaderboard, 0, titleId = R.string.rankings_desc),
    BUSCAR(R.string.search, Icons.Outlined.Search, R.string.search_desc),
    INDEX(R.string.index, Icons.Outlined.Storage, 0),
    AJUSTES(R.string.settings, Icons.Outlined.Settings, 0);

    // Beta 124: en el idioma de la app, cada vez que se muestran.
    val label get() = t(labelId)
    val soon get() = if (soonId == 0) "" else t(soonId)
    val title get() = t(titleId)
}

@Composable
fun Logo(size: Int = 34) {
    Text(
        buildAnnotatedString {
            // Beta 96: como el logo de Ber, FLARE plateado y BELT azul, los dos con degradé.
            withStyle(SpanStyle(brush = Brush.verticalGradient(listOf(Color.White, Color(0xFFC9D1DC))))) { append("FLARE") }
            withStyle(SpanStyle(brush = Brush.verticalGradient(listOf(Color(0xFF5FD3FF), Fb.Acento, Color(0xFF0A6FE0))))) { append("BELT") }
        },
        fontFamily = Montserrat, fontWeight = FontWeight.Bold, fontSize = size.sp, letterSpacing = 0.5.sp,
    )
}

/** Tarjeta. Con [focusable] la toma el control remoto (borde azul y leve agrandado, docs/UI.md). */
@Composable
fun Card(modifier: Modifier = Modifier, focusable: Boolean = true, content: @Composable () -> Unit) {
    Box(
        modifier
            .then(if (focusable) Modifier.focusRing(RoundedCornerShape(21.dp), grow = true).focusable() else Modifier)
            .background(Fb.Superficie.copy(alpha = 0.86f), RoundedCornerShape(18.dp))
            .border(1.dp, glassEdge, RoundedCornerShape(18.dp))
            .padding(24.dp),
    ) { content() }
}

@Composable
fun StatusChip(text: String, on: Boolean) {
    Row(
        Modifier.background(Fb.Superficie, RoundedCornerShape(50)).border(1.dp, Fb.Linea2, RoundedCornerShape(50))
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).background(if (on) Color(0xFF3DDC84) else Fb.Texto2, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(text, color = Fb.Texto, style = MaterialTheme.typography.labelLarge)
    }
}

/** Beta 111: los diálogos de fuentes que se abren desde Inicio. */
object HomeFlow { val flow = SourceFlow() }

/** Lo que la pantalla necesita de la biblioteca. */
data class LibView(
    val sources: List<SourceRow>, val lib: Lib, val counts: Map<Long, Int>, val pcs: List<PcRow> = emptyList(),
    val excluded: List<app.flarebelt.data.ExcludedRow> = emptyList(),
)

/** Contenido de cada sección, como ítems de una lista (así aguanta bibliotecas grandes). */
fun LazyListScope.sectionItems(section: Section, update: UpdateState, lib: LibView, compact: Boolean, first: Modifier) {
    when (section) {
        // Sagas (beta 36): limpia, sin filtros ni orden; todas las sagas con 2 pelis o más en el disco, por nombre.
        Section.SAGAS -> {
            val list = sagas(lib.lib.movies, app.flarebelt.scan.SagaRepo.universes)
            if (list.isEmpty()) item {
                Card(first.fillMaxWidth()) {
                    Column {
                        Text(t(R.string.no_sagas), style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
                        Text(t(R.string.sagas_empty),
                            color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            } else {
                if (compact) heroItem(Section.SAGAS, lib.lib, compact)
                item(key = "cuenta") { Text(t(R.string.sagas_count, list.size, list.sumOf { it.movies.size }), color = Fb.Texto2) }
                posterGrid(list, if (compact) 3 else 6, { it.key }) { s, m -> SagaPoster(s, m) }
            }
        }
        // Como el "Next" de Simkl (beta 32).
        Section.PROXIMAMENTE -> soonItems(lib.lib, first)
        Section.RANKINGS -> rankingItems(lib.lib, compact, first)
        // Beta 61: buscar en lo que hay en el disco.
        Section.BUSCAR -> searchItems(lib.lib, compact, first)
        // Todo lo del índice, aparte de Ajustes (beta 28).
        Section.INDEX -> {
            item { SimklCard(tv = !compact) }
            item { SourcesCard(lib.sources, lib.pcs, lib.counts) }
            item { IndexCard(lib.sources) }
            item { TmdbCard(lib.lib) }
            item { TechCard() }
            item { ExcludedCard(lib.excluded) }
            item { ConfirmCard(lib.lib) }
            item { OthersCard(lib.lib) }
        }
        Section.AJUSTES -> {
            item { UpdateCard(update, first) }
            item { LangCard() }
            item { SizeCard() }
            item { UiModeCard() }
            item { IntroCard() }
            item { PlayerCard() }
            item { BackupCard(lib.sources) }
            item { SubsPrefCard() }
            item { HeroPrefCard() }
            item { FavPrefCard() }
            item { OpenSubsCard() }
            item { AboutCard(if (compact) 96.dp else 150.dp) }
            item { CafecitoCard(tv = !compact) }
        }
        Section.INICIO -> {
            val l = lib.lib
            // Beta 82: con biblioteca, Inicio arranca con el destacado (lo último que entró); la bienvenida, si no hay nada.
            val hero = heroFor(Section.INICIO, l)
            // Beta 111: diálogos de las fuentes (sin la tarjeta) para los botones de la bienvenida y del USB nuevo.
            item(key = "fuentes") { SourcesCard(lib.sources, lib.pcs, lib.counts, HomeFlow.flow, showCard = false) }
            val usb = NewVolumes.pending(lib.sources)
            if (usb != null) item(key = "usb/${usb.id}") { NewVolumeCard(usb, HomeFlow.flow, compact, first) }
            if (hero.isNotEmpty()) {
                heroItem(Section.INICIO, l, compact)
                val st = listOfNotNull(Library.status, Library.tmdb, Library.analyzing)
                if (st.isNotEmpty()) item(key = "estado") { Text(st.joinToString(" · "), color = Fb.AcentoSuave) }
            } else item(key = "bienvenida") {
                // Beta 111: bienvenida con 3 pasos (maqueta design/mockups/inicio-vacio).
                WelcomeSteps(lib.sources, lib.counts, HomeFlow.flow, compact, if (usb == null) first else Modifier)
            }
            if (lib.sources.isNotEmpty()) item { SourceChips(lib.sources) }
            val cols = if (compact) 3 else 6
            // Seguir viendo: pelis y series empezadas, la última que se vio primero.
            posterRow("seguir", t(R.string.continue_watching), continueList(l).take(cols), cols)
            // Recién agregadas: una peli con versión nueva no vuelve a aparecer (usa la fecha de la peli).
            val recent = (l.movies.map { it.addedAt to it as Any } + l.shows.map { it.addedAt to it as Any })
                .sortedByDescending { it.first }.take(cols).map { it.second }
            posterRow("recientes", t(R.string.recently_added), recent, cols)
            // Más filas (las de "Seguir viendo" llegan con la reproducción).
            posterRow("estrenos", t(R.string.newest_releases), l.movies.filter { it.releaseDate.isNotBlank() }.take(cols), cols)
            posterRow("capitulos", t(R.string.shows_new_eps), l.shows.sortedByDescending { it.addedAt }.take(cols), cols)
            posterRow("puntaje", t(R.string.top_rated), l.movies.filter { it.rating > 0 }.sortedByDescending { it.rating }.take(cols), cols)
            posterRow("4k", t(R.string.in_4k), l.movies.filter { it.is4K }.sortedByDescending { it.addedAt }.take(cols), cols)
            posterRow("sagas", t(R.string.sagas), sagas(l.movies, app.flarebelt.scan.SagaRepo.universes).sortedByDescending { it.addedAt }.take(cols), cols)
        }
        Section.PELIS, Section.SERIES -> {
            val series = section == Section.SERIES
            val l = lib.lib
            val count = if (series) l.shows.size else l.movies.size
            if (count == 0) item {
                Card(first.fillMaxWidth()) {
                    Column {
                        Text(if (lib.sources.isEmpty()) t(R.string.no_sources_yet) else t(R.string.nothing_here_yet), style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
                        Text(
                            when {
                                lib.sources.isEmpty() -> t(R.string.add_folders_hint)
                                l.pending > 0 -> tp(R.plurals.pending_tmdb, l.pending, l.pending)
                                else -> t(R.string.unmatched_where)
                            },
                            color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            } else {
                val cols = if (compact) 3 else 6
                val shown = shownWithFilters(series, l.movies, l.shows)
                // Beta 75: destacado rotativo y Recientes arriba (mockup aprobado).
                // Beta 82: también Series tiene destacado y Géneros.
                if (!series) pelisTop(l, compact, shown.filterIsInstance<Movie>()) else seriesTop(l, compact, shown.filterIsInstance<Show>())
                item(key = "orden") { SortBar(series, first) }

                item(key = "cuenta") {
                    FilterCount(series, if (series) t(R.string.shows_eps_count, shown.size, l.episodeCount) else tp(R.plurals.movies_n, shown.size, shown.size))
                }
                if (shown.isEmpty()) item { Text(t(R.string.none_with_filter), color = Fb.Texto2) }
                if (series) posterGrid(shown as List<Show>, cols, { it.key }) { s, m -> ShowPoster(s, m) }
                else posterGrid(shown as List<Movie>, cols, { it.key }) { mv, m -> MoviePoster(mv, m) }
            }
        }
        Section.EMPEZADAS -> {
            val list = continueList(lib.lib)
            if (list.isEmpty()) item {
                Card(first.fillMaxWidth()) {
                    Column {
                        Text(t(R.string.nothing_started), style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
                        Text(t(R.string.started_empty), color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            } else {
                if (compact) heroItem(Section.EMPEZADAS, lib.lib, compact)
                item { Text(tp(R.plurals.started_n, list.size, list.size), color = Fb.Texto2) }
                val cols = if (compact) 3 else 6
                posterGrid(list, cols, { if (it is Movie) it.key else (it as Show).key }) { x, m ->
                    when (x) { is Movie -> MoviePoster(x, m); is Show -> ShowPoster(x, m) }
                }
            }
        }
        else -> item {
            Card(first.fillMaxWidth()) {
                Column {
                    Text(t(R.string.upcoming), style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
                    Text(section.soon, color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

/** Pelis y series empezadas, la última que se vio primero. */
/** Beta 120: los fondos al azar de las pantallas sin destacado (en la tele). */
fun artFor(section: Section, l: Lib): List<String> = when (section) {
    Section.SAGAS -> heroFor(Section.SAGAS, l).map { it.backdrop }
    Section.EMPEZADAS -> continueList(l).map { if (it is Movie) it.backdrop else (it as Show).backdrop }
    Section.PROXIMAMENTE -> {
        val ids = app.flarebelt.scan.SoonRepo.items.map { it.tmdbId }.toSet()
        l.shows.filter { it.tmdbId in ids }.map { it.backdrop }
    }
    Section.RANKINGS -> {
        val r = app.flarebelt.simkl.Ratings.items
        l.movies.filter { it.key in r }.map { it.backdrop } + l.shows.filter { it.key in r }.map { it.backdrop }
    }
    // Beta 122 (Ber): Buscar también, con cualquier cosa de la biblioteca.
    Section.BUSCAR -> l.movies.map { it.backdrop } + l.shows.map { it.backdrop }
    else -> emptyList()
}.filter { it.isNotBlank() }.distinct()

private fun continueList(l: Lib): List<Any> =
    (l.movies.filter { it.started }.map { (it.watch?.lastPlayed ?: 0) to it as Any } + l.shows.filter { it.started }.map { it.lastPlayed to it as Any })
        .sortedByDescending { it.first }.map { it.second }

/** Fila de carátulas de Inicio (no se muestra si está vacía). */
private fun LazyListScope.posterRow(key: String, title: String, list: List<Any>, cols: Int) {
    if (list.isEmpty()) return
    item(key = "h/$key") { Header(title) }
    item(key = "r/$key") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            // Cada carátula por su peli: si entra una nueva, el foco sigue a la misma (beta 21).
            val keys = list.map { "$key/" + when (it) { is Movie -> it.key; is Saga -> it.key; else -> (it as Show).key } }
            list.forEachIndexed { i, it ->
                androidx.compose.runtime.key(keys[i]) {
                    val m = Modifier.weight(1f).keep(keys[i], keys.getOrNull(i + 1), keys.getOrNull(i - 1))
                    when (it) {
                        is Movie -> MoviePoster(it, m)
                        is Show -> ShowPoster(it, m)
                        is Saga -> SagaPoster(it, m)
                    }
                }
            }
            repeat(cols - list.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Idioma de la tele (Android): el de los subtítulos del filtro. */
private fun tvLang(): String = java.util.Locale.getDefault().language

/**
 * Orden (tocar el elegido lo da vuelta) y filtros. Se guardan (ViewPrefs).
 * Beta 80: botones chicos de esquina redondeada con ícono (mockup aprobado por Ber), así entran más por fila.
 */
@OptIn(ExperimentalLayoutApi::class)
/**
 * Beta 123: lo que se ve con el orden y los filtros de Pelis o Series (compartidos con la pantalla de cada género).
 * Subtítulos en el idioma de la tele (beta 55; los externos, según lo que ya se miró de cada carpeta).
 */
fun shownWithFilters(series: Boolean, movies: List<Movie>, shows: List<Show>): List<Any> {
    val lang = tvLang()
    val ext = app.flarebelt.scan.ExtSubsRepo.items
    val extOf: (String) -> Set<String>? = { ext[it] }
    return if (series) sortShows(
        shows.filter { it.keeps(ViewPrefs.showQ, ViewPrefs.showHdr, ViewPrefs.showFmt) && (!ViewPrefs.showEsp || it.spanishAudio) && favKeeps(ViewPrefs.showFav, it.key) && ViewPrefs.showSubs.keeps(if (ViewPrefs.showSubs == SubFilter.TODAS) null else it.subsIn(lang, extOf)) },
        ViewPrefs.showSort, ViewPrefs.showAsc, false, ViewPrefs.showFilter,
    )
    else sortMovies(
        movies.filter { it.keeps(ViewPrefs.movieQ, ViewPrefs.movieHdr, ViewPrefs.movieFmt) && (!ViewPrefs.movieEsp || it.spanishAudio) && favKeeps(ViewPrefs.movieFav, it.key) && ViewPrefs.movieSubs.keeps(if (ViewPrefs.movieSubs == SubFilter.TODAS) null else it.subsIn(lang, extOf)) },
        ViewPrefs.movieSort, ViewPrefs.movieAsc, false, ViewPrefs.movieFilter,
    )
}

/** La cuenta de lo que se ve, con los filtros puestos. */
@Composable
fun FilterCount(series: Boolean, lead: String) {
    val f = if (series) ViewPrefs.showFilter else ViewPrefs.movieFilter
    val q = if (series) ViewPrefs.showQ else ViewPrefs.movieQ
    val h = if (series) ViewPrefs.showHdr else ViewPrefs.movieHdr
    val fm = if (series) ViewPrefs.showFmt else ViewPrefs.movieFmt
    val esp = if (series) ViewPrefs.showEsp else ViewPrefs.movieEsp
    val fav = if (series) ViewPrefs.showFav else ViewPrefs.movieFav
    val subs = if (series) ViewPrefs.showSubs else ViewPrefs.movieSubs
    Text(
        lead +
            (if (f != WatchFilter.TODAS) " · " + f.label.lowercase() else "") + (if (q != QualityFilter.TODAS) " · " + q.label else "") +
            (if (h != HdrFilter.TODOS) " · " + h.label else "") + (if (fm != FormatFilter.TODOS) " · " + fm.label else "") + (if (esp) t(R.string.f_spanish_audio) else "") + (when (fav) { 1 -> t(R.string.f_favorites); 2 -> t(R.string.f_unrated); else -> "" }) +
            (if (subs != SubFilter.TODAS) t(R.string.f_subs_in, subs.label, langBase(tvLang()).lowercase()) else ""),
        color = Fb.Texto2,
    )
}

@Composable
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun SortBar(series: Boolean, first: Modifier) = Column {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (series) ShowSort.entries.forEachIndexed { i, o ->
            val on = o == ViewPrefs.showSort
            Chip(o.label, sortIcon(o.name), on, if (i == 0) first else Modifier, dir = if (on) ViewPrefs.showAsc else null) { ViewPrefs.pickShow(o) }
        } else MovieSort.entries.forEachIndexed { i, o ->
            val on = o == ViewPrefs.movieSort
            Chip(o.label, sortIcon(o.name), on, if (i == 0) first else Modifier, dir = if (on) ViewPrefs.movieAsc else null) { ViewPrefs.pickMovie(o) }
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
        val f = if (series) ViewPrefs.showFilter else ViewPrefs.movieFilter
        WatchFilter.entries.forEach { o ->
            val ic = when (o) { WatchFilter.TODAS -> Icons.Outlined.Visibility; WatchFilter.NO_VISTAS -> Icons.Outlined.VisibilityOff; WatchFilter.EMPEZADAS -> Icons.Outlined.Schedule }
            Chip(o.label, ic, o == f, Modifier) { ViewPrefs.pickFilter(series, o) }
        }
        // Un botón por filtro que pasa por sus opciones (siempre el mismo botón: el foco no se mueve).
        // Beta 91: sin «Género» (Ber: ya está la fila de Géneros).
        val q = if (series) ViewPrefs.showQ else ViewPrefs.movieQ
        Chip(t(R.string.quality_x, q.shown), Icons.Outlined.Hd, q != QualityFilter.TODAS, Modifier) { ViewPrefs.cycleQuality(series) }
        val h = if (series) ViewPrefs.showHdr else ViewPrefs.movieHdr
        Chip(t(R.string.hdr_x, h.label), Icons.Outlined.WbSunny, h != HdrFilter.TODOS, Modifier) { ViewPrefs.cycleHdr(series) }
        val fm = if (series) ViewPrefs.showFmt else ViewPrefs.movieFmt
        Chip(t(R.string.format_x, fm.label), Icons.Outlined.Movie, fm != FormatFilter.TODOS, Modifier) { ViewPrefs.cycleFormat(series) }
        val esp = if (series) ViewPrefs.showEsp else ViewPrefs.movieEsp
        Chip(t(R.string.spanish_audio), Icons.Outlined.VolumeUp, esp, Modifier) { ViewPrefs.toggleEsp(series) }
        // Beta 108 (Ber): tu puntaje de Simkl desde lo elegido en Ajustes › Mis favoritos.
        val fav = if (series) ViewPrefs.showFav else ViewPrefs.movieFav
        Chip(if (fav == 2) t(R.string.unrated) else t(R.string.favorites), if (fav == 1) Icons.Outlined.Star else Icons.Outlined.StarOutline, fav != 0, Modifier) { ViewPrefs.toggleFav(series) }
        val subs = if (series) ViewPrefs.showSubs else ViewPrefs.movieSubs
        Chip(t(R.string.subtitles_x, subs.label), Icons.Outlined.Subtitles, subs != SubFilter.TODAS, Modifier) { ViewPrefs.cycleSubs(series) }
    }
}

private fun sortIcon(name: String): ImageVector = when (name) {
    "ESTRENO" -> Icons.Outlined.CalendarMonth
    "NOMBRE" -> Icons.Outlined.SortByAlpha
    "AGREGADA" -> Icons.Outlined.CreateNewFolder
    "PUNTAJE" -> Icons.Outlined.StarOutline
    else -> Icons.Outlined.Storage
}

/**
 * Botón chico de filtro u orden: el elegido, azul lleno; el resto, oscuro con borde azul. [dir]: en el orden elegido,
 * las barritas del sentido (true = de menor a mayor). Siempre el mismo composable: si cambiara, el foco se iría al menú.
 */
@Composable
private fun Chip(text: String, icon: ImageVector, on: Boolean, me: Modifier, dir: Boolean? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    val fs = rememberFill()
    // Beta 83: el elegido con foco se vuelve blanco con letras azules (si no, el foco no se nota sobre el azul).
    val white = on && fs.focused
    Row(
        me.fillFocus(fs).focusRing(shape).clip(shape)
            .background(if (white) Color.White else if (on) Fb.Acento else Color(0xCC0B1220))
            .border(1.dp, if (on) Fb.Acento else Color(0x9900B3FF), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (white) FocusInk else if (on) Color.White else Color(0xFF8FC7FF), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, color = if (white) FocusInk else if (on) Color.White else Color(0xFFDBE4F6), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        if (dir != null) Icon(
            Icons.AutoMirrored.Outlined.Sort, null, tint = if (white) FocusInk else Color.White,
            modifier = Modifier.padding(start = 5.dp).size(15.dp).graphicsLayer { if (dir) scaleY = -1f },
        )
    }
}

@Composable
internal fun Header(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = Fb.Texto, modifier = Modifier.padding(top = 8.dp))
}

/** Estado de cada fuente (docs/UI.md: conectada o desconectada). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SourceChips(sources: List<SourceRow>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sources.forEach { StatusChip(it.name, it.connected) }
    }
}

@Composable
private fun UpdateCard(update: UpdateState, first: Modifier) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.updates), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                if (Updater.installed > 0) t(R.string.installed_beta, Updater.installed) else t(R.string.dev_version),
                color = Fb.Texto2,
            )
            // Beta 67: si ya se sabe que hay una beta nueva, el mismo botón se pone rojo y abre el aviso para actualizar.
            val newer = update.latest?.beta?.takeIf { Updater.installed > 0 && it > Updater.installed }
            val fs = rememberFill()
            Button(
                // Nunca se desactiva (perdería el foco y la tele lo manda al menú): si está ocupado, lo dice.
                onClick = {
                    if (newer != null) update.showDialog = true
                    else if (!update.checking) scope.launch { update.checkNow() }
                },
                colors = fillColors(fs, bg = if (newer != null) Fb.Alerta else Fb.Acento),
                modifier = first.fillFocus(fs).focusRing(RoundedCornerShape(50)),
            ) { Text(when { update.checking -> t(R.string.searching); newer != null -> t(R.string.update_to_beta, newer); else -> t(R.string.check_updates) }) }
            update.message?.let { Text(it, color = Fb.Texto2) }
        }
    }
}

/** Ajustes → Tamaño de la interfaz (Chico / Normal / Grande). */
@Composable
private fun SizeCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.ui_size), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UiSize.entries.forEach { sz ->
                    val on = SizePref.current == sz
                    val fs = rememberFill()
                    Button(
                        onClick = { SizePref.set(ctx, sz) },
                        colors = fillColors(fs, on),
                        modifier = Modifier.fillFocus(fs).then(Modifier.focusRing(RoundedCornerShape(50))),
                    ) { Text(if (on) "✓ " + sz.label else sz.label) }
                }
            }
        }
    }
}

/**
 * Beta 124: Ajustes › Idioma. «Igual que el sistema» o uno de los 13, cada uno con su nombre en su idioma, y el ícono
 * universal de idioma (globos 文/A) para encontrarlo aunque la app esté en un idioma que no se entiende.
 * En Android 13+ el sistema rearma la pantalla solo; antes, recreate().
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LangCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val now = androidx.compose.runtime.remember { app.flarebelt.Lang.current() }
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.ic_language), null, Modifier.size(34.dp))
                Text(t(R.string.language), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            }
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                app.flarebelt.Lang.CODES.forEachIndexed { i, code ->
                    val on = now == code
                    val name = if (code.isEmpty()) t(R.string.language_system) else app.flarebelt.Lang.NATIVE[i]
                    val fs = rememberFill()
                    Button(
                        onClick = {
                            if (!on) {
                                app.flarebelt.Lang.set(code)
                                if (android.os.Build.VERSION.SDK_INT < 33) (ctx as? android.app.Activity)?.recreate()
                            }
                        },
                        colors = fillColors(fs, on),
                        modifier = Modifier.keep("idioma/" + code.ifEmpty { "sistema" }).fillFocus(fs).then(Modifier.focusRing(RoundedCornerShape(50))),
                    ) { Text(if (on) "✓ $name" else name) }
                }
            }
        }
    }
}

/** Ajustes › Modo de pantalla (beta 94): Automático / TV / Teléfono. Al elegir, la app se rearma en ese modo. */
@Composable
private fun UiModeCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val now = androidx.compose.runtime.remember { UiModePref.get(ctx) }
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.screen_mode), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                UiMode.entries.forEach { m ->
                    val on = now == m
                    val fs = rememberFill()
                    Button(
                        onClick = {
                            if (!on) {
                                UiModePref.set(ctx, m)
                                (ctx as? android.app.Activity)?.recreate()
                            }
                        },
                        colors = fillColors(fs, on),
                        modifier = Modifier.keep("modo/" + m.name).fillFocus(fs).then(Modifier.focusRing(RoundedCornerShape(50))),
                    ) { Text(if (on) "✓ " + m.label else m.label) }
                }
            }
            Text(
                t(R.string.screen_mode_text1) +
                    t(R.string.screen_mode_text2),
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Beta 99: la animación de inicio, prendida o no y con o sin sonido. */
@Composable
private fun IntroCard() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val onS = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(IntroPref.on(ctx)) }
    val soundS = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(IntroPref.sound(ctx)) }
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.intro_animation), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(true to t(R.string.yes), false to t(R.string.no)).forEach { (v, label) ->
                    val sel = onS.value == v
                    val fs = rememberFill()
                    Button(
                        onClick = { onS.value = v; IntroPref.setOn(ctx, v) },
                        colors = fillColors(fs, sel),
                        modifier = Modifier.keep("intro/$v").fillFocus(fs).then(Modifier.focusRing(RoundedCornerShape(50))),
                    ) { Text(if (sel) t(R.string.check_label, label) else label) }
                }
                listOf(true to t(R.string.with_sound), false to t(R.string.without_sound)).forEach { (v, label) ->
                    val sel = soundS.value == v
                    val fs = rememberFill()
                    Button(
                        onClick = { soundS.value = v; IntroPref.setSound(ctx, v) },
                        colors = fillColors(fs, sel),
                        modifier = Modifier.keep("intro/sonido/$v").fillFocus(fs).then(Modifier.focusRing(RoundedCornerShape(50))),
                    ) { Text(if (sel) t(R.string.check_label, label) else label) }
                }
            }
            Text(t(R.string.intro_text),
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Acerca de: texto a la izquierda y el ícono grande a la derecha, con la firma. */
@Composable
private fun AboutCard(logo: Dp) {
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(t(R.string.about), style = MaterialTheme.typography.titleMedium, color = Fb.Acento)
                Logo(30)
                Text("Your cinematic universe: movies · series · episodes", color = Fb.Texto2)
                Text(
                    t(R.string.version_space) + (if (Updater.installed > 0) "beta ${Updater.installed}" else t(R.string.dev_low)),
                    color = Fb.Texto2,
                )
                Text("@Sr.BernS - Bernardo Soage - Corrientes Argentina", color = Fb.Texto, modifier = Modifier.padding(top = 8.dp))
                // Atribución que piden los términos de TMDb.
                Text(t(R.string.credit_tmdb), color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp))
                Text("This product uses the TMDB API but is not endorsed or certified by TMDB.", color = Fb.Texto2,
                    style = MaterialTheme.typography.bodySmall)
                Text(t(R.string.credit_os), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
                Text(t(R.string.credit_nova), color = Fb.Texto2,
                    style = MaterialTheme.typography.bodySmall)
                // Beta 124: sin botón (la tele no tiene navegador): el link a la vista.
                Text(t(R.string.translation_help) + " " + t(R.string.translation_help_sub) + ": github.com/bersoage/FlareBelt/issues",
                    color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.width(16.dp))
            // Beta 99 (Ber): el diafragma con el destello entero, como el ícono.
            Image(painterResource(R.drawable.diafragma_flare), contentDescription = "FlareBelt", modifier = Modifier.height(logo))
        }
    }
}

/**
 * Beta 108 (Ber): Rankings personales. Tus puntajes de Simkl (1 a 10) de lo que está en el disco, de mayor a menor,
 * agrupados por estrellas. Arriba: Todo / Pelis / Series y las estrellas, que se prenden de a varias (ninguna = todas).
 * Los botones son siempre los mismos: al filtrar, el foco se queda donde está.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
private fun LazyListScope.rankingItems(l: Lib, compact: Boolean, first: Modifier) {
    val r = app.flarebelt.simkl.Ratings.items
    val all = l.movies.mapNotNull { m -> r[m.key]?.let { it to (m as Any) } } + l.shows.mapNotNull { s -> r[s.key]?.let { it to (s as Any) } }
    if (all.isEmpty()) {
        item {
            Card(first.fillMaxWidth()) {
                Column {
                    Text(t(R.string.no_ratings), style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
                    Text(
                        if (!app.flarebelt.simkl.Simkl.connected) t(R.string.ratings_empty_simkl)
                        else t(R.string.ratings_empty),
                        color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        return
    }
    item(key = "rank/filtros") {
        Column {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(t(R.string.all), t(R.string.movies), t(R.string.shows)).forEachIndexed { i, t ->
                    val ic = when (i) { 0 -> Icons.Outlined.Leaderboard; 1 -> Icons.Outlined.Movie; else -> Icons.Outlined.Tv }
                    Chip(t, ic, RankPrefs.kind == i, if (i == 0) first else Modifier) { RankPrefs.pickKind(i) }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                Chip(t(R.string.all_f), Icons.Outlined.StarOutline, RankPrefs.stars.isEmpty(), Modifier) { RankPrefs.clearStars() }
                (10 downTo 1).forEach { n -> Chip("$n", Icons.Outlined.Star, n in RankPrefs.stars, Modifier) { RankPrefs.toggleStar(n) } }
            }
        }
    }
    // Beta 115: fila de géneros (de lo puntuado del tipo elegido). Filtra; la elegida se saca tocándola de nuevo.
    val ofKind = all.filter { (_, x) -> when (RankPrefs.kind) { 1 -> x is Movie; 2 -> x is Show; else -> true } }
    val genres = rankGenres(ofKind.mapNotNull { it.second as? Movie }, ofKind.mapNotNull { it.second as? Show })
    val genre = RankPrefs.genre.takeIf { g -> genres.any { it.name == g } }.orEmpty()
    if (genres.isNotEmpty()) item(key = "rank/generos") { RankGenreRow(genres, genre, compact) { RankPrefs.pickGenre(it) } }
    val inGenre = genres.firstOrNull { it.name == genre }?.items?.toSet()
    val shown = ofKind.filter { (n, x) ->
        (RankPrefs.stars.isEmpty() || n in RankPrefs.stars) && (inGenre == null || x in inGenre)
    }
    item(key = "rank/cuenta") {
        val movies = shown.count { it.second is Movie }
        Text(t(R.string.movies_shows_count, movies, shown.size - movies) + (if (genre.isNotEmpty()) " · $genre" else "") + t(R.string.ten_to_one), color = Fb.Texto2)
    }
    if (shown.isEmpty()) item(key = "rank/nada") { Text(t(R.string.none_with_filter), color = Fb.Texto2) }
    val cols = if (compact) 3 else 6
    val collator = java.text.Collator.getInstance(app.flarebelt.Lang.locale())
    shown.groupBy { it.first }.toSortedMap(compareByDescending { it }).forEach { (n, group) ->
        item(key = "rank/h$n") { Header("★ $n") }
        val list = group.map { it.second }.sortedWith { a, b -> collator.compare(titleOf(a), titleOf(b)) }
        posterGrid(list, cols, { if (it is Movie) it.key else (it as Show).key }, prefix = "r$n") { x, m ->
            when (x) { is Movie -> MoviePoster(x, m); is Show -> ShowPoster(x, m) }
        }
    }
}

/** Beta 116: filtro de puntaje. 1 = favoritos, 2 = sin puntaje. */
private fun favKeeps(mode: Int, key: String) = when (mode) {
    1 -> app.flarebelt.simkl.Ratings.isFav(key)
    2 -> key !in app.flarebelt.simkl.Ratings.items
    else -> true
}

private fun titleOf(x: Any) = when (x) { is Movie -> x.title; is Show -> x.title; else -> "" }
