package app.flarebelt.simkl

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * Beta 108 (Ber): tus puntajes de Simkl (1 a 10 estrellas), para «Rankings personales» y el filtro «Mis favoritos».
 * Se guardan en el teléfono o la tele, así se ven aunque Simkl no responda.
 * Beta 115: también se puntúa desde la ficha; primero se guarda acá y después se sube (cola [pending]).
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
        // Lo puntuado acá que todavía no subió manda sobre lo que trajo Simkl.
        val merged = HashMap(map)
        pendingNow().forEach { (k, v) -> if (v in 1..10) merged[k] = v else merged.remove(k) }
        items = merged
        prefs.edit().putString("items", JSONObject(merged as Map<*, *>).toString()).putLong("bajados", System.currentTimeMillis()).apply()
    }

    // ---- Puntuar desde FlareBelt (beta 115) ----

    /** Puntajes por subir: clave → estrellas (0 = sacarlo). */
    @Synchronized fun pendingNow(): Map<String, Int> = runCatching {
        val j = JSONObject(prefs.getString("pend", "{}") ?: "{}")
        j.keys().asSequence().associateWith { j.optInt(it) }
    }.getOrDefault(emptyMap())

    /** Puntúa [key] con [stars] (1 a 10) o lo saca (0): se ve al toque y queda en la cola para Simkl. */
    @Synchronized fun rate(key: String, stars: Int) {
        val v = stars.coerceIn(0, 10)
        items = if (v == 0) items - key else items + (key to v)
        val p = pendingNow() + (key to v)
        prefs.edit().putString("items", JSONObject(items as Map<*, *>).toString()).putString("pend", JSONObject(p as Map<*, *>).toString()).apply()
    }

    /** Lo de [sent] ya subió (si se cambió de nuevo mientras tanto, queda). */
    @Synchronized fun sent(sent: Map<String, Int>) {
        val p = pendingNow().filter { (k, v) -> sent[k] != v }
        prefs.edit().putString("pend", JSONObject(p as Map<*, *>).toString()).apply()
    }

    /** Al desconectar Simkl se borran (el ajuste «desde» queda). */
    fun clear() {
        items = emptyMap()
        prefs.edit().remove("items").remove("bajados").apply()
    }
}
