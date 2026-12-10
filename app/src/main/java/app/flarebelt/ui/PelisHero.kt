package app.flarebelt.ui

import app.flarebelt.R
import app.flarebelt.t
import app.flarebelt.tp

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flarebelt.play.Player
import app.flarebelt.scan.Movie
import app.flarebelt.scan.Show
import app.flarebelt.scan.badges
import app.flarebelt.scan.clock
import app.flarebelt.tmdb.Tmdb
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/*
 * Beta 75: la cabecera de Pelis del mockup aprobado (design/mockups/pelis-nuevo): destacado que rota cada 8 s
 * (se frena mientras el foco está adentro) y la fila «Recientes» con 10 pelis y «Ver todas».
 * Los botones están FUERA del fundido: si se cambiaran al rotar, el foco se escaparía al menú.
 */
/** Cuál destacado se ve en cada sección. Fuera de la pantalla, para que al volver de una ficha siga el mismo. */
private object HeroState {
    val index = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    /** Se reprodujo desde el destacado: al volver del reproductor, el foco vuelve a Reproducir. */
    var playedHere = false
    /** Dónde quedó la fila Recientes: al volver de «Ver todas» o de una ficha, la tarjeta sigue ahí y recibe el foco. */
    val recentRow = androidx.compose.foundation.lazy.LazyListState()
    val genreRows = HashMap<Boolean, androidx.compose.foundation.lazy.LazyListState>()
    /** Beta 81: versión elegida con «+» en cada peli (índice en sus versiones). */
    val pick = androidx.compose.runtime.mutableStateMapOf<String, Int>()
    /** Última tecla del control adentro del destacado: mientras se usa, no rota. */
    var lastKey = 0L
    var onPlus = false
}

/** La versión que muestra y reproduce el destacado: la elegida con «+», o la mejor disponible. */
private fun heroVersion(m: Movie) = HeroState.pick[m.key]?.let { m.versions.getOrNull(it) }
    ?: m.versions.firstOrNull { it.available } ?: m.versions.first()

/** ¿La sinopsis está en castellano? (TMDb a veces solo la tiene en el idioma original). */
private fun looksSpanish(t: String): Boolean {
    val w = t.lowercase().split(' ', ',', '.', ';')
    val es = w.count { it in setOf("el", "la", "los", "las", "de", "del", "que", "y", "en", "un", "una", "con", "para", "su", "se", "por") }
    val en = w.count { it in setOf("the", "and", "of", "to", "a", "in", "his", "her", "with", "for", "is", "their", "an") }
    return es >= en
}

/** Beta 82: lo que muestra un destacado: una peli, una serie o una saga. */
data class HeroItem(val key: String, val title: String, val backdrop: String, val year: String, val overview: String,
    val movie: Movie? = null, val show: Show? = null, val saga: app.flarebelt.scan.Saga? = null)

private fun firstGenre(ids: List<Int>?) = ids?.firstNotNullOfOrNull { app.flarebelt.scan.GenreRepo.names[it] }

fun Movie.hero() = HeroItem(key, title, backdrop, year, overview, movie = this)
fun Show.hero() = HeroItem(key, title, backdrop, year, overview, show = this)

/** Beta 85: la mezcla cambia cada vez que se abre la app (y queda igual mientras está abierta). */
private val shuffleSeed = System.currentTimeMillis()

/** Toma [pool] candidatos, los mezcla y deja [n] (más aleatorio, pedido de Ber). */
private fun <T> mix(list: List<T>, pool: Int = 30, n: Int = 10): List<T> = list.take(pool).shuffled(kotlin.random.Random(shuffleSeed)).take(n)

/** Pelis y series empezadas, la última que se vio primero (Inicio y Empezadas). */
private fun following(l: app.flarebelt.scan.Lib): List<HeroItem> =
    (l.movies.filter { it.started && it.backdrop.isNotBlank() }.map { (it.watch?.lastPlayed ?: 0) to it.hero() } +
        l.shows.filter { it.started && it.backdrop.isNotBlank() }.map { it.lastPlayed to it.hero() }).sortedByDescending { it.first }.map { it.second }

/**
 * El destacado de cada sección (vacío = sin destacado; entonces va el título de la sección). Beta 85 (Ber):
 * Inicio y Empezadas, lo que estás siguiendo; Pelis, las mejor puntuadas con los filtros puestos ([movies]);
 * Series, las más nuevas con los filtros ([shows]). Todo mezclado al azar.
 */
