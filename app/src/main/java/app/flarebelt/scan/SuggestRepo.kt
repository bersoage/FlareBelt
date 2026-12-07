package app.flarebelt.scan

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/** Una sugerencia de TMDb para un video que no se reconoció (beta 37). */
data class Suggestion(val movie: Boolean, val id: Long, val title: String, val original: String, val date: String, val poster: String)

/**
 * «¿Es esta?» (beta 37): por huella, la mejor sugerencia de TMDb para lo que quedó en Otros videos.
 * [tried]: ya se buscó (con o sin resultado). Lo que se respondió «No» no se vuelve a preguntar nunca.
 */
object SuggestRepo {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("sugerencias", Context.MODE_PRIVATE)

    var items by mutableStateOf<Map<String, Suggestion>>(emptyMap()); private set
    private val tried = HashSet<String>()
    private val refused = HashSet<String>()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        tried += prefs.getStringSet("tried", emptySet()).orEmpty()
        refused += prefs.getStringSet("no", emptySet()).orEmpty()
        items = runCatching {
            val j = JSONObject(prefs.getString("items", "{}") ?: "{}")
            j.keys().asSequence().associateWith { k ->
                val o = j.getJSONObject(k)
                Suggestion(o.optBoolean("m", true), o.getLong("id"), o.optString("t"), o.optString("o"), o.optString("d"), o.optString("p"))
            }
        }.getOrDefault(emptyMap())
    }

    @Synchronized fun needs(fp: String) = fp !in tried && fp !in refused

    @Synchronized fun put(fp: String, s: Suggestion?) {
        tried += fp
        if (s != null) items = items + (fp to s)
        save()
    }

    /** «No»: no se pregunta más por este archivo. */
    @Synchronized fun refuse(fp: String) {
        refused += fp
        items = items - fp
        save()
    }

    /** Se respondió «Sí» (o se corrigió a mano): la pregunta se va. */
    @Synchronized fun done(fp: String) {
        if (fp !in items) return
        items = items - fp
        save()
    }

    private fun save() {
        val j = JSONObject()
        items.forEach { (fp, s) ->
            j.put(fp, JSONObject().put("m", s.movie).put("id", s.id).put("t", s.title).put("o", s.original).put("d", s.date).put("p", s.poster))
        }
        prefs.edit().putStringSet("tried", tried.toSet()).putStringSet("no", refused.toSet()).putString("items", j.toString()).apply()
    }
}
