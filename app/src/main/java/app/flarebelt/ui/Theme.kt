package app.flarebelt.ui

import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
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
 * Foco del control remoto (docs/UI.md). Beta 73, estilo "épico": borde celeste con brillo azul difuminado alrededor
 * (nunca un corte seco) y, en tarjetas, un agrandamiento suave (1.07) animado.
 */
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(16.dp), grow: Boolean = false): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val s by androidx.compose.animation.core.animateFloatAsState(
        if (grow && focused) 1.07f else 1f, androidx.compose.animation.core.tween(160), label = "foco",
    )
    this
        .onFocusChanged { focused = it.isFocused || it.hasFocus }
        .graphicsLayer { scaleX = s; scaleY = s }
        .drawBehind { if (focused) neon(shape, wide = grow) }
        .padding(3.dp)
}

/** Brillo neón: dos halos difuminados (uno ancho y suave, otro corto e intenso) y el borde celeste encima. */
// [wide]: en tarjetas el halo es grande; en botones, más corto, para que no lo corte el borde de un cartel o una lista.
private fun androidx.compose.ui.graphics.drawscope.DrawScope.neon(shape: Shape, wide: Boolean) {
    val w = 3.dp.toPx()
    // El trazo va apenas adentro del borde, como el `border` de antes.
    val inner = androidx.compose.ui.geometry.Size(size.width - w, size.height - w)
    val path = androidx.compose.ui.graphics.Path().apply {
        addOutline(shape.createOutline(inner, layoutDirection, this@neon))
        translate(androidx.compose.ui.geometry.Offset(w / 2, w / 2))
    }.asAndroidPath()
    drawIntoCanvas { c ->
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE; strokeWidth = w; color = 0xFF2E8BFF.toInt()
        }
        p.setShadowLayer((if (wide) 24 else 12).dp.toPx(), 0f, 0f, 0x992E8BFF.toInt()); c.nativeCanvas.drawPath(path, p)
        p.setShadowLayer((if (wide) 9 else 5).dp.toPx(), 0f, 0f, 0xEE2E8BFF.toInt()); c.nativeCanvas.drawPath(path, p)
        p.clearShadowLayer(); p.color = 0xFF9FD8FF.toInt(); c.nativeCanvas.drawPath(path, p)
    }
}
