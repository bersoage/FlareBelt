package app.flarebelt.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.filled.Storage
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp

/*
 * Beta 74: menú lateral "épico" (design/mockups/pelis-nuevo): panel negro con el borde derecho curvo de luz azul,
 * la sección elegida como pastilla azul brillante, el logo con el play y la biblioteca al pie.
 * Regla de Ber: los bordes siempre en degradado, nunca una línea seca.
 */

/** Borde derecho del panel: una curva suave que se mete un poco hacia adentro a media altura. */
private fun DrawScope.menuEdge(): Path {
    val w = size.width; val h = size.height
    return Path().apply {
        moveTo(w - 4.dp.toPx(), 0f)
        quadraticTo(w - 22.dp.toPx(), h / 2, w - 8.dp.toPx(), h)
    }
}

/** Fondo del menú: negro azulado que se aclara hacia el borde, y la línea de luz con su resplandor. */
fun menuPanel(d: DrawScope) = with(d) {
    val edge = menuEdge()
    val w = size.width; val h = size.height
    val fill = Path().apply {
        moveTo(0f, 0f); lineTo(w - 4.dp.toPx(), 0f)
        quadraticTo(w - 22.dp.toPx(), h / 2, w - 8.dp.toPx(), h)
        lineTo(0f, h); close()
    }
    drawPath(fill, Brush.horizontalGradient(0f to Color(0xFF010203), 0.85f to Color(0xFF02040A), 1f to Color(0xFF061024)))
    val line = Brush.verticalGradient(
        0f to Color(0x332E8BFF), 0.25f to Color(0xFF5FB0FF), 0.6f to Color(0xFF2E8BFF), 1f to Color(0x402E8BFF),
    )
    drawIntoCanvas { c ->
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE; strokeWidth = 2.dp.toPx(); color = 0xFF2E8BFF.toInt()
            setShadowLayer(14.dp.toPx(), 0f, 0f, 0xCC2E8BFF.toInt())
        }
        c.nativeCanvas.drawPath(edge.asAndroidPath(), p)
    }
    drawPath(edge, line, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()))
}

/** Pastilla de la sección elegida: degradado azul con reflejo arriba y resplandor alrededor. */
fun menuPill(d: DrawScope) = with(d) {
    val r = size.height / 2
    drawIntoCanvas { c ->
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF2E8BFF.toInt(); setShadowLayer(16.dp.toPx(), 0f, 0f, 0xBB2E8BFF.toInt())
        }
        c.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, p)
    }
    drawRoundRect(
        Brush.verticalGradient(0f to Color(0xFF6CC0FF), 0.38f to Color(0xFF2E8BFF), 1f to Color(0xFF1556D6)),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
    )
    // Reflejo: una franja clara arriba que se desvanece.
    drawRoundRect(
        Brush.verticalGradient(0f to Color(0x55FFFFFF), 0.45f to Color(0x00FFFFFF)),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
    )
}

/** Diafragma de la interfaz experimental y nombre al expandir el menú. */
@Composable
fun MenuLogo(showName: Boolean = true) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(40.dp)) {
            val center = this.center
            val radius = size.minDimension / 2
            drawCircle(Color(0xFF14263B), radius = radius)
            drawCircle(Color(0xFF63E0FD), radius = radius * 0.9f, style = androidx.compose.ui.graphics.drawscope.Stroke(radius * 0.07f))
            for (blade in 0 until 6) {
                rotate(blade * 60f, center) {
                    val shard = Path().apply {
                        moveTo(center.x - radius * 0.13f, center.y - radius * 0.18f)
                        lineTo(center.x + radius * 0.09f, center.y - radius * 0.77f)
                        lineTo(center.x + radius * 0.66f, center.y - radius * 0.40f)
                        lineTo(center.x + radius * 0.36f, center.y - radius * 0.29f)
                        close()
                    }
                    drawPath(shard, if (blade % 2 == 0) Color(0xFF71E7FD) else Color(0xFF4086ED))
                }
            }
        }
        if (showName) Logo(23)
    }
}

/** Pie del menú: una línea que se desvanece a los costados y la cuenta de la biblioteca. */
@Composable
fun MenuLibrary(movies: Int, shows: Int) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, start = 8.dp)) {
        Spacer(
            Modifier.fillMaxWidth().height(1.dp).background(
                Brush.horizontalGradient(0f to Color(0x002E8BFF), 0.5f to Color(0x992E8BFF), 1f to Color(0x002E8BFF)),
            ),
        )
        Row(Modifier.padding(top = 18.dp, start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(androidx.compose.material.icons.Icons.Filled.Storage, null, tint = Fb.Texto2, modifier = Modifier.size(26.dp))
            Column(Modifier.padding(start = 14.dp)) {
                Text("Biblioteca", color = Fb.Texto, style = MaterialTheme.typography.bodySmall)
                Text("$movies pelis · $shows series", color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
