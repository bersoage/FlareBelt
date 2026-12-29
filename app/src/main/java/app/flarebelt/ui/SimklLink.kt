package app.flarebelt.ui

import app.flarebelt.R
import app.flarebelt.t

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.flarebelt.simkl.Simkl

/**
 * Beta 136 (pedido de Ber): el link de Simkl con el código ya puesto, para no copiarlo a mano.
 * Con navegador: «Abrir en Simkl» y «Compartir». En la tele (o sin navegador): un QR para escanear con el celu.
 * Mismo criterio que la tarjeta de Cafecito. Foco: los botones se van junto con el código y la red de seguridad
 * cae en «Cancelar» (`near`), que es siempre el mismo botón.
 */
@Composable
fun SimklLinkExtras(login: Simkl.Login, tv: Boolean, near: String) {
    val ctx = LocalContext.current
    val browser = remember { hasBrowser(ctx) }
    val link = login.urlComplete.ifBlank { login.url }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (browser) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                modifier = Modifier.keep("$near/abrir", near).focusRing(RoundedCornerShape(50)),
            ) { Text(t(R.string.simkl_open)) }
            OutlinedButton(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t(R.string.simkl_share_text, link))
                    runCatching { ctx.startActivity(Intent.createChooser(send, t(R.string.share)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                },
                modifier = Modifier.keep("$near/compartir", "$near/abrir", near).focusRing(RoundedCornerShape(50)),
            ) { Text(t(R.string.share)) }
        }
        if (tv || !browser) {
            Text(t(R.string.or_scan_phone), color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            QrImage(link, if (tv) 150.dp else 130.dp)
        }
    }
}
