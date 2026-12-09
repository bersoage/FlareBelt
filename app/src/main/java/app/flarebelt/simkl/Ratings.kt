package app.flarebelt.simkl

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * Beta 108 (Ber): tus puntajes de Simkl (1 a 10 estrellas), para «Rankings personales» y el filtro «Mis favoritos».
 * Se guardan en el teléfono o la tele, así se ven aunque Simkl no responda. Solo se leen: puntuar se hace en Simkl.
 */
object Ratings {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("ratings", Context.MODE_PRIVATE)

    /** Clave de FlareBelt ("m<tmdb>" o "t<tmdb>") → estrellas. */
    var items by mutableStateOf<Map<String, Int>>(emptyMap()); private set

    /** «Favoritos desde» (Ajustes): de 6 a 10 estrellas, 6 por defecto. */
    var favFrom by mutableIntStateOf(6); private set

    val ready get() = ::app.isInitialized

    fun load(ctx: Context) {
        app = ctx.applicationContext
        favFrom = prefs.getInt("desde", 6).coerceIn(6, 10)
        items = runCatching {
            val j = JSONObject(prefs.getString("items", "{}") ?: "{}")
            j.keys().asSequence().associateWith { j.optInt(it) }.filterValues { it in 1..10 }
        }.getOrDefault(emptyMap())
    }

    fun pickFavFrom(v: Int) { favFrom = v.coerceIn(6, 10); prefs.edit().putInt("desde", favFrom).apply() }

    fun isFav(key: String) = (items[key] ?: 0) >= favFrom

    /** Cuándo se bajaron por última vez (0 = nunca). */
    val pulledAt get() = prefs.getLong("bajados", 0)

    fun save(map: Map<String, Int>) {
        items = map
        prefs.edit().putString("items", JSONObject(map).toString()).putLong("bajados", System.currentTimeMillis()).apply()
    }

    /** Al desconectar Simkl se borran (el ajuste «desde» queda). */
    fun clear() {
        items = emptyMap()
        prefs.edit().remove("items").remove("bajados").apply()
    }
}
