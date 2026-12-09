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
import androidx.compose.ui.res.imageResource

/*
 * Beta 75: fondo "espacial" (nebulosas y estrellas) y fundidos a negro en los bordes de lo que se desplaza.
 * Todo con degradados, sin líneas secas (regla de Ber). Se dibuja sin capas extra para no cargar la tele.
 */

/**
 * Fondo opaco (beta 99, Ber): su imagen de nebulosa (violeta y azul a la derecha), cubriendo toda la pantalla
 * sin deformarse. Si sobra a lo ancho (celular parado) se recorta corrida a la derecha, donde está la nebulosa.
 */
@androidx.compose.runtime.Composable
fun Modifier.spaceBackground(veil: Float = 0f): Modifier {
    val img = androidx.compose.ui.graphics.ImageBitmap.imageResource(app.flarebelt.R.drawable.fondo_nebulosa)
    return drawBehind {
        drawRect(Fb.Fondo)
        val w = size.width; val h = size.height
        val k = maxOf(w / img.width, h / img.height)
        val dw = img.width * k; val dh = img.height * k
        drawImage(
            img,
            dstOffset = androidx.compose.ui.unit.IntOffset(((w - dw) * 0.75f).toInt(), ((h - dh) / 2).toInt()),
            dstSize = androidx.compose.ui.unit.IntSize(dw.toInt() + 1, dh.toInt() + 1),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.Medium,
        )
        // Beta 100: en el teléfono la nebulosa va más apagada, con un velo azul noche.
        if (veil > 0f) drawRect(Color(0xFF020612).copy(alpha = veil))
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
