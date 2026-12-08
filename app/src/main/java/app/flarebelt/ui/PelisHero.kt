package app.flarebelt.ui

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

/** Cuál destacado se ve. Fuera de la pantalla, para que al volver de una ficha siga el mismo (y su botón reciba el foco). */
private object HeroState {
    var index by mutableIntStateOf(0)
    /** Se reprodujo desde el destacado: al volver del reproductor, el foco vuelve a Reproducir. */
    var playedHere = false
    /** Dónde quedó la fila Recientes: al volver de «Ver todas» o de una ficha, la tarjeta sigue ahí y recibe el foco. */
    val recentRow = androidx.compose.foundation.lazy.LazyListState()
    val genreRow = androidx.compose.foundation.lazy.LazyListState()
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

/** Las pelis del destacado: las últimas que entraron, con fondo de TMDb. */
fun heroMovies(all: List<Movie>): List<Movie> =
    all.filter { it.backdrop.isNotBlank() && it.available }.sortedByDescending { it.addedAt }.take(6)

/** Ensancha [extra] a cada lado (hasta el borde de la lista, sobre su margen). */
fun Modifier.bleed(extra: Dp): Modifier = layout { m, c ->
    val e = extra.roundToPx()
    val w = c.maxWidth + 2 * e
    val p = m.measure(c.copy(minWidth = w, maxWidth = w))
    layout(c.maxWidth, p.height) { p.place(-e, 0) }
}

/** Los ítems de arriba de Pelis: destacado y Recientes. */
fun LazyListScope.pelisTop(all: List<Movie>, compact: Boolean) {
    val hero = heroMovies(all)
    if (hero.isNotEmpty()) item(key = "destacado") { Hero(hero, compact) }
    val recent = all.sortedByDescending { it.addedAt }
    if (recent.size >= 2) {
        item(key = "h/recientes") { Header("Recientes") }
        item(key = "r/recientes") { RecentRow(recent.take(10), recent.size, compact) }
    }
    // Beta 76: Géneros (los que hay en el disco, el que más pelis tiene primero).
    val genres = genresOf(all)
    if (genres.isNotEmpty()) {
        item(key = "h/generos") { Header("Géneros") }
        item(key = "r/generos") { GenreRow(genres, compact) }
    }
}

/** Un género con sus pelis del disco (la más nueva primero). */
class GenreGroup(val id: Int, val name: String, val movies: List<Movie>, var art: String = "")

fun genresOf(all: List<Movie>): List<GenreGroup> {
    val by = app.flarebelt.scan.GenreRepo.byMovie
    if (by.isEmpty()) return emptyList()
    val out = HashMap<Int, MutableList<Movie>>()
    all.forEach { m -> by[m.tmdbId]?.forEach { g -> out.getOrPut(g) { ArrayList() } += m } }
    return out.entries.filter { it.key in app.flarebelt.scan.GenreRepo.names }
        .map { (g, l) -> GenreGroup(g, app.flarebelt.scan.GenreRepo.names.getValue(g), l.sortedByDescending { it.addedAt }) }
        .sortedByDescending { it.movies.size }
        .also { gs ->
            // Una imagen distinta para cada género (si alcanza): la primera de sus pelis que no usó otro.
            val used = HashSet<String>()
            gs.forEach { g ->
                val pick = g.movies.firstOrNull { it.backdrop.isNotBlank() && it.backdrop !in used } ?: g.movies.firstOrNull { it.backdrop.isNotBlank() }
                g.art = pick?.backdrop.orEmpty(); used += g.art
            }
        }
}

private fun genreIcon(id: Int): androidx.compose.ui.graphics.vector.ImageVector = when (id) {
    28 -> Icons.Outlined.LocalFireDepartment
    12 -> Icons.Outlined.Explore
    16 -> Icons.Outlined.Animation
    35 -> Icons.Outlined.SentimentVerySatisfied
    80 -> Icons.Outlined.Gavel
    99 -> Icons.Outlined.Videocam
    18 -> Icons.Outlined.TheaterComedy
    10751 -> Icons.Outlined.FamilyRestroom
    14 -> Icons.Outlined.AutoAwesome
    36 -> Icons.Outlined.AccountBalance
    27 -> Icons.Outlined.Dangerous
    10402 -> Icons.Outlined.MusicNote
    9648 -> Icons.Outlined.Psychology
    10749 -> Icons.Outlined.FavoriteBorder
    878 -> Icons.Outlined.RocketLaunch
    10770 -> Icons.Outlined.Tv
    53 -> Icons.Outlined.Visibility
    10752 -> Icons.Outlined.MilitaryTech
    37 -> Icons.Outlined.Landscape
    else -> Icons.Outlined.Movie
}

/** Fila de géneros: tarjetas con el fondo de una peli suyo, borroso y oscuro, el ícono con brillo y el nombre. */
@Composable
private fun GenreRow(list: List<GenreGroup>, compact: Boolean) {
    val side = if (compact) 16.dp else 36.dp
    LazyRow(
        state = HeroState.genreRow,
        modifier = Modifier.bleed(side).fadeSides(),
        contentPadding = PaddingValues(horizontal = side, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        items(list, key = { "gen/" + it.id }) { g -> GenreCard(g, if (compact) 120.dp else 136.dp) }
    }
}

@Composable
private fun GenreCard(g: GenreGroup, w: Dp) {
    val shape = RoundedCornerShape(12.dp)
    val art = g.art
    Box(
        Nav.mark("gen/" + g.id).width(w).height(w * 0.58f).focusRing(RoundedCornerShape(16.dp), grow = true)
            .clip(shape).background(Fb.Superficie)
            .clickable { Nav.open(Level.GenreL(g.id), "gen/" + g.id) },
    ) {
        if (art.isNotBlank()) AsyncImage(
            model = Tmdb.backdropSmall(art), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().blur(3.dp).graphicsLayer { alpha = 0.38f },
        )
        Box(
            Modifier.fillMaxSize()
                .background(Brush.linearGradient(0f to Color(0x332E8BFF), 0.5f to Color.Transparent))
                .background(Brush.verticalGradient(0f to Color(0x66000000), 1f to Color(0xDD000000)))
                .border(1.dp, glassEdge, shape),
        )
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                genreIcon(g.id), null, tint = Color.White,
                modifier = Modifier.size(24.dp).drawBehind {
                    drawCircle(Brush.radialGradient(0f to Color(0x882E8BFF), 1f to Color.Transparent), radius = size.minDimension)
                },
            )
            Text(g.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1,
                style = TextStyle(shadow = darkText), modifier = Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Hero(list: List<Movie>, compact: Boolean) {
    val idx = HeroState.index.coerceIn(0, list.lastIndex)
    // Beta 81: rota cada 8 s aunque el foco esté en Reproducir (Ber: «el banner no rota»). Se frena mientras se
    // aprietan teclas adentro, y sobre «+» (que aparece solo en las pelis con más de una versión).
    LaunchedEffect(list.size) {
        if (list.size < 2) return@LaunchedEffect
        while (true) {
            delay(8000)
            if (System.currentTimeMillis() - HeroState.lastKey >= 8000 && !HeroState.onPlus) HeroState.index = (HeroState.index + 1) % list.size
        }
    }
    val m = list[idx]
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
        Crossfade(targetState = m, animationSpec = tween(900), label = "destacado") { mv ->
            Box(Modifier.fillMaxSize()) {
                HeroArt(mv)
                HeroText(mv, compact)
            }
        }
        HeroButtons(m, play, compact, Modifier.align(Alignment.BottomStart).padding(start = 36.dp, bottom = 34.dp))
        Dots(list.size, idx, Modifier.align(Alignment.BottomStart).padding(start = 40.dp, bottom = 12.dp))
    }
}

/** El fondo de la peli a la derecha, desvanecido hacia la izquierda y hacia abajo (nunca un borde seco). */
@Composable
private fun HeroArt(m: Movie) {
    Box(Modifier.fillMaxSize()) {
        AsyncImage(
            model = Tmdb.backdrop(m.backdrop), contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.align(Alignment.TopEnd).fillMaxWidth(0.78f).fillMaxHeight()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen; alpha = 0.95f }
                .drawWithContent {
                    drawContent()
                    // Oscurece la izquierda (para leer el texto) DENTRO de la imagen: así se desvanece con ella.
                    drawRect(Brush.horizontalGradient(0f to Color(0xCC000000), 0.45f to Color(0x55000000), 0.75f to Color.Transparent))
                    val c = Offset(size.width * 0.75f, size.height * 0.3f)
                    drawRect(
                        Brush.radialGradient(0f to Color.Black, 0.42f to Color.Black, 1f to Color.Transparent, center = c, radius = size.width * 0.78f),
                        blendMode = BlendMode.DstIn,
                    )
                    drawRect(Brush.verticalGradient(0f to Color.Black, 0.4f to Color.Black, 0.92f to Color.Transparent), blendMode = BlendMode.DstIn)
                },
        )
    }
}

private val glowText = Shadow(Color(0x882E8BFF), Offset.Zero, 30f)
private val darkText = Shadow(Color(0xCC000000), Offset(0f, 3f), 18f)

@Composable
private fun HeroText(m: Movie, compact: Boolean) {
    val v = heroVersion(m)
    Column(
        Modifier.padding(start = 36.dp, top = if (compact) 18.dp else 34.dp).widthIn(max = if (compact) 420.dp else 470.dp),
    ) {
        Text(
            m.title, maxLines = 2, overflow = TextOverflow.Ellipsis, color = Color.White,
            style = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.ExtraBold, fontSize = if (compact) 30.sp else 40.sp,
                lineHeight = if (compact) 32.sp else 42.sp, shadow = glowText),
        )
        // Beta 81 (estilo que pasó Ber): año · género · duración.
        InfoLine(m.year, app.flarebelt.scan.GenreRepo.byMovie[m.tmdbId]?.firstNotNullOfOrNull { app.flarebelt.scan.GenreRepo.names[it] }, v.tech?.durationMs ?: 0)
        InfoBadges(v, Modifier.padding(top = 10.dp))
        if (m.overview.isNotBlank() && !compact && looksSpanish(m.overview)) Text(
            m.overview, maxLines = 3, overflow = TextOverflow.Ellipsis, color = Color(0xFFD4DCEE),
            style = TextStyle(fontSize = 13.sp, lineHeight = 19.sp, shadow = darkText), modifier = Modifier.padding(top = 12.dp),
        )
    }
}

/** «2024 · Ciencia ficción · 2h 46min», con puntitos chicos. */
@Composable
fun InfoLine(year: String, genre: String?, durationMs: Long) {
    val dur = durationMs.takeIf { it > 0 }?.let { ms -> val min = ms / 60000; if (min >= 60) "${min / 60}h ${min % 60}min" else "${min}min" }
    val parts = listOfNotNull(year.ifBlank { null }, genre, dur)
    if (parts.isEmpty()) return
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        parts.forEachIndexed { i, t ->
            if (i > 0) Box(Modifier.padding(horizontal = 9.dp).size(3.dp).background(Color(0xFFC6D2EA), RoundedCornerShape(50)))
            Text(t, color = Color(0xFFE6ECF8), style = TextStyle(fontSize = 15.sp, shadow = darkText))
        }
    }
}

