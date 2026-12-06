package app.flarebelt.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged

/**
 * Red de seguridad del foco (beta 21, docs/UI.md "Foco").
 *
 * Si lo que tiene el foco desaparece (una fila que se rearma al entrar una peli nueva, un botón que se va al
 * terminar el escaneo, un video que pasa de "Otros" a Pelis), Android suelta el foco y la próxima tecla cae en
 * "Inicio" del menú. Cada cosa marcada con [keep] avisa cuando tiene el foco; si el contenido lo pierde sin que
 * el usuario haya ido al menú, se lo devuelve a la misma cosa (aunque se haya movido de lugar) o, si ya no
 * está, a una vecina.
 */
object FocusKeep {
    private val requesters = HashMap<String, FocusRequester>()
    private var last: String? = null
    private var near: List<String> = emptyList()

    fun requester(key: String): FocusRequester = requesters.getOrPut(key) { FocusRequester() }

    fun focused(key: String, neighbors: List<String>) { last = key; near = neighbors }

    /** Al cambiar de sección: lo recordado era de la otra. */
    fun forget() { last = null; near = emptyList() }

    /** A quién devolverle el foco, en orden: la misma cosa y después sus vecinas. */
    fun candidates(): List<FocusRequester> = (listOfNotNull(last) + near).mapNotNull { requesters[it] }
}

/** Marca algo para que el foco vuelva solo si desaparece y reaparece en otro lado. [near]: a quién ir si no vuelve. */
fun Modifier.keep(key: String, vararg near: String?): Modifier = this
    .focusRequester(FocusKeep.requester(key))
    .onFocusChanged { if (it.hasFocus) FocusKeep.focused(key, near.filterNotNull()) }
