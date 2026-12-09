package app.flarebelt.ui

import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/*
 * Beta 75: fondo "espacial" (nebulosas y estrellas) y fundidos a negro en los bordes de lo que se desplaza.
 * Todo con degradados, sin líneas secas (regla de Ber). Se dibuja sin capas extra para no cargar la tele.
 */

/** Estrellas fijas (siempre las mismas): posición relativa, tamaño y brillo. */
private class Star(val x: Float, val y: Float, val r: Float, val a: Float)

private val stars: List<Star> = Random(73).let { rnd ->
    List(170) { Star(rnd.nextFloat(), rnd.nextFloat(), if (rnd.nextFloat() < 0.08f) 1.6f else 0.9f, 0.18f + rnd.nextFloat() * 0.55f) }
}

/** Fondo opaco: negro azulado, tres nebulosas suaves y estrellas chiquitas. */
fun Modifier.spaceBackground(): Modifier = drawBehind {
    drawRect(Fb.Fondo)
    val w = size.width; val h = size.height
    fun nebula(cx: Float, cy: Float, r: Float, c: Color) =
        drawCircle(Brush.radialGradient(0f to c, 1f to Color.Transparent, center = Offset(cx, cy), radius = r), r, Offset(cx, cy))
    nebula(w * 0.78f, h * 0.05f, w * 0.55f, Color(0x161B3D8A))
    nebula(w * 0.30f, h * 0.45f, w * 0.45f, Color(0x0E3A1F7A))
    nebula(w * 0.70f, h * 0.90f, w * 0.55f, Color(0x0C0D4A7A))
    stars.forEach { s ->
        drawCircle(Color(0xFFDDE6F5).copy(alpha = s.a * 0.8f), s.r.dp.toPx(), Offset(s.x * w, s.y * h))
    }
}

/**
 * Fundido a negro arriba y abajo de una lista que se desplaza: lo que entra o sale se desvanece en vez de cortarse.
 * Es un degradado dibujado encima (barato); no tapa el foco porque es muy bajo.
 */
fun Modifier.fadeEdges(top: Dp = 18.dp, bottom: Dp = 56.dp): Modifier = drawWithContent {
    drawContent()
    val t = top.toPx(); val b = bottom.toPx()
    if (t > 0) drawRect(Brush.verticalGradient(0f to Fb.Fondo, 1f to Color.Transparent, startY = 0f, endY = t), size = size.copy(height = t))
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, 1f to Fb.Fondo, startY = size.height - b, endY = size.height),
        topLeft = Offset(0f, size.height - b), size = size.copy(height = b),
    )
}

/** Borde de vidrio para tarjetas y cuadros: luz azul arriba a la izquierda que se apaga hacia el otro lado. */
val glassEdge: Brush = Brush.linearGradient(
    0f to Color(0x665FD3FF), 0.45f to Color(0x1400B3FF), 1f to Color(0x3300B3FF),
)

/** Vidrio: fondo apenas marcado y borde de luz que se apaga (nunca una caja lisa). */
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape): Modifier =
    this.background(Fb.Superficie.copy(alpha = 0.55f), shape).border(1.dp, glassEdge, shape)