/** Insignias redondeadas: la resolución en azul, el HDR en violeta y el audio con su ícono (Atmos, 5.1…). */
@Composable
fun InfoBadges(v: app.flarebelt.scan.Version, modifier: Modifier = Modifier) {
    val vid = v.tech?.video
    val res = vid?.let { app.flarebelt.scan.resolutionLabel(it.width, it.height) }?.ifEmpty { null } ?: v.quality.ifEmpty { null }
    val hdr = vid?.let { if (it.dvProfile > 0) "Dolby Vision" else it.hdr.ifEmpty { null } }
    val audio = v.tech?.audio.orEmpty()
    val au = when {
        audio.any { it.atmos } -> "Dolby Atmos"
        else -> audio.maxOfOrNull { it.channels }?.takeIf { it >= 6 }?.let { app.flarebelt.scan.channelsLabel(it) }
    }
    if (res == null && hdr == null && au == null) return
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        res?.let { InfoPill(it, Color(0xFF3AA0FF), Color(0xFF1F5FE8), 0xAA2E8BFF) }
        hdr?.let { InfoPill(it, Color(0xFF9B7BFF), Color(0xFF5B3DDC), 0xAA7B5CFF) }
        au?.let {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.SurroundSound, null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text(it, color = Color(0xFFE6ECF8), fontWeight = FontWeight.SemiBold, fontSize = 13.sp, modifier = Modifier.padding(start = 5.dp))
            }
        }
    }
}