fun heroFor(section: Section, l: app.flarebelt.scan.Lib, movies: List<Movie> = l.movies, shows: List<Show> = l.shows): List<HeroItem> {
    fun latest() = (l.movies.filter { it.backdrop.isNotBlank() && it.available }.map { it.addedAt to it.hero() } +
        l.shows.filter { it.backdrop.isNotBlank() }.map { it.addedAt to it.hero() }).sortedByDescending { it.first }.map { it.second }
    fun pelis(ms: List<Movie>) = ms.filter { it.backdrop.isNotBlank() && it.available }.sortedByDescending { it.rating }.map { it.hero() }
    fun series(ss: List<Show>) = ss.filter { it.backdrop.isNotBlank() }.sortedByDescending { it.lastAired }.map { it.hero() }
    return when (section) {
        Section.INICIO, Section.EMPEZADAS -> mix(following(l).ifEmpty { if (section == Section.INICIO) latest() else emptyList() })
        // Beta 107: si no hay ninguna disponible (la PC no responde), igual van las que tienen fondo: el banner no desaparece.
        Section.PELIS -> mix(pelis(movies).ifEmpty { pelis(l.movies) }.ifEmpty {
            l.movies.filter { it.backdrop.isNotBlank() }.sortedByDescending { it.rating }.map { it.hero() }
        })
        Section.SERIES -> mix(series(shows).ifEmpty { series(l.shows) })
        Section.SAGAS -> mix(app.flarebelt.scan.sagas(l.movies, app.flarebelt.scan.SagaRepo.universes).sortedByDescending { it.addedAt }.mapNotNull { s ->
            val info = app.flarebelt.scan.SagaRepo.info[s.id]
            val art = info?.backdrop?.ifBlank { null } ?: s.movies.firstOrNull { it.backdrop.isNotBlank() }?.backdrop ?: return@mapNotNull null
            HeroItem(s.key, s.name, art, tp(R.plurals.movies_n, s.movies.size, s.movies.size), "", saga = s)
        })
        else -> emptyList()
    }
}

/** Ensancha [extra] a cada lado (hasta el borde de la lista, sobre su margen). */
fun Modifier.bleed(extra: Dp): Modifier = layout { m, c ->
    val e = extra.roundToPx()
    val w = c.maxWidth + 2 * e
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place(-e, 0) }
}

/** El destacado de una sección, como ítem de la lista. */
fun LazyListScope.heroItem(section: Section, l: app.flarebelt.scan.Lib, compact: Boolean, movies: List<Movie> = l.movies, shows: List<Show> = l.shows) {
    val list = heroFor(section, l, movies, shows)
    if (list.isNotEmpty()) item(key = "destacado") { Hero(section.name, list, compact) }
}

/** Los ítems de arriba de Pelis: destacado y Recientes. */
fun LazyListScope.pelisTop(l: app.flarebelt.scan.Lib, compact: Boolean, shown: List<Movie> = l.movies) {
    val all = l.movies
    heroItem(Section.PELIS, l, compact, movies = shown)
    val recent = all.sortedByDescending { it.addedAt }
    if (recent.size >= 2) {
        item(key = "h/recientes") { Header(t(R.string.recent)) }
        item(key = "r/recientes") { RecentRow(recent.take(10), recent.size, compact) }
    }
    genreItems(genresOf(all), false, compact)
}

/** Beta 82: arriba de Series, destacado y Géneros. */
fun LazyListScope.seriesTop(l: app.flarebelt.scan.Lib, compact: Boolean, shown: List<Show> = l.shows) {
    heroItem(Section.SERIES, l, compact, shows = shown)
    genreItems(showGenresOf(l.shows), true, compact)
}

private fun LazyListScope.genreItems(genres: List<GenreGroup>, series: Boolean, compact: Boolean) {
    if (genres.isEmpty()) return
    item(key = "h/generos") { Header(t(R.string.genres)) }
    item(key = "r/generos") { GenreRow(genres, series, compact) }
}

/** Un género con sus pelis o series del disco (la más nueva primero). */
class GenreGroup(val id: Int, val name: String, val items: List<Any>, var art: String = "")

