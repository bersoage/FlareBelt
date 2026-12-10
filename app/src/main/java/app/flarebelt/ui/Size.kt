package app.flarebelt.ui

import app.flarebelt.R
import app.flarebelt.t

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** Ajustes → Tamaño de la interfaz. En la tele "Normal" es un 25 % más chico que el tamaño de Android. */
enum class UiSize(@androidx.annotation.StringRes private val labelId: Int, val factor: Float) {
    CHICO(R.string.size_small, 0.85f), NORMAL(R.string.size_normal, 1f), GRANDE(R.string.size_large, 1.18f);
    val label get() = t(labelId)
}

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

/** Achica (o agranda) todo lo que está adentro, carteles incluidos. */
@Composable
fun Sized(tv: Boolean, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    val f = (if (tv) 0.75f else 1f) * SizePref.current.factor
    CompositionLocalProvider(LocalDensity provides Density(d.density * f, d.fontScale), content = content)
}

/**
 * Ajustes › Modo de pantalla (beta 94, pedido de Ber): Automático (según el aparato), TV o Teléfono.
 * Sirve para probar la interfaz de la tele desde el celular (y al revés). Al cambiarlo, la pantalla se rearma.
 */
enum class UiMode(@androidx.annotation.StringRes private val labelId: Int) {
    AUTO(R.string.automatic), TV(R.string.tv), TELEFONO(R.string.phone);
    val label get() = t(labelId)
}

object UiModePref {
    private const val KEY = "modo_pantalla"

    fun get(ctx: Context): UiMode {
        val v = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getString(KEY, null)
        return UiMode.entries.firstOrNull { it.name == v } ?: UiMode.AUTO
    }

    fun set(ctx: Context, m: UiMode) {
        ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putString(KEY, m.name).commit()
    }

    /** ¿Interfaz de tele? [deviceIsTv] es lo que dice el aparato; el ajuste manda si no está en Automático. */
    fun isTv(ctx: Context, deviceIsTv: Boolean): Boolean = when (get(ctx)) {
        UiMode.TV -> true
        UiMode.TELEFONO -> false
        UiMode.AUTO -> deviceIsTv
    }
}