@Composable
private fun InfoPill(text: String, a: Color, b: Color, g: Long) {
    Text(
        text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp,
        modifier = Modifier
            .drawBehind {
                drawIntoCanvas { c ->
                    val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = g.toInt(); setShadowLayer(8.dp.toPx(), 0f, 0f, g.toInt())
                    }
                    val r = size.height / 2
                    c.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, p)
                }
            }
            .background(Brush.linearGradient(listOf(a, b)), RoundedCornerShape(50))
            .padding(horizontal = 11.dp, vertical = 3.dp),
    )
}

@Composable
private fun HeroButtons(m: Movie, play: FocusRequester, compact: Boolean, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val best = heroVersion(m)
    val w = m.watch
    val started = w?.started == true
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        HeroButton(
            if (started) "Retomar ${clock(w!!.position)}" else "Reproducir", Icons.Filled.PlayArrow, strong = true,
            me = Modifier.focusRequester(play),
        ) {
            HeroState.playedHere = true
            val q = (best.tech?.badges()?.take(2)?.joinToString(" ")?.ifEmpty { null }) ?: best.quality.ifEmpty { null }
            scope.launch { Player.play(best, m.key, listOfNotNull(m.title, q).joinToString(" · ")) }
        }
        HeroButton("Más info", Icons.Outlined.Info, strong = false, me = Nav.mark("destacado/" + m.key)) {
            Nav.open(Level.MovieL(m.key), "destacado/" + m.key)
        }
        // Beta 81: «+» pasa a la versión siguiente (4K DV → 1080p…); el número dice cuántas hay.
        if (m.versions.size > 1) PlusButton(m.versions.size) {
            val cur = m.versions.indexOf(best).coerceAtLeast(0)
            HeroState.pick[m.key] = (cur + 1) % m.versions.size
        }
    }
}

