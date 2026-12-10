package app.flarebelt.ui

import androidx.compose.foundation.background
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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flarebelt.scan.Lib
import app.flarebelt.scan.SoonRepo
import app.flarebelt.scan.Upcoming
import app.flarebelt.scan.countdown
import app.flarebelt.scan.soonGroup
import app.flarebelt.scan.soonLine
import app.flarebelt.scan.soonList
import app.flarebelt.simkl.Simkl
import app.flarebelt.tmdb.Tmdb
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

/** La hora de ahora, que se renueva cada minuto (para la cuenta regresiva). */
@Composable
private fun nowEveryMinute(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) { delay(60_000); value = System.currentTimeMillis() }
    }
    return now
}

/** Pantalla «Próximamente» (beta 32): como el "Next" de Simkl, con Hoy / Esta semana / Más adelante. */
fun LazyListScope.soonItems(lib: Lib, first: Modifier) {
    item(key = "soon/top") { SoonTop(first) }
    val zone = ZoneId.systemDefault()
    val now = System.currentTimeMillis()
    val list = soonList(SoonRepo.items, now, zone)
    if (list.isEmpty()) {
        item(key = "soon/vacio") {
            Card(Modifier.fillMaxWidth(), focusable = false) {
                Column {
                    Text(if (SoonRepo.loading) "Buscando…" else "Nada por ahora", style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
                    Text(
                        "Acá aparecen los próximos capítulos de las series que estás viendo en Simkl y de las que tengan «Próximamente» prendido en su ficha.",
                        color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        return
    }
    val names = listOf("Hoy", "Esta semana", "Más adelante")
    list.groupBy { soonGroup(it, now, zone) }.toSortedMap().forEach { (g, items) ->
        item(key = "soon/g$g") {
            Text(names[g], style = MaterialTheme.typography.titleLarge, color = Fb.Texto, modifier = Modifier.padding(top = 8.dp))
        }
        items.forEachIndexed { i, u ->
            item(key = "soon/${u.tmdbId}") {
                val k = "soon/${u.tmdbId}"
                Box(Modifier.keep(k, items.getOrNull(i + 1)?.let { "soon/${it.tmdbId}" }, items.getOrNull(i - 1)?.let { "soon/${it.tmdbId}" })) {
                    SoonRow(u, lib, zone)
                }
            }
        }
    }
}

@Composable
private fun SoonTop(first: Modifier) {
    val scope = rememberCoroutineScope()
    // Al entrar: se pone al día si pasaron más de 3 horas (lo guardado se ve al toque).
    LaunchedEffect(Unit) { SoonRepo.refresh() }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            // Siempre el mismo botón: solo cambia el texto.
            OutlinedButton(
                onClick = { if (!SoonRepo.loading) scope.launch { SoonRepo.refresh(force = true) } },
                modifier = first.then(Modifier.keep("soon/actualizar")).focusRing(RoundedCornerShape(50)),
            ) { Text(if (SoonRepo.loading) "Actualizando…" else "Actualizar") }
            Text(
                if (Simkl.connected) "Las series que estás viendo en Simkl y las que tienen «Próximamente» prendido."
                else "Las series con «Próximamente» prendido. Conectá Simkl para sumar las que estás viendo ahí.",
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
        }
        SoonRepo.error?.let { Text(it, color = Fb.Empezada, style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun SoonRow(u: Upcoming, lib: Lib, zone: ZoneId) {
    val now = nowEveryMinute()
    val show = lib.shows.firstOrNull { it.tmdbId == u.tmdbId }
    val (big, unit) = countdown(u, now, zone)
    val soon = unit == "horas" || unit == "hora" || unit.startsWith("minuto") || big == "Hoy"
    Row(
        Nav.mark("soon/${u.tmdbId}").fillMaxWidth().focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(12.dp))
            // Beta 121 (Ber): translúcida con borde de vidrio, como las tarjetas del resto de la app.
            .background(Fb.Superficie.copy(alpha = 0.86f)).border(1.dp, glassEdge, RoundedCornerShape(12.dp))
            .clickable { show?.let { Nav.open(Level.ShowL(it.key), "soon/${u.tmdbId}") } }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.width(64.dp).aspectRatio(2f / 3f).clip(RoundedCornerShape(8.dp)).background(Fb.Linea)) {
            if (u.poster.isNotBlank()) AsyncImage(Tmdb.poster(u.poster, 185), u.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(u.title, color = Fb.Texto, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(soonLine(u, now, zone), color = Fb.Texto2)
            val extra = listOfNotNull(u.name.ifBlank { null }, if (show == null) "No está en el disco" else null).joinToString(" · ")
            if (extra.isNotEmpty()) Text(extra, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(86.dp)) {
            Text(big, color = if (soon) Fb.Acento else Fb.Texto2, fontSize = 30.sp, fontWeight = FontWeight.Bold)
            if (unit.isNotEmpty()) Text(unit, color = if (soon) Fb.Acento else Fb.Texto2, style = MaterialTheme.typography.bodySmall)
        }
    }
}