private fun group(pairs: List<Pair<Any, List<Int>?>>, added: (Any) -> Long, art: (Any) -> String): List<GenreGroup> {
    val out = HashMap<Int, MutableList<Any>>()
    pairs.forEach { (x, gs) -> gs?.forEach { g -> out.getOrPut(g) { ArrayList() } += x } }
    return out.entries.filter { it.key in app.flarebelt.scan.GenreRepo.names }
        .map { (g, l) -> GenreGroup(g, app.flarebelt.scan.GenreRepo.names.getValue(g), l.sortedByDescending(added)) }
        .sortedByDescending { it.items.size }
        .also { gs ->
            // Una imagen distinta para cada género (si alcanza): la primera de los suyos que no usó otro.
            val used = HashSet<String>()
            gs.forEach { g ->
                val pick = g.items.map(art).firstOrNull { it.isNotBlank() && it !in used } ?: g.items.map(art).firstOrNull { it.isNotBlank() }
                g.art = pick.orEmpty(); used += g.art
            }
        }
}

fun genresOf(all: List<Movie>): List<GenreGroup> =
    group(all.map { it to app.flarebelt.scan.GenreRepo.byMovie[it.tmdbId] }, { (it as Movie).addedAt }, { (it as Movie).backdrop })

fun showGenresOf(all: List<Show>): List<GenreGroup> =
    group(all.map { it to app.flarebelt.scan.GenreRepo.byShow[it.tmdbId] }, { (it as Show).addedAt }, { (it as Show).backdrop })

private fun genreIcon(id: Int): androidx.compose.ui.graphics.vector.ImageVector = when (id) {
    28, 10759 -> Icons.Outlined.LocalFireDepartment
    12 -> Icons.Outlined.Explore
    16 -> Icons.Outlined.Animation
    35 -> Icons.Outlined.SentimentVerySatisfied
    80 -> Icons.Outlined.Gavel
    99, 10764 -> Icons.Outlined.Videocam
    18 -> Icons.Outlined.TheaterComedy
    10751, 10762 -> Icons.Outlined.FamilyRestroom
    14 -> Icons.Outlined.AutoAwesome
    36 -> Icons.Outlined.AccountBalance
    27 -> Icons.Outlined.Dangerous
    10402 -> Icons.Outlined.MusicNote
    9648 -> Icons.Outlined.Psychology
    10749, 10766 -> Icons.Outlined.FavoriteBorder
    878, 10765 -> Icons.Outlined.RocketLaunch
    10770, 10763 -> Icons.Outlined.Tv
    53 -> Icons.Outlined.Visibility
    10752, 10768 -> Icons.Outlined.MilitaryTech
    37 -> Icons.Outlined.Landscape
    10767 -> Icons.Outlined.Mic
    else -> Icons.Outlined.Movie
}

/** Fila de géneros: tarjetas con un fondo suyo, borroso y oscuro, el ícono con brillo y el nombre. */
@Composable
private fun GenreRow(list: List<GenreGroup>, series: Boolean, compact: Boolean) {
    val side = if (compact) 16.dp else 36.dp
    LazyRow(
        state = HeroState.genreRows.getOrPut(series) { androidx.compose.foundation.lazy.LazyListState() },
        modifier = Modifier.bleed(side).fadeSides(),
        contentPadding = PaddingValues(horizontal = side, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(list, key = { "gen/" + it.id }) { g -> GenreCard(g, series, if (compact) 120.dp else 136.dp) }
    }
}

@Composable
private fun GenreCard(g: GenreGroup, series: Boolean, w: Dp, selected: Boolean = false, onClick: (() -> Unit)? = null) {
    val shape = RoundedCornerShape(12.dp)
    val art = g.art
    Box(
        Nav.mark("gen/" + g.id).width(w).height(w * 0.58f).focusRing(RoundedCornerShape(16.dp), grow = true)
            .clip(shape).background(Fb.Superficie)
            .then(if (selected) Modifier.border(2.dp, Color(0xFF58E1FF), shape) else Modifier)
            .clickable { if (onClick != null) onClick() else Nav.open(Level.GenreL(g.id, series), "gen/" + g.id) },
    ) {
        if (art.isNotBlank()) AsyncImage(
            model = Tmdb.backdropSmall(art), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(3.dp).graphicsLayer { alpha = 0.38f },
        )
        Box(
            Modifier.fillMaxSize()
                .background(Brush.linearGradient(0f to Color(0x3300B3FF), 0.5f to Color.Transparent))
                .background(Brush.verticalGradient(0f to Color(0x66000000), 1f to Color(0xDD000000)))
                .border(1.dp, glassEdge, shape),
        )
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                genreIcon(g.id), null, tint = Color.White,
                modifier = Modifier.size(24.dp).drawBehind {
                    drawCircle(Brush.radialGradient(0f to Color(0x8800B3FF), 1f to Color.Transparent), radius = size.minDimension)
                },
            )
            Text(g.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, style = TextStyle(shadow = darkText), modifier = Modifier.padding(top = 6.dp, start = 6.dp, end = 6.dp))
        }
    }
}

