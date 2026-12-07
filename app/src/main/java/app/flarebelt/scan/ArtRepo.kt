package app.flarebelt.scan

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/**
 * Beta 61: póster y fondo elegidos a mano entre los de TMDb (docs/REQUISITOS.md §13), por título ("m123", "t456"):
 * sobreviven a renombres y movimientos, y van en el backup.
 */
object ArtRepo {
    data class Art(val poster: String = "", val backdrop: String = "")

    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("imagenes", Context.MODE_PRIVATE)
    val flow = MutableStateFlow<Map<String, Art>>(emptyMap())

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        flow.value = runCatching {
            val j = JSONObject(prefs.getString("items", "{}") ?: "{}")
            j.keys().asSequence().associateWith { k -> j.getJSONObject(k).let { Art(it.optString("p"), it.optString("b")) } }
        }.getOrDefault(emptyMap())
    }

    @Synchronized fun set(key: String, poster: String? = null, backdrop: String? = null) {
        val old = flow.value[key] ?: Art()
        val a = Art(poster ?: old.poster, backdrop ?: old.backdrop)
        flow.value = if (a == Art()) flow.value - key else flow.value + (key to a)
        val j = JSONObject()
        flow.value.forEach { (k, v) -> j.put(k, JSONObject().put("p", v.poster).put("b", v.backdrop)) }
        prefs.edit().putString("items", j.toString()).apply()
    }
}
