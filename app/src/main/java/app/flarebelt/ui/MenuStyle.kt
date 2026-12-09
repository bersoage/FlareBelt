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
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
        0f to Color(0x3300B3FF), 0.25f to Color(0xFF5FD3FF), 0.6f to Color(0xFF00B3FF), 1f to Color(0x4000B3FF),
    )
    drawIntoCanvas { c ->
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE; strokeWidth = 2.dp.toPx(); color = 0xFF00B3FF.toInt()
            setShadowLayer(14.dp.toPx(), 0f, 0f, 0xCC00B3FF.toInt())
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
            color = 0xFF00B3FF.toInt(); setShadowLayer(16.dp.toPx(), 0f, 0f, 0xBB00B3FF.toInt())
        }
        c.nativeCanvas.drawRoundRect(0f, 0f, size.width, size.height, r, r, p)
    }
    drawRoundRect(
        Brush.verticalGradient(0f to Color(0xFF59D0FF), 0.38f to Color(0xFF00B3FF), 1f to Color(0xFF0A6FE0)),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
    )
    // Reflejo: una franja clara arriba que se desvanece.
    drawRoundRect(
        Brush.verticalGradient(0f to Color(0x55FFFFFF), 0.45f to Color(0x00FFFFFF)),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r),
    )
}

/** Logo del menú (beta 96, marca de Ber): el diafragma con su destello entero y FLAREBELT abajo. */
@Composable
fun MenuLogo() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(app.flarebelt.R.drawable.diafragma_flare), contentDescription = null,
            modifier = Modifier.height(54.dp),
        )
        Logo(24)
    }
}

/** Pie del menú: una línea que se desvanece a los costados y la cuenta de la biblioteca. */
@Composable
fun MenuLibrary(movies: Int, shows: Int) {
    Column(Modifier.fillMaxWidth().padding(top = 28.dp, start = 8.dp)) {
        Spacer(
            Modifier.fillMaxWidth().height(1.dp).background(
                Brush.horizontalGradient(0f to Color(0x0000B3FF), 0.5f to Color(0x9900B3FF), 1f to Color(0x0000B3FF)),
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
