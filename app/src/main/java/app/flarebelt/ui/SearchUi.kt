package app.flarebelt.ui

import app.flarebelt.R
import app.flarebelt.t
import app.flarebelt.tp

import androidx.compose.foundation.background
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flarebelt.scan.Found
import app.flarebelt.scan.Lib
import app.flarebelt.scan.episodeKey
import app.flarebelt.scan.searchLib
import app.flarebelt.tmdb.Tmdb
import coil.compose.AsyncImage

/** Beta 61: lo que se está buscando (queda al ir y volver de una ficha). */
object SearchState {
    var query by mutableStateOf("")
    /** Beta 63: letra elegida en la botonera ("" = ninguna). Escribir la suelta; elegir una letra borra lo escrito. */
    var letter by mutableStateOf("")
}

/** «Todo», «0-9», A..Z con la Ñ. */
private val LETTERS = listOf(ALL, "0-9") + ('A'..'N').map { it.toString() } + "Ñ" + ('O'..'Z').map { it.toString() }

/**
 * Buscar (beta 61): un renglón «Buscar» que con OK abre el teclado (en la tele es lo único que anda bien con el
 * teclado en pantalla, igual que en Fuentes), y los resultados del disco: pelis y series, capítulos y otros videos.
 * El renglón está siempre: el foco arranca ahí y vuelve ahí si los resultados cambian.
 */
fun LazyListScope.searchItems(lib: Lib, compact: Boolean, first: Modifier) {
    item(key = "buscar") { SearchBox(first) }
    item(key = "letras") { LetterBar() }
    val letter = SearchState.letter
    if (letter.isNotEmpty()) {
        val list = app.flarebelt.scan.byLetter(lib, letter)
        val nm = list.count { it is app.flarebelt.scan.Movie }
        item(key = "cuenta") {
            Text((if (letter == "0-9") t(R.string.start_with_number) else t(R.string.start_with_x, letter)) + t(R.string.movies_and_shows_suffix, nm, list.size - nm), color = Fb.Texto2)
        }
        if (list.isEmpty()) item(key = "nada") { Text(t(R.string.nothing_letter), color = Fb.Texto2) }
        else posterGrid(list, if (compact) 3 else 6, { "sl/" + if (it is app.flarebelt.scan.Movie) it.key else (it as app.flarebelt.scan.Show).key }, "gl") { x, m ->
            when (x) { is app.flarebelt.scan.Movie -> MoviePoster(x, m); is app.flarebelt.scan.Show -> ShowPoster(x, m) }
        }
        return
    }
    val q = SearchState.query
    if (q.isBlank()) {
        item(key = "ayuda") {
            Text(t(R.string.search_text1) +
                t(R.string.search_text2), color = Fb.Texto2)
        }
        return
    }
    val found = searchLib(lib, q)
    if (found.isEmpty()) { item(key = "nada") { Text(t(R.string.nothing_with_q, q), color = Fb.Texto2) }; return }
    val titles = found.mapNotNull { when (it) { is Found.AMovie -> it.movie; is Found.AShow -> it.show; else -> null } }
    val eps = found.filterIsInstance<Found.AnEpisode>()
    val others = found.filterIsInstance<Found.AnOther>()
    item(key = "cuenta") {
        Text(listOfNotNull(
            if (titles.isNotEmpty()) t(R.string.movies_and_shows_n, titles.size) else null,
            if (eps.isNotEmpty()) tp(R.plurals.episodes_n, eps.size, eps.size) else null,
            if (others.isNotEmpty()) tp(R.plurals.other_videos_n, others.size, others.size) else null,
        ).joinToString(" · "), color = Fb.Texto2)
    }
    val cols = if (compact) 3 else 6
    if (titles.isNotEmpty()) posterGrid(titles, cols, { "s/" + if (it is app.flarebelt.scan.Movie) it.key else (it as app.flarebelt.scan.Show).key }, "gb") { x, m ->
        when (x) { is app.flarebelt.scan.Movie -> MoviePoster(x, m); is app.flarebelt.scan.Show -> ShowPoster(x, m) }
    }
    if (eps.isNotEmpty()) {
        item(key = "hc") { Header(t(R.string.episodes)) }
        eps.forEachIndexed { i, f ->
            val k = "se/" + f.episode.key
            item(key = k) {
                val near = eps.getOrNull(i + 1)?.let { "se/" + it.episode.key }
                EpisodeHit(f, Modifier.keep(k, near, eps.getOrNull(i - 1)?.let { "se/" + it.episode.key }, "buscar"))
            }
        }
    }
    if (others.isNotEmpty()) {
        item(key = "ho") { Header(t(R.string.other_videos)) }
        others.forEach { f -> item(key = "so/" + f.other.version.fingerprint) { OtherRow(f.other) } }
    }
}