/** Botón del destacado: el principal es la pastilla azul brillante del menú; el otro, de vidrio. */
@Composable
private fun HeroButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, strong: Boolean, me: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        me.focusRing(shape)
            .then(if (strong) Modifier.drawBehind { menuPill(this) } else Modifier.background(Color(0x22FFFFFF), shape).border(1.dp, Color(0x44FFFFFF), shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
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
                                color = 0xFF2E8BFF.toInt(); setShadowLayer(6.dp.toPx(), 0f, 0f, 0xFF2E8BFF.toInt())
                            }
                            val r = size.height / 2
                            c.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, p)
                        }
                    }
                    .background(Brush.horizontalGradient(listOf(Color(0xFF58E1FF), Color(0xFF2E8BFF))), RoundedCornerShape(50)),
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
            items(list, key = { "rec/" + it.key }) { m -> MoviePoster(m, Modifier.width(cell)) }
            item(key = "rec/todas") { SeeAll(total, Modifier.width(cell)) }
        }
    }
}

/** Tarjeta «Ver todas» con forma de carátula: vidrio con borde que se apaga. */
@Composable
private fun SeeAll(total: Int, modifier: Modifier) {
    Column(modifier) {
        Box(
            Nav.mark("rec/todas").fillMaxWidth().focusRing(RoundedCornerShape(14.dp), grow = true).aspectRatio(2f / 3f)
                .background(Fb.Superficie.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                .border(1.dp, glassEdge, RoundedCornerShape(10.dp))
                .clickable { Nav.open(Level.RecentL, "rec/todas") },
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Ver todas", color = Color.White, fontWeight = FontWeight.Bold, style = TextStyle(fontSize = 16.sp, shadow = glowText))
                Text("→", color = Fb.AcentoSuave, fontSize = 22.sp)
            }
        }
        Text("Del último año", color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp, start = 3.dp))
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