@Composable
private fun Hero(section: String, list: List<HeroItem>, compact: Boolean) {
    val idx = (HeroState.index[section] ?: 0).coerceIn(0, list.lastIndex)
    // Beta 81: rota cada 8 s aunque el foco esté en el botón (Ber: «el banner no rota»). Se frena mientras se
    // aprietan teclas adentro, y sobre «+» (que aparece solo en las pelis con más de una versión).
    val secs = HeroPref.seconds
    LaunchedEffect(section, list.size, secs) {
        if (list.size < 2 || secs <= 0) return@LaunchedEffect
        val ms = secs * 1000L
        while (true) {
            delay(ms)
            if (System.currentTimeMillis() - HeroState.lastKey >= ms && !HeroState.onPlus)
                HeroState.index[section] = ((HeroState.index[section] ?: 0) + 1) % list.size
        }
    }
    val it = list[idx]
    if (!compact) androidx.compose.runtime.SideEffect { BackdropState.art[section] = it.backdrop }
    val play = remember { FocusRequester() }
    LaunchedEffect(Player.returned) {
        if (Player.returned == 0 || !HeroState.playedHere) return@LaunchedEffect
        HeroState.playedHere = false
        withFrameNanos { }; withFrameNanos { }
        runCatching { play.requestFocus() }
    }
    val h = if (compact) 250.dp else 330.dp
    Box(
        Modifier.bleed(if (compact) 16.dp else 36.dp).height(h)
            .onPreviewKeyEvent { HeroState.lastKey = System.currentTimeMillis(); false },
    ) {
        // Arte y textos con fundido; los botones, aparte y siempre los mismos.
        Crossfade(targetState = it, animationSpec = tween(900), label = "destacado") { x ->
            Box(Modifier.fillMaxSize()) {
                // Beta 121: en la tele el fondo lo dibuja HeroBackdrop detrás de la lista (no se corta al salir el destacado).
                if (compact) HeroArt(x.backdrop)
                HeroText(x, compact)
            }
        }
        HeroButtons(it, play, Modifier.align(Alignment.BottomStart).padding(start = 36.dp, bottom = 34.dp))
        Dots(list.size, idx, Modifier.align(Alignment.BottomStart).padding(start = 40.dp, bottom = 12.dp))
    }
}

/**
 * El fondo de la peli a la derecha, desvanecido hacia la izquierda y hacia abajo (nunca un borde seco).
 * Beta 119 (Ber, maqueta design/mockups/fondo-hero): en la tele va entero, 16:9 a todo el ancho, y se sale del
 * destacado hacia abajo, por detrás de la primera fila (que se dibuja encima): no se cortan las cabezas y al pie
 * se funde en la galaxia violeta. Al bajar, sube con la lista. En el teléfono, como antes.
 */
@Composable
private fun HeroArt(backdrop: String, tall: Boolean = false) {
    Box(Modifier.fillMaxSize().then(if (tall) Modifier.wrapContentHeight(Alignment.Top, unbounded = true) else Modifier)) {
        AsyncImage(
            model = Tmdb.backdrop(backdrop), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth()
                .then(if (tall) Modifier.aspectRatio(16f / 9f) else Modifier.fillMaxHeight())
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = 0.95f }
                .drawWithContent {
                    drawContent()
                    // Oscurece la izquierda (para leer el texto) DENTRO de la imagen: así se desvanece con ella.
                    drawRect(Brush.horizontalGradient(0f to Color(0xCC000000), 0.45f to Color(0x55000000), 0.75f to Color.Transparent))
                    // Beta 97 (Ber): el fondo abarca más, a la izquierda y hacia abajo.
                    val c = Offset(size.width * 0.68f, size.height * 0.35f)
                    drawRect(
                        Brush.radialGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Transparent, center = c, radius = size.width * 0.95f),
                        blendMode = BlendMode.DstIn,
                    )
                    if (!tall) drawRect(Brush.verticalGradient(0f to Color.Black, 0.6f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
                    else {
                        drawRect(Brush.verticalGradient(0f to Color.Black, 0.42f to Color.Black, 0.6f to Color(0x88000000), 0.8f to Color.Transparent), blendMode = BlendMode.DstIn)
                        // La franja donde se apaga la imagen se tiñe de la galaxia violeta (Ber: «no dejamos de lado la galaxia»).
                        drawRect(Brush.radialGradient(0f to Color(0x557A3DFF), 1f to Color.Transparent, center = Offset(size.width * 0.62f, size.height * 0.62f), radius = size.width * 0.32f))
                        drawRect(Brush.radialGradient(0f to Color(0x443A1F9A), 1f to Color.Transparent, center = Offset(size.width * 0.3f, size.height * 0.7f), radius = size.width * 0.26f))
                        drawRect(Brush.radialGradient(0f to Color(0x332E5BFF), 1f to Color.Transparent, center = Offset(size.width * 0.88f, size.height * 0.72f), radius = size.width * 0.28f))
                    }
                },
        )
    }
}

