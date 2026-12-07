package app.flarebelt.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.flarebelt.scan.OpenSubs
import app.flarebelt.scan.Version
import app.flarebelt.scan.langName
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Beta 68: «Buscar subtítulos online» (OpenSubtitles), como NOVA: busca en tus idiomas (Ajustes), primero los hechos
 * para este archivo exacto. Si hay uno solo (o uno exacto y un solo idioma), lo baja directo; si no, se elige.
 * Foco: arranca en el primer resultado (o en «Cerrar»); al cerrar vuelve al botón de la ficha ([onClose]).
 */
@Composable
fun OnlineSubsDialog(v: Version, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var results by remember { mutableStateOf<List<OpenSubs.Result>?>(null) }
    var msg by remember { mutableStateOf("Buscando en OpenSubtitles…") }
    var busy by remember { mutableStateOf(true) }
    val first = remember { FocusRequester() }
    val close = remember { FocusRequester() }

    fun get(r: OpenSubs.Result) {
        busy = true
        msg = "Bajando ${langName(r.lang).ifEmpty { r.lang }}…"
        scope.launch {
            msg = runCatching { "Listo. Quedó en:\n" + OpenSubs.download(v.fingerprint, r) + "\n\nAl reproducir, Just lo recibe solo." }
                .getOrElse { it.message ?: "No se pudo bajar." }
            results = emptyList()
            busy = false
        }
    }

    LaunchedEffect(v.fingerprint) {
        val langs = SubsPref.langs
        runCatching { OpenSubs.search(v.fingerprint, langs) }
            .onSuccess { list ->
                results = list
                busy = false
                when {
                    list.isEmpty() -> msg = "No hay subtítulos en tus idiomas para este video."
                    list.size == 1 || (langs.size == 1 && list.count { it.exact } == 1) -> get(list.first { list.size == 1 || it.exact })
                    else -> msg = "Elegí uno (★ = hecho para este archivo exacto, no se desfasa):"
                }
            }
            .onFailure { results = emptyList(); busy = false; msg = it.message ?: "No se pudo buscar." }
    }
    // Foco: al primer resultado si hay lista; si no, a «Cerrar».
    LaunchedEffect(results, busy) {
        delay(150)
        runCatching { if (!busy && !results.isNullOrEmpty()) first.requestFocus() else close.requestFocus() }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onClose() }, containerColor = Fb.Superficie,
        title = { Text("Subtítulos online") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(msg, color = Fb.Texto2)
                val list = results
                if (!busy && !list.isNullOrEmpty()) LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(list) { i, r ->
                        Button(
                            onClick = { get(r) },
                            colors = ButtonDefaults.buttonColors(containerColor = Fb.AcentoSuaveFondo, contentColor = Fb.Texto),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(first) else Modifier).focusRing(RoundedCornerShape(12.dp)),
                        ) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(
                                    (if (r.exact) "★ " else "") + langName(r.lang).ifEmpty { r.lang } + (if (r.hearingImpaired) " · para sordos" else "") +
                                        " · ${r.downloads} descargas" + if (r.trusted) " · confiable" else "",
                                    color = if (r.exact) Fb.AcentoSuave else Fb.Texto,
                                )
                                Text(r.release, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (OpenSubs.status.isNotBlank()) Text(OpenSubs.status, color = Fb.Texto2, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            // Siempre el mismo botón: nunca se desactiva (perdería el foco); mientras trabaja, no hace nada.
            TextButton(onClick = { if (!busy) onClose() }, modifier = Modifier.focusRequester(close).focusRing()) {
                Text(if (busy) "Esperá…" else "Cerrar", color = Color.White)
            }
        },
    )
}
