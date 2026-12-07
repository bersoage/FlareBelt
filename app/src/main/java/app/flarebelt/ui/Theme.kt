package app.flarebelt.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.flarebelt.R

/** Colores de docs/UI.md. */
object Fb {
    val Fondo = Color(0xFF070B14)
    val Superficie = Color(0xFF0F1626)
    val Menu = Color(0xFF0B111E)
    val Linea = Color(0xFF1C2740)
    val Linea2 = Color(0xFF2A3756)
    val Texto = Color(0xFFE8EEF8)
    val Texto2 = Color(0xFF8D9AB3)
    val Acento = Color(0xFF2E8BFF)
    val AcentoSuave = Color(0xFF8EC2FF)
    val AcentoSuaveFondo = Color(0xFF13233F)
    /** Beta 67: botón de «hay actualización» (Flare y Just), para que se destaque. */
    val Alerta = Color(0xFFE53935)
    val Empezada = Color(0xFFF5C451)
    val EmpezadaFondo = Color(0xFF2B2410)
}

/** Space Grotesk para títulos y el logotipo; Inter para el resto. */
val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk_500, FontWeight.Medium),
    Font(R.font.space_grotesk_700, FontWeight.Bold),
)
val Inter = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

@Composable
fun FlareTheme(content: @Composable () -> Unit) {
    val colors = darkColorScheme(
        primary = Fb.Acento, onPrimary = Color.White,
        background = Fb.Fondo, onBackground = Fb.Texto,
        surface = Fb.Superficie, onSurface = Fb.Texto,
        surfaceVariant = Fb.Superficie, onSurfaceVariant = Fb.Texto2,
        surfaceContainer = Fb.Superficie, surfaceContainerHigh = Fb.Superficie,
        outline = Fb.Linea2, outlineVariant = Fb.Linea,
    )
    val base = MaterialTheme.typography
    val typo = base.copy(
        displayLarge = base.displayLarge.copy(fontFamily = SpaceGrotesk),
        displayMedium = base.displayMedium.copy(fontFamily = SpaceGrotesk),
        headlineLarge = base.headlineLarge.copy(fontFamily = SpaceGrotesk),
        headlineMedium = base.headlineMedium.copy(fontFamily = SpaceGrotesk),
        headlineSmall = base.headlineSmall.copy(fontFamily = SpaceGrotesk),
        titleLarge = base.titleLarge.copy(fontFamily = SpaceGrotesk),
        titleMedium = base.titleMedium.copy(fontFamily = Inter),
        titleSmall = base.titleSmall.copy(fontFamily = Inter),
        bodyLarge = base.bodyLarge.copy(fontFamily = Inter),
        bodyMedium = base.bodyMedium.copy(fontFamily = Inter),
        bodySmall = base.bodySmall.copy(fontFamily = Inter),
        labelLarge = base.labelLarge.copy(fontFamily = Inter),
        labelMedium = base.labelMedium.copy(fontFamily = Inter),
        labelSmall = base.labelSmall.copy(fontFamily = Inter),
    )
    MaterialTheme(colorScheme = colors, typography = typo, content = content)
}

/**
 * Foco del control remoto (docs/UI.md): contorno de 3 px #2E8BFF separado del elemento
 * y, en tarjetas, una leve ampliación (1.04).
 */
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(16.dp), grow: Boolean = false): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .graphicsLayer {
            val s = if (grow && focused) 1.04f else 1f
            scaleX = s; scaleY = s
        }
        .border(3.dp, if (focused) Fb.Acento else Color.Transparent, shape)
        .padding(3.dp)
}