private val glowText = Shadow(Color(0x8800B3FF), Offset.Zero, 30f)
private val darkText = Shadow(Color(0xCC000000), Offset(0f, 3f), 18f)

@Composable
private fun HeroText(x: HeroItem, compact: Boolean) {
    Column(
        Modifier.padding(start = 36.dp, top = if (compact) 18.dp else 34.dp).widthIn(max = if (compact) 420.dp else 470.dp),
    ) {
        Text(
            x.title, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White,
            style = TextStyle(fontFamily = Montserrat, fontWeight = FontWeight.ExtraBold, fontSize = if (compact) 30.sp else 40.sp,
                lineHeight = if (compact) 32.sp else 42.sp, shadow = glowText),
        )
        // Beta 81 (estilo que pasó Ber), beta 97: año · duración · ★ · género.
        val m = x.movie
        val v = m?.let { heroVersion(it) }
        when {
            m != null -> InfoLine(m.year, firstGenre(app.flarebelt.scan.GenreRepo.byMovie[m.tmdbId]), v?.tech?.durationMs ?: 0, m.rating)
            x.show != null -> InfoLine(x.year, firstGenre(app.flarebelt.scan.GenreRepo.byShow[x.show.tmdbId]), 0, x.show.rating)
            else -> InfoLine(x.year, null, 0)
        }
        x.show?.let { s -> Text(tp(R.plurals.seasons_n, s.seasons.size, s.seasons.size) + " · " + tp(R.plurals.episodes_n, s.episodes.size, s.episodes.size),
            color = Color(0xFFC6D2EA), style = TextStyle(fontSize = 13.sp, shadow = darkText), modifier = Modifier.padding(top = 6.dp)) }
        if (v != null) InfoBadges(v, Modifier.padding(top = 10.dp))
        if (x.overview.isNotBlank() && !compact && looksSpanish(x.overview)) Text(
            x.overview, maxLines = 3, overflow = TextOverflow.Ellipsis, color = Color(0xFFD4DCEE),
            style = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, shadow = darkText), modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** «2024 · Ciencia ficción · 2h 46min», con puntitos chicos. */
@Composable
fun InfoLine(year: String, genre: String?, durationMs: Long, rating: Double = 0.0) {
    // Beta 97 (maqueta que eligió Ber): año · duración · ★ puntaje · géneros, en un solo renglón.
    val dur = durationMs.takeIf { it > 0 }?.let { ms -> val min = ms / 60000; if (min >= 60) t(R.string.h_min, min / 60, min % 60) else t(R.string.min_n, min) }
    val stars = rating.takeIf { it > 0 }?.let { "★ %.1f".format(app.flarebelt.Lang.locale(), it) }
    val parts = listOfNotNull(year.ifBlank { null }, dur, stars, genre)
    if (parts.isEmpty()) return
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, t ->
            if (i > 0) Box(Modifier.padding(horizontal = 9.dp).size(3.dp).background(Color(0xFFC6D2EA), RoundedCornerShape(50)))
            Text(t, color = Color(0xFFE6ECF8), style = TextStyle(fontSize = 15.sp, shadow = darkText))
        }
    }
}

/**
 * Beta 97 (maqueta que eligió Ber): insignias iguales, de borde fino azul y texto celeste.
 * Resolución, HDR10 y Dolby Vision por separado (si están los dos van los dos), el audio y «Subs: Español»
 * si hay subtítulos en castellano: primero los del archivo; si no, los de afuera.
 */
