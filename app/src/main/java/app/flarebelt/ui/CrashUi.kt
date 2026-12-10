package app.flarebelt.ui

import app.flarebelt.R
import app.flarebelt.t

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.flarebelt.diag.Crash

/** Si la última vez se cerró por un error, lo muestra para sacarle una foto. */
@Composable
fun CrashDialog() {
    val ctx = LocalContext.current
    var text by remember { mutableStateOf(Crash.pending(ctx)) }
    val t = text ?: return
    AlertDialog(
        onDismissRequest = {}, containerColor = Fb.Superficie,
        title = { Text(t(R.string.crash_title)) },
        text = {
            androidx.compose.foundation.layout.Column {
                Text(t(R.string.crash_photo), color = Fb.Texto2)
                Text(
                    t, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Fb.Texto,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()).focusRing(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { Crash.clear(ctx); text = null }, modifier = Modifier.focusRing()) { Text("Listo") } },
    )
}