@Composable
private fun SearchBox(first: Modifier) {
    var edit by remember { mutableStateOf<Input?>(null) }
    var closed by remember { mutableStateOf(0) }
    val me = remember { androidx.compose.ui.focus.FocusRequester() }
    // Beta 63: con forma de buscador (lupa, texto de ejemplo y micrófono). OK abre el teclado de la tele.
    Row(
        first.keep("buscar").focusRequester(me).fillMaxWidth().focusRing(RoundedCornerShape(50))
            .clip(RoundedCornerShape(50)).background(Fb.Superficie)
            .border(1.dp, Fb.Linea2, RoundedCornerShape(50))
            .clickable { edit = Input(t(R.string.search_library), SearchState.query, KeyboardType.Text, false) { SearchState.query = it; if (it.isNotBlank()) SearchState.letter = "" } }
            .padding(horizontal = 22.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Search, null, tint = Fb.AcentoSuave)
        Text(
            SearchState.query.ifBlank { t(R.string.search_placeholder) },
            color = if (SearchState.query.isBlank()) Fb.Texto2 else Fb.Texto,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Outlined.Mic, null, tint = Fb.AcentoSuave)
    }
    edit?.let { InputDialog(it) { edit = null; closed++ } }
    // Beta 62: al cerrar la ventanita (con OK del teclado o con «Aceptar»), el foco vuelve al renglón de buscar.
    androidx.compose.runtime.LaunchedEffect(closed) {
        if (closed == 0) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }; androidx.compose.runtime.withFrameNanos { }
        runCatching { me.requestFocus() }
    }
}

/** Beta 124: marca del botón «Todo» (su texto depende del idioma). */
private const val ALL = "*"

/** Botonera «Todo, 0-9, A..Z». Siempre los mismos botones (solo cambia el color): el foco no se va. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LetterBar() {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LETTERS.forEachIndexed { i, l ->
            val on = if (l == ALL) SearchState.letter.isEmpty() && SearchState.query.isBlank() else SearchState.letter == l
            val fs = rememberFill()
            androidx.compose.material3.Button(
                onClick = { SearchState.query = ""; SearchState.letter = if (l == ALL) "" else l },
                colors = fillColors(fs, on),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = if (l.length > 1) 14.dp else 0.dp, vertical = 0.dp),
                modifier = Modifier.fillFocus(fs).then(Modifier.keep("l/$l", LETTERS.getOrNull(i + 1)?.let { "l/$it" }, LETTERS.getOrNull(i - 1)?.let { "l/$it" })
                    .then(if (l.length > 1) Modifier else Modifier.width(44.dp)).focusRing(RoundedCornerShape(50))),
            ) { Text(if (l == ALL) t(R.string.all) else l) }
        }
    }
}

/** Un capítulo encontrado: imagen, serie, temporada y número, y su nombre. */
@Composable
private fun EpisodeHit(f: Found.AnEpisode, me: Modifier) {
    val e = f.episode
    val key = e.key.ifEmpty { episodeKey(f.show.key, e.season, e.number) }
    Row(
        me.then(Nav.mark(key)).fillMaxWidth().focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(12.dp)).background(Fb.Superficie)
            .clickable { Nav.open(Level.EpisodeL(f.show.key, e.season, e.number), key) }.padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(128.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Fb.Fondo)) {
            val img = e.still.ifBlank { f.show.poster }
            if (img.isNotBlank()) AsyncImage(Tmdb.poster(img, 300), null, contentScale = if (e.still.isNotBlank()) ContentScale.Crop else ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f)) {
            Text(t(R.string.show_se, f.show.title, e.season, e.number), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            Text(e.name, color = Fb.Texto, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
