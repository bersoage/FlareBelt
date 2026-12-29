package app.flarebelt.ui

import app.flarebelt.R
import app.flarebelt.t
import app.flarebelt.tp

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flarebelt.scan.Library
import app.flarebelt.scan.Movie
import app.flarebelt.scan.OtherVideo
import app.flarebelt.scan.Show
import app.flarebelt.scan.Version
import app.flarebelt.scan.cleanTitle
import app.flarebelt.scan.humanSize
import app.flarebelt.scan.badges
import app.flarebelt.tmdb.Tmdb
import app.flarebelt.play.Player
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dia get() = SimpleDateFormat("dd/MM/yyyy", app.flarebelt.Lang.locale())
private val iso = SimpleDateFormat("yyyy-MM-dd", Locale.US)

/** "2026-01-16" → "16/01/2026". */
fun fecha(isoDate: String): String = runCatching { dia.format(iso.parse(isoDate)!!) }.getOrDefault(isoDate)

/** Carátula enfocable: póster, insignia arriba a la derecha y título abajo. */
@Composable
fun Poster(
    title: String, sub: String, poster: String, badge: String?, dim: Boolean, modifier: Modifier, focus: Modifier = Modifier,
    seen: Boolean = false, progress: Float? = null, onClick: () -> Unit,
) {
    Column(modifier) {
        Box(
            focus
                .fillMaxWidth()
                .focusRing(RoundedCornerShape(14.dp), grow = true)
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(10.dp))
                .background(Fb.Superficie)
                .clickable(onClick = onClick),
        ) {
            if (poster.isNotBlank()) {
                AsyncImage(
                    model = Tmdb.poster(poster),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(if (dim) 0.45f else 1f),
                )
            } else {
                Text(
                    title, color = Fb.Texto2, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center).padding(10.dp),
                )
            }
            badge?.let {
                Text(
                    it, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.End,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(Color(0xCC000000), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
            // Beta 90: «Vista» chiquito pegado arriba a la izquierda (la tilde parecía selección); barra en las empezadas.
            if (seen) Text(
                t(R.string.watched_f1), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
                modifier = Modifier.align(Alignment.TopStart).background(Fb.Acento, RoundedCornerShape(bottomEnd = 8.dp)).padding(horizontal = 7.dp, vertical = 2.dp),
            )
            progress?.let { p ->
                Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(5.dp).background(Color(0x99000000))) {
                    Box(Modifier.fillMaxWidth(p.coerceIn(0.03f, 1f)).height(5.dp).background(Fb.Acento))
                }
            }
        }
        Text(title, color = Fb.Texto, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp, start = 3.dp, end = 3.dp))
        Text(sub, color = if (dim) Fb.Empezada else Fb.Texto2, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 3.dp))
    }
}

@Composable
fun MoviePoster(m: Movie, modifier: Modifier, focus: Modifier = Modifier, bare: Boolean = false) {
    // Insignias de la mejor versión ("4K DV 5.1"); si no se analizó todavía, la calidad del nombre.
    val best = m.versions.first()
    val main = (best.tech?.badges()?.filter { it != "Atmos" }?.joinToString(" ")?.ifEmpty { null }) ?: best.quality.ifEmpty { null }
    val badge = when {
        m.versions.size > 1 -> main?.let { "$it +${m.versions.size - 1}" } ?: t(R.string.versions_n, m.versions.size)
        else -> main
    }
    // [bare] (beta 90, Recientes): nada encima del póster, solo título y año abajo.
    Poster(
        m.title, if (m.available) m.year else t(R.string.source_offline), m.poster, if (bare) null else badge, !m.available, modifier, focus.then(Nav.mark(m.key)),
        seen = m.watched && !bare, progress = if (bare) null else m.watch?.takeIf { it.started }?.let { it.percent / 100f },
    ) {
        Nav.open(Level.MovieL(m.key), m.key)
    }
}

