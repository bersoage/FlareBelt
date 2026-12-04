package app.flarebelt.ui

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flarebelt.R
import app.flarebelt.update.UpdateState
import app.flarebelt.update.Updater
import kotlinx.coroutines.launch

/** Secciones del menú (docs/UI.md). */
enum class Section(val label: String, val icon: ImageVector, val soon: String) {
    INICIO("Inicio", Icons.Outlined.Home, "«Seguir viendo» y «Recién agregadas» aparecen cuando FlareBelt tenga fuentes para leer."),
    PELIS("Pelis", Icons.Outlined.Movie, "Tus pelis del disco, ordenadas por fecha de estreno exacta, con filtros e insignias técnicas."),
    SERIES("Series", Icons.Outlined.Tv, "Temporadas y capítulos que tenés en el disco, con marcar en bloque («Al día», «Temporada vista», «Hasta acá»)."),
    EMPEZADAS("Empezadas", Icons.Outlined.History, "Todo lo que dejaste a medias, para retomar donde quedaste."),
    AGENDA("Agenda", Icons.Outlined.CalendarMonth, "Los próximos capítulos de las series que agendes: hoy, esta semana y más adelante."),
    BUSCAR("Buscar", Icons.Outlined.Search, "Buscar en tu biblioteca."),
    AJUSTES("Ajustes", Icons.Outlined.Settings, ""),
}

/** El orden de trabajo (CLAUDE.md), para que se vea qué viene. */
private val roadmap = listOf(
    "Esqueleto, firma, número de beta y actualizador desde GitHub",
    "Fuentes (TV, USB y carpeta de la PC por SMB) y escaneo con huella",
    "Identificación con TMDb y corrección manual",
    "Pantallas de TV: Inicio, Pelis, Series, fichas, orden y filtros",
    "Reproducción con JustAnotherPlayer y umbral de visto",
    "Simkl: login con código, sincronización y scrobble",
    "Análisis técnico (HDR, Dolby Vision, audio, subtítulos) e insignias",
    "Series: marcar en bloque y agenda de próximos",
    "Backup y restauración (local y en red)",
    "Interfaz para teléfono",
)

@Composable
fun Logo(size: Int = 34) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(color = Fb.Texto)) { append("FLARE") }
            withStyle(SpanStyle(color = Fb.Acento)) { append("BELT") }
        },
        fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = size.sp, letterSpacing = 0.5.sp,
    )
}

/** Tarjeta. Con [focusable] la toma el control remoto (borde azul y leve agrandado, docs/UI.md). */
@Composable
fun Card(modifier: Modifier = Modifier, focusable: Boolean = true, content: @Composable () -> Unit) {
    Box(
        modifier
            .then(if (focusable) Modifier.focusRing(RoundedCornerShape(21.dp), grow = true).focusable() else Modifier)
            .background(Fb.Superficie, RoundedCornerShape(18.dp))
            .border(1.dp, Fb.Linea, RoundedCornerShape(18.dp))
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

/** Contenido de cada sección. En esta beta casi todo es "Próximamente", salvo Ajustes. */
@Composable
fun SectionContent(section: Section, update: UpdateState, compact: Boolean, first: Modifier = Modifier) {
    when (section) {
        Section.AJUSTES -> SettingsContent(update, compact, first)
        Section.INICIO -> Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Card(first.fillMaxWidth()) {
                Column {
                    Text("¡Bienvenido a FlareBelt!", style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
                    Text(
                        "Tu biblioteca de pelis y series para la tele. Esta es la beta ${Updater.installed.takeIf { it > 0 } ?: "de desarrollo"}: " +
                            "por ahora es el esqueleto, que ya se actualiza solo desde GitHub.",
                        color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            Card(Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Lo que viene", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
                    roadmap.forEachIndexed { i, s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(26.dp).background(if (i == 0) Fb.Acento else Fb.AcentoSuaveFondo, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { Text("${i + 1}", color = if (i == 0) Color.White else Fb.AcentoSuave, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                            Spacer(Modifier.width(12.dp))
                            Text(s + if (i == 0) "  ✓" else "", color = if (i == 0) Fb.Texto else Fb.Texto2)
                        }
                    }
                }
            }
        }
        else -> Card(first.fillMaxWidth()) {
            Column {
                Text("Próximamente", style = MaterialTheme.typography.headlineMedium, color = Fb.Texto)
                Text(section.soon, color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun SettingsContent(update: UpdateState, compact: Boolean, first: Modifier) {
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        // Esta tarjeta no toma el foco: lo toma su botón.
        Card(Modifier.fillMaxWidth(), focusable = false) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Actualizaciones", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
                Text(
                    if (Updater.installed > 0) "Versión instalada: beta ${Updater.installed}" else "Versión de desarrollo",
                    color = Fb.Texto2,
                )
                Button(
                    onClick = { scope.launch { update.checkNow() } },
                    enabled = !update.checking,
                    colors = ButtonDefaults.buttonColors(containerColor = Fb.Acento, contentColor = Color.White),
                    modifier = first.focusRing(RoundedCornerShape(50)),
                ) { Text(if (update.checking) "Buscando…" else "Buscar actualizaciones") }
                update.message?.let { Text(it, color = Fb.Texto2) }
            }
        }
        AboutCard(if (compact) 96.dp else 150.dp)
        Card(Modifier.fillMaxWidth()) {
            Column {
                Text("Próximamente en Ajustes", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
                Text(
                    "Fuentes de video, cuenta de Simkl, reproductor (recomendado: JustAnotherPlayer), umbral de visto, " +
                        "carpeta de datos y backup.",
                    color = Fb.Texto2, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }
}

/** Acerca de: texto a la izquierda y el ícono grande a la derecha, con la firma. */
@Composable
private fun AboutCard(logo: Dp) {
    Card(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Acerca de", style = MaterialTheme.typography.titleMedium, color = Fb.Acento)
                Logo(30)
                Text("Your cinematic universe: movies · series · episodes", color = Fb.Texto2)
                Text(
                    "Versión " + (if (Updater.installed > 0) "beta ${Updater.installed}" else "de desarrollo"),
                    color = Fb.Texto2,
                )
                Text("@Sr.BernS - Bernardo Soage - Corrientes Argentina", color = Fb.Texto, modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.width(16.dp))
            Image(painterResource(R.drawable.diafragma), contentDescription = "FlareBelt", modifier = Modifier.size(logo))
        }
    }
}