@Composable
fun InfoBadges(v: app.flarebelt.scan.Version, modifier: Modifier = Modifier) {
    val t = v.tech
    val vid = t?.video
    val res = vid?.let { app.flarebelt.scan.resolutionLabel(it.width, it.height) }?.ifEmpty { null } ?: v.quality.ifEmpty { null }
    val hdr = vid?.let { it.hdr.ifEmpty { if (it.dvProfile > 0 && it.dvCompat == 1) "HDR10" else null } }
    val dv = vid?.takeIf { it.dvProfile > 0 }?.let { "Dolby Vision" }
    val audio = t?.audio.orEmpty()
    val au = when {
        audio.any { it.atmos } -> "Atmos"
        else -> audio.maxOfOrNull { it.channels }?.takeIf { it >= 6 }?.let { app.flarebelt.scan.channelsLabel(it) }
    }
    val inside = t?.subs.orEmpty().any { app.flarebelt.scan.langKey(it.lang) == "es" }
    val outside by androidx.compose.runtime.produceState(false, v.fingerprint, inside) {
        if (!inside) value = runCatching { app.flarebelt.scan.Library.externalSubsOf(v.fingerprint).any { app.flarebelt.scan.langKey(it.lang) == "es" } }.getOrDefault(false)
    }
    val list = listOfNotNull(res, hdr, dv, au, if (inside || outside) t(R.string.badge_spanish_subs) else null)
    if (list.isEmpty()) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        list.forEach { InfoPill(it) }
    }
}

