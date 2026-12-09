package app.flarebelt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.flarebelt.data.SourceRow
import app.flarebelt.data.WatchRow
import app.flarebelt.scan.Movie
import app.flarebelt.scan.Show
import app.flarebelt.simkl.Simkl
import app.flarebelt.tmdb.Tmdb
import coil.compose.AsyncImage
import kotlinx.coroutines.delay

/** El fondo se actualiza con el foco, sin participar del layout ni capturar el control. */
@Composable
internal fun HomeBackdrop(path: String, modifier: Modifier = Modifier) {
    var visiblePath by remember { mutableStateOf("") }
    LaunchedEffect(path) {
        if (path.isNotBlank()) delay(160)
        visiblePath = path
    }
    if (visiblePath.isBlank()) return

    AsyncImage(
        model = Tmdb.backdrop(visiblePath),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                alpha = 0.64f
            }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.horizontalGradient(0f to Color.Transparent, 0.72f to Color.Black),
                    blendMode = BlendMode.DstIn,
                )
                drawRect(
                    Brush.verticalGradient(0f to Color.Black, 0.46f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}

@Composable
internal fun TvHomeHeader(sources: List<SourceRow>) {
    val disconnected = sources.count { !it.connected }
    val sourceStatus = when {
        sources.isEmpty() -> "Sin fuentes"
        disconnected > 0 -> "${disconnected} de ${sources.size} fuentes desconectadas"
        sources.size == 1 -> "1 fuente conectada"
        else -> "${sources.size} fuentes conectadas"
    }
    val simklStatus = when {
        Simkl.syncing -> "Simkl sincronizando…"
        !Simkl.connected -> "Simkl desconectado"
        Simkl.status != null -> "Revisar Simkl"
        Simkl.lastSync > 0 -> "Simkl sincronizado"
        else -> "Simkl conectado"
    }
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Inicio", style = MaterialTheme.typography.displaySmall, color = Fb.Texto)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                sourceStatus,
                color = if (disconnected > 0) Fb.Empezada else Fb.Texto2,
                style = MaterialTheme.typography.labelLarge,
            )
            Text(simklStatus, color = Fb.Texto2, style = MaterialTheme.typography.labelMedium)
        }
    }
}

internal fun remainingTime(watch: WatchRow): String? {
    val remaining = watch.duration - watch.position
    if (remaining <= 0) return null
    if (remaining < 60_000) return "Queda menos de 1 min"
    val minutes = remaining / 60_000
    return if (minutes == 1L) "Queda 1 min" else "Quedan $minutes min"
}

@Composable
internal fun ViewingProgress(watch: WatchRow, modifier: Modifier = Modifier) {
    if (watch.duration <= 0) return
    Box(modifier.height(4.dp).clip(RoundedCornerShape(50)).background(Fb.Linea2)) {
        Box(
            Modifier.fillMaxWidth((watch.position.toDouble() / watch.duration).coerceIn(0.0, 1.0).toFloat())
                .fillMaxHeight().background(Fb.Acento),
        )
    }
}

internal fun LazyListScope.tvHomeShelf(
    shelfKey: String,
    title: String,
    list: List<Any>,
    scroll: LazyListState,
    onBackdrop: (String) -> Unit,
    showProgress: Boolean,
) {
    if (list.isEmpty()) return
    val keys = list.map { item -> "$shelfKey/" + if (item is Movie) item.key else (item as Show).key }
    item(key = "h/$shelfKey") {
        Text(title, style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
    }
    item(key = "r/$shelfKey") {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 16.dp
            val cardWidth = (maxWidth - gap * 2) / 3
            LazyRow(state = scroll, horizontalArrangement = Arrangement.spacedBy(gap)) {
                itemsIndexed(list, key = { index, _ -> keys[index] }) { index, item ->
                    val key = keys[index]
                    val modifier = Modifier.width(cardWidth).keep(key, keys.getOrNull(index + 1), keys.getOrNull(index - 1))
                    when (item) {
                        is Movie -> ContinueCard(
                            item.title, item.backdrop, item.poster, item.watch?.takeIf { showProgress && it.started },
                            if (!item.available) "Fuente desconectada" else item.year.takeUnless { showProgress || it.isBlank() },
                            key, modifier, onBackdrop,
                        ) { Nav.open(Level.MovieL(item.key), key) }
                        is Show -> {
                            val next = item.episodes.filter { it.started }.maxByOrNull { it.watch?.lastPlayed ?: 0 }
                                ?: item.episodes.firstOrNull { !it.watched }
                            val episode = (if (showProgress) next else item.latest)?.let { "T${it.season} · E${it.number}" }
                            val available = if (showProgress && next != null) next.versions.any { it.available }
                                else item.episodes.any { e -> e.versions.any { it.available } }
                            val detail = listOfNotNull(
                                episode,
                                if (!available) "Fuente desconectada" else null,
                            ).joinToString(" · ").ifEmpty { null }
                            ContinueCard(
                                item.title, item.backdrop, item.poster, next?.watch?.takeIf { showProgress && it.started },
                                detail, key, modifier, onBackdrop,
                            ) { Nav.open(Level.ShowL(item.key), key) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(
    title: String,
    backdrop: String,
    poster: String,
    watch: WatchRow?,
    detail: String?,
    key: String,
    modifier: Modifier,
    onBackdrop: (String) -> Unit,
    onOpen: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val focus = rememberFill()
    val art = if (backdrop.isNotBlank()) Tmdb.backdropSmall(backdrop) else Tmdb.poster(poster)
    Box(
        modifier.then(Nav.mark(key)).fillFocus(focus)
            .onFocusChanged { if (it.isFocused) onBackdrop(backdrop) }
            .focusRing(shape)
            .aspectRatio(16f / 9f)
            .clip(shape)
            .background(Fb.Superficie)
            .border(if (focus.focused) 2.dp else 1.dp, if (focus.focused) Fb.AcentoSuave else Fb.Linea2, shape)
            .clickable(onClick = onOpen),
    ) {
        if (art.isNotBlank()) AsyncImage(art, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.15f to Color.Transparent, 1f to Color(0xF2080D18)),
            ),
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val subtitle = listOfNotNull(detail, watch?.let(::remainingTime)).joinToString(" · ")
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = Color(0xFFDBE4F6), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            watch?.let { ViewingProgress(it, Modifier.fillMaxWidth()) }
        }
    }
}
