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
 * «Ayuda a que FlareBelt siga creciendo» (2026-12-09, pedido de Ber; beta 117: texto para todos los países, PayPal primero
 * y con logo; maqueta design/mockups/apoyo). Va solo en Ajustes, abajo de Acerca de: nada de carteles ni
 * recordatorios (REGLAS.md, regla 6). En el teléfono, botones que abren el link; en la tele, un QR de cada link
 * (la tele no tiene navegador); si el aparato no tiene navegador, solo los QR.
 */
private data class Cafe(val name: String, val where: String, val url: String)

private val CAFES = listOf(
    Cafe("PayPal", "Desde cualquier país, con tarjeta o cuenta PayPal", "https://paypal.me/bersoage"),
    Cafe("Cafecito", "Desde Argentina, con Mercado Pago", "https://cafecito.app/bersoage"),
)

private fun hasBrowser(ctx: Context): Boolean =
    runCatching {
        ctx.packageManager.resolveActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://cafecito.app")), PackageManager.MATCH_DEFAULT_ONLY) != null
    }.getOrDefault(false)

private fun open(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CafecitoCard(tv: Boolean) {
    val ctx = LocalContext.current
    val browser = remember { hasBrowser(ctx) }
    val showQr = tv || !browser
    // Sin botones, la tarjeta toma el foco para que el control pueda bajar hasta ella.
    Card(Modifier.fillMaxWidth(), focusable = !browser) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Ayuda a que FlareBelt siga creciendo", style = MaterialTheme.typography.titleLarge, color = Fb.Texto)
            Text("FlareBelt es gratuito y libre de publicidad. Tu apoyo nos ayuda a mantener el proyecto, incorporar mejoras y desarrollar nuevas funcionalidades.", color = Fb.Texto2)
            if (browser) androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CAFES.forEach { c ->
                    val fs = rememberFill()
                    Button(
                        onClick = { open(ctx, c.url) },
                        colors = fillColors(fs, false),
                        modifier = Modifier.keep("cafe/${c.name}", "cafe/PayPal", "cafe/Cafecito")
                            .fillFocus(fs).then(Modifier.focusRing(RoundedCornerShape(50))),
                    ) {
                        BrandLogo(c.name, 22.dp)
                        androidx.compose.foundation.layout.Spacer(Modifier.width(10.dp))
                        Text(c.name)
                    }
                }
            }
            if (browser) Text(
                CAFES.joinToString("   ·   ") { "${it.name}: ${it.where.replaceFirstChar { c -> c.lowercase() }}" },
                color = Fb.Texto2, style = MaterialTheme.typography.bodySmall,
            )
            if (showQr) {
                if (browser) Text("O escanea con el celular:", color = Fb.Texto2, modifier = Modifier.padding(top = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    CAFES.forEach { c ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(if (tv) 170.dp else 150.dp)) {
                            QrImage(c.url, if (tv) 150.dp else 130.dp)
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                                BrandLogo(c.name, 18.dp)
                                androidx.compose.foundation.layout.Spacer(Modifier.width(6.dp))
                                Text(c.name, color = Fb.Texto, style = MaterialTheme.typography.titleSmall)
                            }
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

/** Logos dibujados (beta 117): la «P» doble de PayPal y la taza de Cafecito, en un cuadro de 40 de lado. */
@Composable
private fun BrandLogo(name: String, size: Dp) {
    Canvas(Modifier.size(size)) {
        val k = this.size.width / 40f
        fun path(f: androidx.compose.ui.graphics.Path.() -> Unit) = androidx.compose.ui.graphics.Path().apply(f)
        if (name == "PayPal") {
            val back = path { moveTo(11f * k, 2f * k); lineTo(23f * k, 2f * k); cubicTo(29f * k, 2f * k, 33f * k, 5f * k, 32f * k, 11f * k)
                cubicTo(31f * k, 18f * k, 26f * k, 21f * k, 20f * k, 21f * k); lineTo(16f * k, 21f * k); lineTo(14f * k, 34f * k); lineTo(7f * k, 34f * k); close() }
            val front = path { moveTo(16f * k, 8f * k); lineTo(27f * k, 8f * k); cubicTo(32f * k, 8f * k, 35f * k, 11f * k, 34f * k, 16f * k)
                cubicTo(33f * k, 22f * k, 29f * k, 25f * k, 23f * k, 25f * k); lineTo(20f * k, 25f * k); lineTo(18f * k, 38f * k); lineTo(12f * k, 38f * k); close() }
            drawPath(back, Color(0xFF003087))
            drawPath(front, Color(0xF2009CDE))
        } else {
            val ink = Color(0xFF22252B)
            drawCircle(Color.White)
            drawPath(path { moveTo(11f * k, 16f * k); lineTo(26f * k, 16f * k); lineTo(26f * k, 22f * k)
                cubicTo(26f * k, 26f * k, 23f * k, 29f * k, 19f * k, 29f * k); lineTo(18f * k, 29f * k)
                cubicTo(14f * k, 29f * k, 11f * k, 26f * k, 11f * k, 22f * k); close() }, ink)
            drawArc(ink, -90f, 180f, false, topLeft = Offset(24f * k, 18f * k), size = Size(6f * k, 6f * k),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.4f * k))
            for (x in listOf(15f, 19f, 23f)) drawLine(ink, Offset(x * k, 9f * k), Offset(x * k, 14f * k), 1.8f * k, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}
