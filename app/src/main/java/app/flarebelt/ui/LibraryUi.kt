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

private val dia = SimpleDateFormat("dd/MM/yyyy", Locale("es"))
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
                "Vista", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.3.sp,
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
        m.versions.size > 1 -> main?.let { "$it +${m.versions.size - 1}" } ?: "${m.versions.size} versiones"
        else -> main
    }
    // [bare] (beta 90, Recientes): nada encima del póster, solo título y año abajo.
    Poster(
        m.title, if (m.available) m.year else "Fuente desconectada", m.poster, if (bare) null else badge, !m.available, modifier, focus.then(Nav.mark(m.key)),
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
        !ok -> "Fuente desconectada"
        s.latest != null -> s.latest!!.let { "Último: T${it.season} E${it.number} · ${dayLabel(it.airDate)}" }
        else -> "${s.episodes.size} cap. · " + s.seasons.joinToString(" ") { "T$it" }
    }
    val prog = if (s.started) s.watchedCount.toFloat() / s.episodes.size else null
    Poster(s.title, sub, s.poster, null, !ok, modifier, focus.then(Nav.mark(s.key)), seen = s.watched, progress = prog) { Nav.open(Level.ShowL(s.key), s.key) }
}

/** Carátula de una saga (beta 35): la de TMDb, o la de su primera peli; abajo "3 de 4 en el disco". */
@Composable
fun SagaPoster(s: app.flarebelt.scan.Saga, modifier: Modifier) {
    val info = app.flarebelt.scan.SagaRepo.info[s.id]
    val n = s.movies.size
    val sub = if (info != null && info.released >= n) "$n de ${info.released} en el disco" else "$n pelis"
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
                listOf(humanSize(v.size), v.sources.joinToString(" y "), "agregado " + dia.format(Date(v.addedAt))).joinToString(" · "),
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp),
            )
            // Beta 56: el nombre exacto del archivo y por qué no se reconoció (para verlos todos en una captura).
            Text(v.fileName, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (!o.manual && !o.pending) app.flarebelt.scan.WhyRepo.items[v.fingerprint]?.let {
                Text(it, color = Fb.Empezada, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (o.pending) Text("Todavía sin buscar en TMDb", color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall)
            suggestionOf(o)?.let { Text("¿Es ${it.title}?", color = Fb.AcentoSuave, style = MaterialTheme.typography.bodySmall) }
            if (!v.available) Text("Fuente desconectada", color = Fb.Empezada, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** Index → Por confirmar (beta 37): los «¿Es esta?» sin responder. */
@Composable
fun ConfirmCard(lib: app.flarebelt.scan.Lib) {
    val n = toConfirm(lib).size
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Por confirmar", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                if (n == 0) "Nada por ahora. Si TMDb no reconoce un video pero encuentra algo parecido («Piter Acending» → Jupiter Ascending), te lo pregunta acá."
                else "$n videos con un «¿Es esta?» de TMDb. Respondé Sí y pasan a Pelis o Series; No y no se pregunta más.",
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(
                onClick = { Nav.open(Level.ConfirmL, "idx/confirmar") },
                modifier = Nav.mark("idx/confirmar").focusRing(RoundedCornerShape(50)),
            ) { Text(if (n == 0) "Ver" else "Ver ($n)") }
        }
    }
}

/** Index → Otros videos: cuántos hay y "Ver" abre la lista como un nivel más (beta 29). */
@Composable
fun OthersCard(lib: app.flarebelt.scan.Lib) {
    val n = lib.others.size
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Otros videos", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                if (n == 0) "Nada por acá. Lo que TMDb no reconoce, o lo que marques como «No es peli ni serie», aparece acá."
                else "$n videos que no son pelis ni series. Desde cada uno lo podés buscar en TMDb y pasarlo a Peli o Serie.",
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(
                onClick = { Nav.open(Level.OthersL, "idx/otros") },
                modifier = Nav.mark("idx/otros").focusRing(RoundedCornerShape(50)),
            ) { Text(if (n == 0) "Ver" else "Ver ($n)") }
        }
    }
}