@Composable
fun ShowPoster(s: Show, modifier: Modifier, focus: Modifier = Modifier) {
    val ok = s.episodes.any { e -> e.versions.any { it.available } }
    // Con fechas de TMDb: el capítulo más nuevo del disco (beta 21); si no, cuántos hay.
    val sub = when {
        !ok -> t(R.string.source_offline)
        s.latest != null -> s.latest!!.let { t(R.string.last_ep, it.season, it.number, dayLabel(it.airDate)) }
        else -> tp(R.plurals.eps_short, s.episodes.size, s.episodes.size) + s.seasons.joinToString(" ") { t(R.string.s_short, it) }
    }
    val prog = if (s.started) s.watchedCount.toFloat() / s.episodes.size else null
    Poster(s.title, sub, s.poster, null, !ok, modifier, focus.then(Nav.mark(s.key)), seen = s.watched, progress = prog) { Nav.open(Level.ShowL(s.key), s.key) }
}

/** Carátula de una saga (beta 35): la de TMDb, o la de su primera peli; abajo "3 de 4 en el disco". */
@Composable
fun SagaPoster(s: app.flarebelt.scan.Saga, modifier: Modifier) {
    val info = app.flarebelt.scan.SagaRepo.info[s.id]
    val n = s.movies.size
    val sub = if (info != null && info.released >= n) t(R.string.saga_on_disk_of, n, info.released) else tp(R.plurals.movies_n, n, n)
    Poster(
        s.name, sub, info?.poster?.ifBlank { null } ?: s.movies.first().poster, null, false, modifier, Nav.mark(s.key),
        seen = s.watched == n, progress = if (s.watched in 1 until n) s.watched.toFloat() / n else null,
    ) { Nav.open(Level.SagaL(s.id), s.key) }
}

/**
 * Grilla de carátulas dentro de la lista (una fila por ítem: así aguanta bibliotecas grandes).
 * Las filas van por número y cada carátula por su peli: si entra una nueva y todo se corre, el foco sigue a la
 * misma peli (FocusKeep) en vez de irse al menú (beta 21).
 */