@Composable
private fun InfoPill(text: String) {
    Text(
        text, color = Color(0xFF7FDCFF), fontWeight = FontWeight.Medium, fontSize = 12.sp,
        modifier = Modifier
            .background(Color(0xCC0B1A2B), RoundedCornerShape(6.dp))
            .border(1.dp, Color(0xFF1D3A55), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

@Composable
private fun HeroButtons(x: HeroItem, play: FocusRequester, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        val m = x.movie
        // Siempre el mismo primer botón (solo cambia el texto): si cambiara de tipo al rotar, el foco se iría al menú.
        val label = when {
            m != null -> m.watch?.takeIf { it.started }?.let { t(R.string.resume_at, clock(it.position)) } ?: t(R.string.play)
            x.show != null -> if (x.show.started) t(R.string.continue_watching) else t(R.string.see_episodes)
            else -> t(R.string.see_saga)
        }
        HeroButton(label, Icons.Filled.PlayArrow, strong = true, me = Modifier.focusRequester(play).then(Nav.mark("destacado/" + x.key))) {
            when {
                m != null -> {
                    val best = heroVersion(m)
                    HeroState.playedHere = true
                    val q = (best.tech?.badges()?.take(2)?.joinToString(" ")?.ifEmpty { null }) ?: best.quality.ifEmpty { null }
                    scope.launch { Player.play(best, m.key, listOfNotNull(m.title, q).joinToString(" · ")) }
                }
                x.show != null -> Nav.open(Level.ShowL(x.show.key), "destacado/" + x.key)
                x.saga != null -> Nav.open(Level.SagaL(x.saga.id), "destacado/" + x.key)
            }
        }
        if (m != null) {
            HeroButton(t(R.string.more_info), Icons.Outlined.Info, strong = false, me = Nav.mark("destacado/i/" + m.key)) {
                Nav.open(Level.MovieL(m.key), "destacado/i/" + m.key)
            }
            // Beta 81: «+» pasa a la versión siguiente (4K DV → 1080p…); el número dice cuántas hay.
            if (m.versions.size > 1) PlusButton(m.versions.size) {
                val cur = m.versions.indexOf(heroVersion(m)).coerceAtLeast(0)
                HeroState.pick[m.key] = (cur + 1) % m.versions.size
            }
        }
    }
}

/** Botón del destacado: el principal es la pastilla azul brillante del menú; el otro, de vidrio. */
@Composable
private fun HeroButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, strong: Boolean, me: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val fs = rememberFill()
    val white = strong && fs.focused
    Row(
        me.fillFocus(fs).focusRing(shape)
            .then(if (white) Modifier.background(Color.White, shape) else if (strong) Modifier.drawBehind { menuPill(this) } else Modifier.background(Color(0x22FFFFFF), shape).border(1.dp, Color(0x44FFFFFF), shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (white) FocusInk else Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = if (white) FocusInk else Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

/** Puntitos de cuál destacado se ve: el actual es una barrita celeste con brillo. */
@Composable
private fun Dots(n: Int, on: Int, modifier: Modifier) {
    if (n < 2) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(n) { i ->
            if (i == on) Box(
                Modifier.width(22.dp).height(6.dp)
                    .drawBehind {
                        drawIntoCanvas { c ->
                            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                                color = 0xFF00B3FF.toInt(); setShadowLayer(6.dp.toPx(), 0f, 0f, 0xFF00B3FF.toInt())
                            }
                            val r = size.height / 2
                            c.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, p)
                        }
                    }
                    .background(Brush.horizontalGradient(listOf(Color(0xFF58E1FF), Color(0xFF00B3FF))), RoundedCornerShape(50)),
            ) else Box(Modifier.size(6.dp).background(Color(0x73FFFFFF), RoundedCornerShape(50)))
        }
    }
}

/** Recientes: 10 carátulas que se desplazan de costado (fundidas en los bordes) y al final «Ver todas». */
@Composable
private fun RecentRow(list: List<Movie>, total: Int, compact: Boolean) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = if (compact) 3 else 6
        val cell = (maxWidth - 18.dp * (cols - 1)) / cols
        LazyRow(
            state = HeroState.recentRow,
            modifier = Modifier.bleed(if (compact) 16.dp else 36.dp).fadeSides(),
            contentPadding = PaddingValues(horizontal = if (compact) 16.dp else 36.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            // Beta 84 (Ber): los pósters de Recientes a la mitad del tamaño (proporcional).
            items(list, key = { "rec/" + it.key }) { m -> MoviePoster(m, Modifier.width(cell * 0.5f), bare = true) }
            item(key = "rec/todas") { SeeAll(total, Modifier.width(cell * 0.5f), cell * 0.75f) }
        }
    }
}

/** Tarjeta «Ver todas» con forma de carátula: vidrio con borde que se apaga. */
@Composable
private fun SeeAll(total: Int, modifier: Modifier, h: Dp) {
    Column(modifier) {
        Box(
            Nav.mark("rec/todas").fillMaxWidth().height(h).focusRing(RoundedCornerShape(14.dp), grow = true)
                .background(Fb.Superficie.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .border(1.dp, glassEdge, RoundedCornerShape(10.dp))
                .clickable { Nav.open(Level.RecentL, "rec/todas") },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(t(R.string.see_all), color = Color.White, fontWeight = FontWeight.Bold, style = TextStyle(fontSize = 16.sp, shadow = glowText))
                Text("→", color = Fb.AcentoSuave, fontSize = 22.sp)
            }
        }
        Text(t(R.string.last_year), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp, start = 3.dp))
    }
}

/** Las agregadas en el último año (nivel 2 de Pelis), la más nueva primero. */
fun recentYear(all: List<Movie>): List<Movie> {
    val since = System.currentTimeMillis() - 365L * 24 * 3600 * 1000
    return all.filter { it.addedAt >= since }.sortedByDescending { it.addedAt }
}

/**
 * Fundido a los costados de una fila que se desplaza: la fila misma se vuelve transparente en los bordes
 * (máscara), en vez de pintarle encima un rectángulo del color del fondo, que dejaba un corte de caja.
 */
fun Modifier.fadeSides(width: Dp = 34.dp): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val f = (width.toPx() / size.width).coerceIn(0f, 0.3f)
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, f to Color.Black, 1f - f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    }

/** Botón redondo «+» de versiones, de vidrio, con el número de versiones. */
@Composable
private fun PlusButton(n: Int, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.size(42.dp).onFocusChanged { HeroState.onPlus = it.isFocused }.focusRing(shape)
            .background(Color(0x22FFFFFF), shape).border(1.dp, Color(0x44FFFFFF), shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Outlined.Add, null, tint = Color.White, modifier = Modifier.size(24.dp))
        Text(
            "$n", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopEnd).background(Fb.Acento, RoundedCornerShape(50)).padding(horizontal = 5.dp),
        )
    }
}


/**
 * Beta 115 (Ber): fila de géneros de Rankings personales. Las mismas tarjetas que en Pelis y Series, pero filtran:
 * la elegida queda con borde cian y tocándola de nuevo se saca. Pelis y series se juntan por nombre del género.
 */