/** Index → Identificación con TMDb. */
/** Simkl (beta 24): conectar con un código, estado de la sincronización y desconectar. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SimklCard() {
    val sk = app.flarebelt.simkl.Simkl
    val login = sk.login
    val day = remember { java.text.SimpleDateFormat("d/M HH:mm", Locale("es")) }
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Simkl", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                when {
                    !sk.hasId -> "Esta compilación todavía no tiene el client_id de Simkl."
                    login != null -> "Desde un navegador, entrá a ${login.url.removePrefix("https://")} y poné este código:"
                    sk.connected -> "Conectado. Lo visto se sincroniza en las dos direcciones" +
                        (if (sk.lastSync > 0) " · última vez ${day.format(java.util.Date(sk.lastSync))}." else ".")
                    else -> "Conectá tu cuenta para sincronizar lo visto en las dos direcciones y retomar desde otro lado."
                },
                color = Fb.Texto2,
            )
            if (login != null) {
                Text(login.code, style = MaterialTheme.typography.displaySmall, color = Fb.Texto, fontWeight = FontWeight.Bold)
                if (login.urlComplete.isNotBlank()) Text("O abrí directo: ${login.urlComplete.removePrefix("https://")}", color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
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
                            login != null -> "Cancelar"
                            sk.connected -> if (sk.syncing) "Sincronizando…" else "Sincronizar ahora"
                            else -> "Conectar con Simkl"
                        },
                    )
                }
                if (sk.connected) OutlinedButton(onClick = { sk.disconnect() }, modifier = Modifier.keep("simkl/2", "simkl/1").focusRing(RoundedCornerShape(50))) { Text("Desconectar") }
            }
            if (sk.connected) {
                Text("Traer cambios de Simkl:", color = Fb.Texto2, modifier = Modifier.padding(top = 4.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(10 to "Al entrar y cada 10 min", 30 to "Cada 30 min", 60 to "Cada hora", 0 to "Solo a mano").forEach { (v, label) ->
                        ChoiceButton(label, sk.every == v) { sk.chooseEvery(v) }
                    }
                }
                Text("Lo que marcás en FlareBelt se sube a Simkl al toque, elijas lo que elijas.", color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            }
            Text("Lo visto, con Simkl · simkl.com", color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ExcludedCard(list: List<app.flarebelt.data.ExcludedRow>) {
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Excluidos", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                if (list.isEmpty()) "Nada quitado. Lo que quites de la biblioteca (sin borrar el archivo) aparece acá para volver a mostrarlo."
                else "Quitados de la biblioteca: el archivo sigue en el disco. «Volver a mostrar» lo devuelve.",
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            // Beta 60: agrupado por nombre (una serie quitada entera es un solo renglón). Si se vuelve a mostrar el que
            // tenía el foco, el foco pasa al de al lado (beta 21).
            val groups = list.groupBy { it.name.ifBlank { it.fingerprint.take(12) } }.entries.toList()
            groups.forEachIndexed { i, (name, rows) ->
                androidx.compose.runtime.key(name) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(name + if (rows.size > 1) " · ${rows.size} archivos" else "", color = Fb.Texto, modifier = Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { scope.launch { app.flarebelt.scan.Remover.includeAll(rows.map { it.fingerprint }) } },
                            modifier = Modifier.keep("ex/" + name, groups.getOrNull(i + 1)?.let { "ex/" + it.key }, groups.getOrNull(i - 1)?.let { "ex/" + it.key })
                                .focusRing(RoundedCornerShape(50)),
                        ) { Text("Volver a mostrar") }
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
            Text("Identificación con TMDb", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                if (!Tmdb.hasKey) "Esta compilación no tiene clave de TMDb: no se puede identificar nada."
                else "${lib.movies.size} pelis, ${lib.shows.size} series (${lib.episodeCount} capítulos) y ${lib.others.size} otros videos" +
                    if (lib.pending > 0) ", ${lib.pending} todavía sin buscar." else ".",
                color = Fb.Texto2,
            )
            Text("Lo que TMDb no reconoce queda en «Otros videos». Para corregir: abrí la peli o el video y «Buscar en TMDb».", color = Fb.Texto2,
                style = MaterialTheme.typography.bodySmall)
            Button(
                // Nunca se desactiva (docs/UI.md): si está ocupado, lo dice.
                onClick = { if (!busy && Tmdb.hasKey) scope.launch { Library.reidentify() } },
                colors = ButtonDefaults.buttonColors(containerColor = Fb.AcentoSuaveFondo, contentColor = Fb.AcentoSuave),
                modifier = Modifier.focusRing(RoundedCornerShape(50)),
            ) { Text(if (busy) "Identificando…" else "Volver a buscar los no reconocidos") }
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
            Text("Análisis técnico", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                "FlareBelt lee el encabezado de cada archivo (no el video entero): resolución, HDR10, HLG, Dolby Vision con su perfil, " +
                    "códec y bits, audio por pista (idioma, canales, Atmos) y subtítulos internos. Se hace una sola vez por archivo.",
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
                ) { Text(when { Library.analysisPaused -> "Seguir analizando"; busy -> "Pausar análisis"; else -> "Volver a analizar todo" }) }
            }
            if (Library.analysisPaused) Text("Análisis en pausa.", color = Fb.Empezada)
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
            Text("Indexación", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text("Revisar el disco (videos nuevos y borrados):", color = Fb.Texto2)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    Library.EVERY_OPEN to "Al abrir la app", 60 to "Cada 1 hora", 360 to "Cada 6 horas",
                    1440 to "Una vez por día", Library.EVERY_MANUAL to "Solo a mano",
                ).forEachIndexed { i, (v, label) ->
                    val on = Library.every == v
                    val fs = rememberFill()
                    Button(
                        onClick = { Library.chooseEvery(v) },
                        colors = fillColors(fs, on),
                        modifier = Modifier.fillFocus(fs).then(Modifier.keep(if (i == 0) "idx/modo/true" else "idx/modo/$v").focusRing(RoundedCornerShape(50))),
                    ) { Text(if (on) "✓ $label" else label) }
                }
            }
            Text(
                when (Library.every) {
                    Library.EVERY_MANUAL -> "Solo cuando tocás «Escanear ahora». Lo que quedó a medias sigue solo igual."
                    Library.EVERY_OPEN -> "Cada vez que abrís FlareBelt (como mucho cada 10 minutos). Con la app cerrada, no."
                    else -> "También con la app cerrada. Al abrirla, solo si ya pasó ese tiempo desde la última vez."
                },
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            val fs = rememberFill()
            Button(
                onClick = { Library.chooseUsb(!Library.usbScan) },
                colors = fillColors(fs, Library.usbScan),
                modifier = Modifier.fillFocus(fs).then(Modifier.keep("idx/usb").focusRing(RoundedCornerShape(50))),
            ) { Text(if (Library.usbScan) "✓ Al enchufar un USB" else "Al enchufar un USB") }
            val runs = Library.runs
            if (runs.isNotEmpty()) {
                // Un solo botón que cambia de texto (docs/UI.md: un botón con foco no se desactiva).
                val anyRunning = runs.values.any { it.running }
                OutlinedButton(
                    onClick = { if (anyRunning) Library.pauseAll() else Library.resumeAll() },
                    // Si se va (terminó el escaneo) con el foco encima, el foco pasa a "Automática" (beta 21).
                    modifier = Modifier.keep("idx/todo", "idx/modo/true").focusRing(RoundedCornerShape(50)),
                ) { Text(if (anyRunning) "Pausar todo" else "Seguir todo") }
            }
            sources.forEach { s ->
                val r = runs[s.id]
                Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    Text(s.name, color = Fb.Texto, fontWeight = FontWeight.SemiBold)
                    Text(
                        r?.detail ?: (if (s.lastScan > 0) "Al día · último escaneo " + dia.format(Date(s.lastScan)) else "Sin escanear todavía"),
                        color = if (r?.paused == true) Fb.Empezada else Fb.Texto2, style = MaterialTheme.typography.bodySmall,
                    )
                    if (r != null) {
                        // Cuando termina, estos botones se van: el foco pasa a "Pausar todo" o a "Automática" (beta 21).
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                            OutlinedButton(
                                onClick = { if (r.running) Library.pause(s.id) else Library.resume(s.id) },
                                modifier = Modifier.keep("idx/${s.id}", "idx/todo", "idx/modo/true").focusRing(RoundedCornerShape(50)),
                            ) { Text(if (r.running) "Pausar" else "Seguir") }
                            OutlinedButton(
                                onClick = { Library.cancel(s.id) },
                                modifier = Modifier.keep("idx/${s.id}/cancelar", "idx/${s.id}", "idx/todo", "idx/modo/true").focusRing(RoundedCornerShape(50)),
                            ) { Text("Cancelar") }
                        }
                    }
                }
            }
            if (sources.isEmpty()) Text("Agregá fuentes en «Fuentes de video».", color = Fb.Texto2)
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
        title = { Text(if (list.size == 1) "Hay una indexación pausada" else "Hay ${list.size} indexaciones pausadas", style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                list.forEach { st -> Text((names[st.sourceId]?.let { it.name + ": " + it.detail.removePrefix("Pausada: ") }) ?: "Fuente ${st.sourceId}", color = Fb.Texto2) }
                Text("¿Seguir ahora desde donde quedó?", color = Fb.Texto, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = { list.forEach { Library.resume(it.sourceId) }; later() }, modifier = Modifier.focusRing()) { Text("Seguir") }
        },
        dismissButton = { TextButton(onClick = later, modifier = Modifier.focusRing()) { Text("Más tarde") } },
    )
}

/** Ajustes → Reproducción: reproductor y umbral de visto (docs/REQUISITOS.md §10). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun PlayerCard() {
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Reproducción", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text("Reproductor:", color = Fb.Texto2)
            val others = remember { Player.players().filter { it.first != Player.JUST } }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (listOf("just" to "JustAnotherPlayer", "otro" to "Preguntar cada vez") + others).forEach { (v, label) ->
                    ChoiceButton(label, Player.choice == v) { Player.choose(v) }
                }
            }
            if (Player.choice == "just" && !Player.justInstalled) Text(
                "JustAnotherPlayer no está instalado: mientras tanto FlareBelt pregunta con cuál abrir.",
                color = Fb.Empezada, style = MaterialTheme.typography.bodySmall,
            )
            app.flarebelt.update.JustInstallButton()
            Text("Se marca como vista al llegar a:", color = Fb.Texto2)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(80, 85, 90, 95).forEach { v -> ChoiceButton("$v%", Player.threshold == v) { Player.chooseThreshold(v) } }
            }
            Text(
                "Si la dejás antes, queda «Empezada» y la próxima vez retoma donde quedó.",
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
            Text("Subtítulos", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text("Idiomas que van primero en la ficha (el resto queda plegado en «+N idiomas más»):", color = Fb.Texto2)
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
            Text("Subtítulos online", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text(
                "De OpenSubtitles.com. Sin cuenta se pueden bajar 5 por día; con tu cuenta (gratis en opensubtitles.com), 20. " +
                    "Se guardan al lado del video y, si esa carpeta no deja escribir, en Documentos/FlareBelt/Subtitulos.",
                color = Fb.Texto2,
            )
            ValueRow("Usuario", app.flarebelt.scan.OpenSubs.user, userRow) {
                back = userRow
                edit = Input("Usuario de OpenSubtitles", app.flarebelt.scan.OpenSubs.user, androidx.compose.ui.text.input.KeyboardType.Text, false) { app.flarebelt.scan.OpenSubs.changeUser(it) }
            }
            ValueRow("Contraseña", if (app.flarebelt.scan.OpenSubs.hasPassword) "••••••••" else "", passRow) {
                back = passRow
                edit = Input("Contraseña de OpenSubtitles", "", androidx.compose.ui.text.input.KeyboardType.Password, true) { app.flarebelt.scan.OpenSubs.changePassword(it) }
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
    ) { Text(if (on) "✓ $label" else label) }
}

/** Beta 108 (Ber): desde cuántas estrellas tuyas de Simkl una peli o serie es «Mis favoritos». */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun FavPrefCard() {
    Card(Modifier.fillMaxWidth(), focusable = false) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Mis favoritos", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text("Desde cuántas estrellas (tu puntaje en Simkl) una peli o serie va a «Mis favoritos».", color = Fb.Texto2)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (6..10).forEach { n ->
                    val r = app.flarebelt.simkl.Ratings
                    ChoiceButton(if (n == 10) "★ 10" else "★ $n o más", r.favFrom == n) { r.pickFavFrom(n) }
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
            Text("Destacado", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text("Cada cuánto pasa a otro el cartel grande de arriba de cada sección.", color = Fb.Texto2)
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HeroPref.options.forEach { (s, label) -> ChoiceButton(label, HeroPref.seconds == s) { HeroPref.pick(s) } }
            }
        }
    }
}