fun <T> LazyListScope.posterGrid(list: List<T>, cols: Int, key: (T) -> String, prefix: String = "g", cell: @Composable (T, Modifier) -> Unit) {
    val keys = list.map(key)
    val rows = list.chunked(cols)
    // Beta 61: [prefix] distinto si hay dos grillas en la misma lista (si no, las claves se repiten).
    items(rows.size, key = { "$prefix$it" }) { r ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            rows[r].forEachIndexed { c, item ->
                val i = r * cols + c
                val k = keys[i]
                androidx.compose.runtime.key(k) {
                    cell(item, Modifier.weight(1f).keep(k, keys.getOrNull(i + 1), keys.getOrNull(i - 1), keys.getOrNull(i + cols), keys.getOrNull(i - cols)))
                }
            }
            repeat(cols - rows[r].size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Un video de "Otros videos". */
@Composable
fun OtherRow(o: OtherVideo, me: Modifier = Modifier) {
    val v = o.version
    Card(
        me.then(Nav.mark("o" + v.fingerprint)).fillMaxWidth().focusRing(RoundedCornerShape(21.dp), grow = true)
            .clickable { Nav.open(Level.OtherL(v.fingerprint), "o" + v.fingerprint) },
        focusable = false,
    ) {
        Column {
            Text(cleanTitle(v.fileName), color = Fb.Texto, fontWeight = FontWeight.SemiBold)
            Text(
                listOf(humanSize(v.size), v.sources.joinToString(t(R.string.and_join)), t(R.string.added_prefix) + dia.format(Date(v.addedAt))).joinToString(" · "),
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp),
            )
            // Beta 56: el nombre exacto del archivo y por qué no se reconoció (para verlos todos en una captura).
            Text(v.fileName, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (!o.manual && !o.pending) app.flarebelt.scan.WhyRepo.items[v.fingerprint]?.let {
                Text(it, color = Fb.Empezada, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (o.pending) Text(t(R.string.not_searched_tmdb_short), color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall)
            suggestionOf(o)?.let { Text(t(R.string.is_it_q, it.title), color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall) }
            if (!v.available) Text(t(R.string.source_offline), color = Fb.Empezada, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Index → Por confirmar (beta 37): los «¿Es esta?» sin responder. */
@Composable
fun ConfirmCard(lib: app.flarebelt.scan.Lib) {
    val n = toConfirm(lib).size
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t(R.string.to_confirm), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                if (n == 0) t(R.string.confirm_empty_long)
                else tp(R.plurals.confirm_n, n, n),
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(
                onClick = { Nav.open(Level.ConfirmL, "idx/confirmar") },
                modifier = Nav.mark("idx/confirmar").focusRing(RoundedCornerShape(50)),
            ) { Text(if (n == 0) t(R.string.view) else t(R.string.view_n, n)) }
        }
    }
}

/** Index → Otros videos: cuántos hay y "Ver" abre la lista como un nivel más (beta 29). */
@Composable
fun OthersCard(lib: app.flarebelt.scan.Lib) {
    val n = lib.others.size
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t(R.string.other_videos), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                if (n == 0) t(R.string.others_empty2)
                else tp(R.plurals.others_n, n, n),
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(
                onClick = { Nav.open(Level.OthersL, "idx/otros") },
                modifier = Nav.mark("idx/otros").focusRing(RoundedCornerShape(50)),
            ) { Text(if (n == 0) t(R.string.view) else t(R.string.view_n, n)) }
        }
    }
}

/** Index → Identificación con TMDb. */
/** Simkl (beta 24): conectar con un código, estado de la sincronización y desconectar. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SimklCard(tv: Boolean) {
    val sk = app.flarebelt.simkl.Simkl
    val login = sk.login
    val day = remember { java.text.SimpleDateFormat("d/M HH:mm", app.flarebelt.Lang.locale()) }
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Simkl", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                when {
                    !sk.hasId -> t(R.string.no_simkl_id)
                    login != null -> t(R.string.simkl_browser_code, login.url.removePrefix("https://"))
                    sk.connected -> t(R.string.simkl_connected) +
                        (if (sk.lastSync > 0) t(R.string.last_time, day.format(java.util.Date(sk.lastSync))) else ".")
                    else -> t(R.string.simkl_connect_text)
                },
                color = Fb.Texto2,
            )
            if (login != null) {
                Text(login.code, style = MaterialTheme.typography.displaySmall, color = Fb.Texto, fontWeight = FontWeight.Bold)
                if (tv && login.urlComplete.isNotBlank()) Text(t(R.string.or_open_direct, login.urlComplete.removePrefix("https://")), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
                // Beta 136: abrir, compartir o escanear el link con el código ya puesto.
                SimklLinkExtras(login, tv, "simkl/1")
            }
            sk.status?.let { Text(it, color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall) }
            if (sk.hasId) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Siempre los mismos botones: solo cambia el texto (si no, el foco se escapa al menú).
                OutlinedButton(
                    onClick = {
                        when {
                            login != null -> sk.cancelLogin()
                            sk.connected -> sk.syncNow()
                            else -> sk.startLogin()
                        }
                    },
                    modifier = Modifier.keep("simkl/1").focusRing(RoundedCornerShape(50)),
                ) {
                    Text(
                        when {
                            login != null -> t(R.string.cancel)
                            sk.connected -> if (sk.syncing) t(R.string.syncing) else t(R.string.sync_now)
                            else -> t(R.string.connect_simkl)
                        },
                    )
                }
                if (sk.connected) OutlinedButton(onClick = { sk.disconnect() }, modifier = Modifier.keep("simkl/2", "simkl/1").focusRing(RoundedCornerShape(50))) { Text(t(R.string.disconnect)) }
            }
            if (sk.connected) {
                Text(t(R.string.pull_simkl), color = Fb.Texto2, modifier = Modifier.padding(top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(10 to t(R.string.on_open_10), 30 to t(R.string.every_30), 60 to t(R.string.every_hour), 0 to t(R.string.manual_only)).forEach { (v, label) ->
                        ChoiceButton(label, sk.every == v) { sk.chooseEvery(v) }
                    }
                }
                Text(t(R.string.simkl_push_note), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            }
            Text(t(R.string.simkl_footer), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ExcludedCard(list: List<app.flarebelt.data.ExcludedRow>) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t(R.string.excluded), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                if (list.isEmpty()) t(R.string.excluded_empty)
                else t(R.string.excluded_text),
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            // Beta 60: agrupado por nombre (una serie quitada entera es un solo renglón). Si se vuelve a mostrar el que
            // tenía el foco, el foco pasa al de al lado (beta 21).
            val groups = list.groupBy { it.name.ifBlank { it.fingerprint.take(12) } }.entries.toList()
            groups.forEachIndexed { i, (name, rows) ->
                androidx.compose.runtime.key(name) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(name + if (rows.size > 1) t(R.string.files_suffix, rows.size) else "", color = Fb.Texto, modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { scope.launch { app.flarebelt.scan.Remover.includeAll(rows.map { it.fingerprint }) } },
                            modifier = Modifier.keep("ex/" + name, groups.getOrNull(i + 1)?.let { "ex/" + it.key }, groups.getOrNull(i - 1)?.let { "ex/" + it.key })
                                .focusRing(RoundedCornerShape(50)),
                        ) { Text(t(R.string.show_again)) }
                    }
                }
            }
        }
    }
}

@Composable
fun TmdbCard(lib: app.flarebelt.scan.Lib) {
    val scope = rememberCoroutineScope()
    val busy = Library.tmdbBusy
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.tmdb_matching), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                if (!Tmdb.hasKey) t(R.string.no_tmdb_key_long)
                else t(R.string.lib_summary, lib.movies.size, lib.shows.size, lib.episodeCount, lib.others.size) +
                    if (lib.pending > 0) t(R.string.pending_suffix, lib.pending) else ".",
                color = Fb.Texto2,
            )
            Text(t(R.string.tmdb_fix_hint), color = Fb.Texto2,
                style = MaterialTheme.typography.bodySmall)
            Button(
                // Nunca se desactiva (docs/UI.md): si está ocupado, lo dice.
                onClick = { if (!busy && Tmdb.hasKey) scope.launch { Library.reidentify() } },
                colors = ButtonDefaults.buttonColors(containerColor = Fb.AcentoSuaveFondo, contentColor = Fb.AcentoSuave),
                modifier = Modifier.focusRing(RoundedCornerShape(50)),
            ) { Text(if (busy) t(R.string.matching) else t(R.string.retry_unmatched)) }
            Library.tmdb?.let { Text(it, color = Fb.AcentoSuave) }
        }
    }
}

/** Index → Análisis técnico (video, audio y subtítulos de cada archivo). */
@Composable
fun TechCard() {
    val scope = rememberCoroutineScope()
    val busy = Library.analyzing != null
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.tech_analysis), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                t(R.string.tech_text1) +
                    t(R.string.tech_text2),
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // Un solo botón que cambia de texto (el foco no se pierde).
                Button(
                    onClick = {
                        when {
                            Library.analysisPaused -> Library.resumeAnalysis()
                            busy -> Library.pauseAnalysis()
                            else -> scope.launch { Library.reanalyze() }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Fb.AcentoSuaveFondo, contentColor = Fb.AcentoSuave),
                    modifier = Modifier.focusRing(RoundedCornerShape(50)),
                ) { Text(when { Library.analysisPaused -> t(R.string.resume_analysis); busy -> t(R.string.pause_analysis); else -> t(R.string.reanalyze_all) }) }
            }
            if (Library.analysisPaused) Text(t(R.string.analysis_paused), color = Fb.Empezada)
            Library.analyzing?.let { Text(it, color = Fb.AcentoSuave) }
        }
    }
}

/** Index → Indexación: automática o manual, y cada fuente con Pausar / Seguir / Cancelar (docs/REQUISITOS.md §2). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun IndexCard(sources: List<app.flarebelt.data.SourceRow>) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.indexing), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(t(R.string.check_disk), color = Fb.Texto2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    Library.EVERY_OPEN to t(R.string.on_app_open), 60 to t(R.string.every_1h), 360 to t(R.string.every_6h),
                    1440 to t(R.string.once_day), Library.EVERY_MANUAL to t(R.string.manual_only),
                ).forEachIndexed { i, (v, label) ->
                    val on = Library.every == v
                    val fs = rememberFill()
                    Button(
                        onClick = { Library.chooseEvery(v) },
                        colors = fillColors(fs, on),
                        modifier = Modifier.fillFocus(fs).then(Modifier.keep(if (i == 0) "idx/modo/true" else "idx/modo/$v").focusRing(RoundedCornerShape(50))),
                    ) { Text(if (on) t(R.string.check_label, label) else label) }
                }
            }
            Text(
                when (Library.every) {
                    Library.EVERY_MANUAL -> t(R.string.idx_manual_text)
                    Library.EVERY_OPEN -> t(R.string.idx_open_text)
                    else -> t(R.string.idx_bg_text)
                },
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            val fs = rememberFill()
            Button(
                onClick = { Library.chooseUsb(!Library.usbScan) },
                colors = fillColors(fs, Library.usbScan),
                modifier = Modifier.fillFocus(fs).then(Modifier.keep("idx/usb").focusRing(RoundedCornerShape(50))),
            ) { Text(if (Library.usbScan) t(R.string.usb_check) else t(R.string.usb)) }
            val runs = Library.runs
            if (runs.isNotEmpty()) {
                // Un solo botón que cambia de texto (docs/UI.md: un botón con foco no se desactiva).
                val anyRunning = runs.values.any { it.running }
                OutlinedButton(
                    onClick = { if (anyRunning) Library.pauseAll() else Library.resumeAll() },
                    // Si se va (terminó el escaneo) con el foco encima, el foco pasa a "Automática" (beta 21).
                    modifier = Modifier.keep("idx/todo", "idx/modo/true").focusRing(RoundedCornerShape(50)),
                ) { Text(if (anyRunning) t(R.string.pause_all) else t(R.string.resume_all)) }
            }
            sources.forEach { s ->
                val r = runs[s.id]
                Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(s.name, color = Fb.Texto, fontWeight = FontWeight.SemiBold)
                    Text(
                        r?.detail ?: (if (s.lastScan > 0) t(R.string.up_to_date_scan) + dia.format(Date(s.lastScan)) else t(R.string.not_scanned)),
                        color = if (r?.paused == true) Fb.Empezada else Fb.Texto2, style = MaterialTheme.typography.bodySmall,
                    )
                    if (r != null) {
                        // Cuando termina, estos botones se van: el foco pasa a "Pausar todo" o a "Automática" (beta 21).
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                            OutlinedButton(
                                onClick = { if (r.running) Library.pause(s.id) else Library.resume(s.id) },
                                modifier = Modifier.keep("idx/${s.id}", "idx/todo", "idx/modo/true").focusRing(RoundedCornerShape(50)),
                            ) { Text(if (r.running) t(R.string.pause) else t(R.string.resume_go)) }
                            OutlinedButton(
                                onClick = { Library.cancel(s.id) },
                                modifier = Modifier.keep("idx/${s.id}/cancelar", "idx/${s.id}", "idx/todo", "idx/modo/true").focusRing(RoundedCornerShape(50)),
                            ) { Text(t(R.string.cancel)) }
                        }
                    }
                }
            }
            if (sources.isEmpty()) Text(t(R.string.add_sources_hint), color = Fb.Texto2)
        }
    }
}

/** Al abrir: "Hay una indexación pausada. ¿Seguir?" (pedido de Ber, beta 12). */
@Composable
fun PausedDialog() {
    val list = Library.pausedAsk
    if (list.isEmpty()) return
    val names = Library.runs
    val later = { Library.pausedAsk = emptyList() }
    AlertDialog(
        onDismissRequest = later,
        containerColor = Fb.Superficie,
        title = { Text(if (list.size == 1) t(R.string.one_paused) else t(R.string.n_paused, list.size), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                list.forEach { st -> Text((names[st.sourceId]?.let { it.name + ": " + it.detail.removePrefix(t(R.string.paused_colon)) }) ?: t(R.string.source_n, st.sourceId), color = Fb.Texto2) }
                Text(t(R.string.resume_now_q), color = Fb.Texto, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { list.forEach { Library.resume(it.sourceId) }; later() }, modifier = Modifier.focusRing()) { Text(t(R.string.resume_go)) }
        },
        dismissButton = { TextButton(onClick = later, modifier = Modifier.focusRing()) { Text(t(R.string.later)) } },
    )
}

/** Ajustes → Reproducción: reproductor y umbral de visto (docs/REQUISITOS.md §10). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PlayerCard() {
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.playback), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(t(R.string.player_colon), color = Fb.Texto2)
            val others = remember { Player.players().filter { it.first != Player.JUST } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (listOf("just" to "JustAnotherPlayer", "otro" to t(R.string.ask_every_time)) + others).forEach { (v, label) ->
                    ChoiceButton(label, Player.choice == v) { Player.choose(v) }
                }
            }
            if (Player.choice == "just" && !Player.justInstalled) Text(
                t(R.string.jap_missing),
                color = Fb.Empezada, style = MaterialTheme.typography.bodySmall,
            )
            app.flarebelt.update.JustInstallButton()
            Text(t(R.string.mark_watched_at), color = Fb.Texto2)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(80, 85, 90, 95).forEach { v -> ChoiceButton("$v%", Player.threshold == v) { Player.chooseThreshold(v) } }
            }
            Text(
                t(R.string.left_before_text),
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Ajustes › Subtítulos (beta 61): idiomas que van primero en la ficha. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SubsPrefCard() {
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.subtitles), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(t(R.string.subs_langs_text), color = Fb.Texto2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SubsPref.options.forEach { (code, label) -> ChoiceButton(label, code in SubsPref.langs) { SubsPref.toggle(code) } }
            }
        }
    }
}

/**
 * Beta 68: cuenta de OpenSubtitles (opcional). Sin cuenta: 5 por día; con la tuya: 20 (gratis) o 1000 (VIP).
 * Va en el backup. Al cerrar el teclado, el foco vuelve al renglón que se tocó.
 */
@Composable
fun OpenSubsCard() {
    var edit by remember { mutableStateOf<Input?>(null) }
    val userRow = remember { FocusRequester() }
    val passRow = remember { FocusRequester() }
    var back by remember { mutableStateOf<FocusRequester?>(null) }
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t(R.string.online_subs), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                t(R.string.os_text1) +
                    t(R.string.os_text2),
                color = Fb.Texto2,
            )
            ValueRow(t(R.string.user), app.flarebelt.scan.OpenSubs.user, userRow) {
                back = userRow
                edit = Input(t(R.string.os_user), app.flarebelt.scan.OpenSubs.user, androidx.compose.ui.text.input.KeyboardType.Text, false) { app.flarebelt.scan.OpenSubs.changeUser(it) }
            }
            ValueRow(t(R.string.password), if (app.flarebelt.scan.OpenSubs.hasPassword) "••••••••" else "", passRow) {
                back = passRow
                edit = Input(t(R.string.os_password), "", androidx.compose.ui.text.input.KeyboardType.Password, true) { app.flarebelt.scan.OpenSubs.changePassword(it) }
            }
            app.flarebelt.scan.OpenSubs.status.takeIf { it.isNotBlank() }?.let { Text(it, color = Fb.AcentoSuave) }
        }
    }
    edit?.let { InputDialog(it) { edit = null; back?.let { b -> scope.launch { kotlinx.coroutines.delay(150); runCatching { b.requestFocus() } } } } }
}

