package app.flarebelt.scan

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/** Beta 53: por huella, por qué un video quedó en Otros (cómo se buscó y qué contestó TMDb). Se ve en su ficha. */
object WhyRepo {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("porque", Context.MODE_PRIVATE)

    var items by mutableStateOf<Map<String, String>>(emptyMap()); private set

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        items = runCatching {
            val j = JSONObject(prefs.getString("items", "{}") ?: "{}")
            j.keys().asSequence().associateWith { j.getString(it) }
        }.getOrDefault(emptyMap())
    }

    @Synchronized fun put(fp: String, why: String) { items = items + (fp to why); save() }

    @Synchronized fun append(fp: String, more: String) { items[fp]?.let { put(fp, "$it $more") } }

    @Synchronized fun clear(fp: String) { if (fp in items) { items = items - fp; save() } }

    private fun save() {
        if (!::app.isInitialized) return
        val j = JSONObject(); items.forEach { (k, v) -> j.put(k, v) }
        prefs.edit().putString("items", j.toString()).apply()
    }
}
