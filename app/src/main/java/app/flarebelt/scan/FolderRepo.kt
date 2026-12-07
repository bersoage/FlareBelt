package app.flarebelt.scan

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** Carpetas asignadas a una serie (beta 48). Se guardan en el teléfono/TV, aparte del índice. */
object FolderRepo {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("carpetas", Context.MODE_PRIVATE)

    var rules by mutableStateOf<List<FolderRule>>(emptyList()); private set

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        rules = runCatching {
            val a = JSONArray(prefs.getString("rules", "[]") ?: "[]")
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val s = o.optJSONObject("seasons") ?: JSONObject()
                FolderRule(
                    o.getLong("source"), o.optString("sourceName"), o.optString("dir"), o.getLong("id"), o.optString("title"),
                    s.keys().asSequence().associateWith { s.getInt(it) },
                )
            }
        }.getOrDefault(emptyList())
    }

    fun ruleFor(sourceId: Long, path: String): FolderRule? = ruleFor(rules, sourceId, path)

    fun forShow(tmdbId: Long): List<FolderRule> = rules.filter { it.tmdbId == tmdbId }

    fun ruleAt(sourceId: Long, dir: String): FolderRule? = rules.firstOrNull { it.sourceId == sourceId && it.dir == dir }

    @Synchronized fun put(r: FolderRule) {
        rules = rules.filterNot { it.sourceId == r.sourceId && it.dir == r.dir } + r
        save()
    }

    @Synchronized fun remove(r: FolderRule) {
        rules = rules.filterNot { it.sourceId == r.sourceId && it.dir == r.dir }
        save()
    }

    private fun save() {
        val a = JSONArray()
        rules.forEach { r ->
            val s = JSONObject(); r.seasons.forEach { (k, v) -> s.put(k, v) }
            a.put(JSONObject().put("source", r.sourceId).put("sourceName", r.sourceName).put("dir", r.dir).put("id", r.tmdbId).put("title", r.title).put("seasons", s))
        }
        prefs.edit().putString("rules", a.toString()).apply()
    }
}
