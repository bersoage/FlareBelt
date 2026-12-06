package app.flarebelt.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Cartelito abajo que se va solo a los pocos segundos (beta 27).
 * No toma el foco: se puede mostrar en cualquier momento sin mover el control.
 */
object Aviso {
    var text by mutableStateOf<String?>(null)
        private set
    var serial by mutableIntStateOf(0)
        private set

    fun show(s: String) {
        text = s
        serial++
    }

    internal fun hide(n: Int) {
        if (n == serial) text = null
    }
}

@Composable
fun AvisoHost() {
    val t = Aviso.text ?: return
    val n = Aviso.serial
    LaunchedEffect(n) { delay(5000); Aviso.hide(n) }
    Box(Modifier.fillMaxSize().padding(bottom = 40.dp), contentAlignment = Alignment.BottomCenter) {
        Text(
            t, color = Fb.Texto,
            modifier = Modifier.clip(RoundedCornerShape(50)).background(Fb.Linea).padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}