@Composable
fun RankGenreRow(list: List<GenreGroup>, selected: String, compact: Boolean, onPick: (String) -> Unit) {
    val side = if (compact) 16.dp else 36.dp
    LazyRow(
        state = androidx.compose.foundation.lazy.rememberLazyListState(),
        modifier = Modifier.bleed(side).fadeSides(),
        contentPadding = PaddingValues(horizontal = side, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(list, key = { "rgen/" + it.name }) { g ->
            GenreCard(g, false, if (compact) 120.dp else 136.dp, selected = g.name == selected) { onPick(if (g.name == selected) "" else g.name) }
        }
    }
}

/** Géneros de lo puntuado: pelis y series juntas por nombre (la imagen, la primera que haya). */
fun rankGenres(movies: List<Movie>, shows: List<Show>): List<GenreGroup> =
    (genresOf(movies) + showGenresOf(shows)).groupBy { it.name }
        .map { (name, gs) -> GenreGroup(gs.first().id, name, gs.flatMap { it.items }, gs.map { it.art }.firstOrNull { it.isNotBlank() }.orEmpty()) }
        .sortedByDescending { it.items.size }



/** Beta 121: el fondo grande de cada pantalla de la tele (lo publica el destacado o el título; lo dibuja HeroBackdrop). */
object BackdropState { val art = androidx.compose.runtime.mutableStateMapOf<String, String>() }

/**
 * Beta 120 (Ber): Sagas, Empezadas, Próximamente y Rankings llevan arriba un fondo grande al azar de lo que hay
 * en la pantalla, sin datos ni botones: solo el título. Rota solo con fundido. No se puede enfocar: el foco va
 * directo a la grilla. El fondo lo dibuja HeroBackdrop.
 */
@Composable
fun ArtTitle(section: String, title: String, arts: List<String>) {
    val shuffled = remember(section, arts) { arts.shuffled() }
    var idx by remember(section) { androidx.compose.runtime.mutableIntStateOf(0) }
    val secs = HeroPref.seconds
    LaunchedEffect(section, shuffled.size, secs) {
        if (shuffled.size < 2 || secs <= 0) return@LaunchedEffect
        while (true) { delay(secs * 1000L); idx = (idx + 1) % shuffled.size }
    }
    val art = shuffled[idx.coerceIn(0, shuffled.lastIndex)]
    androidx.compose.runtime.SideEffect { BackdropState.art[section] = art }
    Text(title, style = MaterialTheme.typography.headlineLarge.copy(shadow = darkText), color = Fb.Texto)
}

/**
 * Beta 121 (Ber: «el fondo no acompaña el movimiento, desaparece»): el fondo grande se dibuja detrás de la lista,
 * no adentro de un ítem (la lista descarta el ítem al salir de pantalla y el fondo se cortaba de golpe). Se
 * engancha al ítem [anchor] y sube con él aunque ya no esté en pantalla, con lo que miden los ítems que pasaron.
 * [lift]: cuánto más arriba del ítem empieza la imagen.
 */
@Composable
fun HeroBackdrop(section: String, anchor: String, list: androidx.compose.foundation.lazy.LazyListState, lift: Dp) {
    val art = BackdropState.art[section] ?: return
    val sizes = remember(section) { HashMap<Int, Int>() }
    val at = remember(section) { intArrayOf(-1) }
    val y by remember(section, list) {
        androidx.compose.runtime.derivedStateOf {
            val info = list.layoutInfo
            val vis = info.visibleItemsInfo
            vis.forEach { sizes[it.index] = it.size }
            val a = vis.firstOrNull { it.key == anchor }
            if (a != null) { at[0] = a.index; return@derivedStateOf (a.offset - info.viewportStartOffset).toFloat() }
            val f = vis.firstOrNull() ?: return@derivedStateOf null
            if (at[0] < 0 || at[0] > f.index) return@derivedStateOf null
            var v = (f.offset - info.viewportStartOffset).toFloat()
            for (j in at[0] until f.index) v -= (sizes[j] ?: return@derivedStateOf null) + info.mainAxisItemSpacing
            v
        }
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer {
            val v = y
            alpha = if (v == null) 0f else 1f
            translationY = (v ?: 0f) - lift.toPx()
        },
    ) {
        Crossfade(targetState = art, animationSpec = tween(900), label = "fondo") { b -> HeroArt(b, tall = true) }
    }
}
