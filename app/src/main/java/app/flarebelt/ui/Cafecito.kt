package app.flarebelt.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.flarebelt.util.Qr

/**
 * «☕ Invitame un cafecito» (2026-12-09, pedido de Ber). Va solo en Ajustes, abajo de Acerca de: nada de carteles ni
 * recordatorios (REGLAS.md, regla 6). En el teléfono, botones que abren el link; en la tele, un QR de cada link
 * (la tele no tiene navegador); si el aparato no tiene navegador, solo los QR.
 */
private data class Cafe(val name: String, val where: String, val url: String)

private val CAFES = listOf(
    Cafe("Cafecito", "Argentina, con Mercado Pago", "https://cafecito.app/bersoage"),
    Cafe("PayPal", "Resto del mundo, con tarjeta", "https://paypal.me/bersoage"),
)

private fun hasBrowser(ctx: Context): Boolean =
    runCatching {
        ctx.packageManager.resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://cafecito.app")), PackageManager.MATCH_DEFAULT_ONLY) != null
    }.getOrDefault(false)

private fun open(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
fun CafecitoCard(tv: Boolean) {
    val ctx = LocalContext.current
    val browser = remember { hasBrowser(ctx) }
    val showQr = tv || !browser
    // Sin botones, la tarjeta toma el foco para que el control pueda bajar hasta ella.
    Card(Modifier.fillMaxWidth(), focusable = !browser) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("☕ Invitame un cafecito", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text("FlareBelt es gratis y sin publicidad. Si te sirve, podés invitarme un café.", color = Fb.Texto2)
            if (browser) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CAFES.forEach { c ->
                    val fs = rememberFill()
                    Button(
                        onClick = { open(ctx, c.url) },
                        colors = fillColors(fs, false),
                        modifier = Modifier.keep("cafe/${c.name}", "cafe/Cafecito", "cafe/PayPal")
                            .fillFocus(fs).then(Modifier.focusRing(RoundedCornerShape(50))),
                    ) { Text(c.name) }
                }
            }
            if (browser) Text(
                CAFES.joinToString("   ·   ") { "${it.name}: ${it.where.replaceFirstChar { c -> c.lowercase() }.replace("argentina", "Argentina")}" },
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            if (showQr) {
                if (browser) Text("O escaneá con el celu:", color = Fb.Texto2, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    CAFES.forEach { c ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(if (tv) 170.dp else 150.dp)) {
                            QrImage(c.url, if (tv) 150.dp else 130.dp)
                            Text(c.name, color = Fb.Texto, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                            Text(c.where, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

/** Un QR negro sobre blanco con su margen de 4 módulos, para que lo lea cualquier celu. */
@Composable
private fun QrImage(text: String, size: Dp) {
    val m = remember(text) { Qr.encode(text) }
    Canvas(Modifier.size(size).background(Color.White, RoundedCornerShape(8.dp))) {
        val n = m.size + 8
        val cell = this.size.width / n
        for (y in m.indices) for (x in m.indices) if (m[y][x]) {
            drawRect(Color.Black, topLeft = Offset((x + 4) * cell, (y + 4) * cell), size = Size(cell + 0.5f, cell + 0.5f))
        }
    }
}