/** Botón de opción: siempre el mismo botón, solo cambia el color (así no se pierde el foco). */
@Composable
fun ChoiceButton(label: String, on: Boolean, onClick: () -> Unit) {
    val fs = rememberFill()
    Button(
        onClick = onClick,
        colors = fillColors(fs, on),
        modifier = Modifier.fillFocus(fs).focusRing(RoundedCornerShape(50)),
    ) { Text(if (on) t(R.string.check_label, label) else label) }
}

/** Beta 108 (Ber): desde cuántas estrellas tuyas de Simkl una peli o serie es «Mis favoritos». */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FavPrefCard() {
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.favorites), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(t(R.string.fav_text), color = Fb.Texto2)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (6..10).forEach { n ->
                    val r = app.flarebelt.simkl.Ratings
                    ChoiceButton(if (n == 10) "★ 10" else t(R.string.stars_or_more, n), r.favFrom == n) { r.pickFavFrom(n) }
                }
            }
        }
    }
}

/** Ajustes › Destacado (beta 85): cada cuánto cambia el destacado de cada sección. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun HeroPrefCard() {
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(t(R.string.featured), style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(t(R.string.featured_text), color = Fb.Texto2)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroPref.options.forEach { (s, label) -> ChoiceButton(label, HeroPref.seconds == s) { HeroPref.pick(s) } }
            }
        }
    }
}
