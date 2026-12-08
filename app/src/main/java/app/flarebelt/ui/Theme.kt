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
    val Fondo = Color(0xFF020306)
    val Superficie = Color(0xFF0A0E17)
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
    // Beta 79: sin el margen invisible de Material alrededor de los botones (en la tele no hace falta): así el foco
    // queda justo en el borde del botón y no se ve un segundo óvalo más grande.
    MaterialTheme(colorScheme = colors, typography = typo) {
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.material3.LocalMinimumInteractiveComponentSize provides androidx.compose.ui.unit.Dp.Unspecified,
            content = content,
        )
    }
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
        // Beta 79 (estilo Dune): en carátulas y tarjetas, un hueco oscuro entre la imagen y la luz; en botones,
        // la luz ES el borde del botón (misma forma y tamaño).
        .then(if (grow) Modifier.padding(4.dp) else Modifier)
}

/** Brillo neón: dos halos difuminados (uno ancho y suave, otro corto e intenso) y el borde celeste encima. */
// [wide]: en tarjetas el halo es grande; en botones, más corto, para que no lo corte el borde de un cartel o una lista.
private fun androidx.compose.ui.graphics.drawscope.DrawScope.neon(shape: Shape, wide: Boolean) {
    val w = 2.2.dp.toPx()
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
        // Halo ancho y suave, otro corto e intenso, y la línea casi blanca encima (como la carátula de Dune).
        p.setShadowLayer((if (wide) 26 else 14).dp.toPx(), 0f, 0f, 0x882E8BFF.toInt()); c.nativeCanvas.drawPath(path, p)
        p.setShadowLayer((if (wide) 8 else 5).dp.toPx(), 0f, 0f, 0xFF2E8BFF.toInt()); c.nativeCanvas.drawPath(path, p)
        p.clearShadowLayer(); p.color = 0xFFCFEBFF.toInt(); c.nativeCanvas.drawPath(path, p)
    }
}

/** Beta 83: estado de foco de un botón relleno (pedido de Ber: el azul con foco no se notaba). */
class FillState { var focused by mutableStateOf(false) }

@Composable
fun rememberFill(): FillState = remember { FillState() }

fun Modifier.fillFocus(s: FillState): Modifier = this.onFocusChanged { s.focused = it.isFocused || it.hasFocus }

/** Azul texto sobre el botón blanco enfocado. */
val FocusInk = Color(0xFF1556D6)

/** Colores de un botón: el elegido ([on]) es azul lleno y, con el foco, blanco con letras azules. */
@Composable
fun fillColors(s: FillState, on: Boolean = true, bg: Color = Fb.Acento, off: Color = Fb.AcentoSuaveFondo, offText: Color = Fb.AcentoSuave) =
    androidx.compose.material3.ButtonDefaults.buttonColors(
        containerColor = if (on) (if (s.focused) Color.White else bg) else off,
        contentColor = if (on) (if (s.focused) FocusInk else Color.White) else offText,
    )
