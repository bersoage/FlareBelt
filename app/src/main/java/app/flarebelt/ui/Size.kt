package app.flarebelt.ui

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** Ajustes → Tamaño de la interfaz. En la tele "Normal" es un 25 % más chico que el tamaño de Android. */
enum class UiSize(val label: String, val factor: Float) { CHICO("Chico", 0.85f), NORMAL("Normal", 1f), GRANDE("Grande", 1.18f) }

object SizePref {
    private const val KEY = "tamano_interfaz"
    var current by mutableStateOf(UiSize.NORMAL)
        private set

    fun load(ctx: Context) {
        val v = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getString(KEY, null)
        current = UiSize.entries.firstOrNull { it.name == v } ?: UiSize.NORMAL
    }

    fun set(ctx: Context, s: UiSize) {
        current = s
        ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putString(KEY, s.name).apply()
    }
}

enum class UiMode(val label: String) { AUTO("Automático"), PHONE("Teléfono"), TV("TV") }

object UiModePref {
    private const val KEY = "modo_interfaz"
    var current by mutableStateOf(UiMode.AUTO)
        private set

    fun load(ctx: Context) {
        val value = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getString(KEY, null)
        current = UiMode.entries.firstOrNull { it.name == value } ?: UiMode.AUTO
    }

    fun set(ctx: Context, mode: UiMode) {
        current = mode
        ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
    }
}

/** Achica (o agranda) todo lo que está adentro, carteles incluidos. */
@Composable
fun Sized(tv: Boolean, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    val f = (if (tv) 0.75f else 1f) * SizePref.current.factor
    CompositionLocalProvider(LocalDensity provides Density(d.density * f, d.fontScale), content = content)
}
