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

/**
 * Fondo del menú (beta 98, estilo A que eligió Ber): sin borde ni línea de luz. Negro que se funde hacia
 * la derecha con lo que hay atrás; abierto, la franja del fundido queda sobre el contenido.
 */
fun menuPanel(d: DrawScope, open: Boolean) = with(d) {
    drawRect(
        if (open) Brush.horizontalGradient(0f to Color.Black, 0.68f to Color(0xF2000000), 1f to Color.Transparent)
        else Brush.horizontalGradient(0f to Color(0xF2000000), 0.7f to Color(0xB3000000), 1f to Color(0x66000000)),
    )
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

/** Logo del menú (beta 96, marca de Ber): el diafragma con su destello entero y FLAREBELT abajo. Cerrado, solo el diafragma. */
@Composable
fun MenuLogo(open: Boolean = true) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(app.flarebelt.R.drawable.diafragma_flare), contentDescription = "FlareBelt",
            modifier = Modifier.height(if (open) 54.dp else 30.dp),
        )
        if (open) Logo(24)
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
