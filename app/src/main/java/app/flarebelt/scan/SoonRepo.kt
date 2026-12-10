package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t

import android.content.Context
import app.flarebelt.widget.Widgets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.simkl.Simkl
import app.flarebelt.tmdb.Tmdb
import app.flarebelt.ui.Aviso
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Próximamente (beta 32): qué series entran y sus próximos capítulos.
 * Entran las que estás viendo en Simkl y las que tienen el interruptor «Próximamente» prendido en la ficha.
 * Los datos salen de TMDb (próximo capítulo) y del calendario público de Simkl (día y hora).
 * Se guarda lo último para mostrarlo al toque al abrir.
 */
object SoonRepo {
    private lateinit var app: Context
    val ready get() = ::app.isInitialized
    private val prefs get() = app.getSharedPreferences("proximamente", Context.MODE_PRIVATE)

    var items by mutableStateOf<List<Upcoming>>(emptyList()); private set
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    /** Series con el interruptor prendido (IDs de TMDb). */
    var pinned by mutableStateOf<Set<Long>>(emptySet()); private set
    private var fetchedAt = 0L
    private val lock = Mutex()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        pinned = prefs.getStringSet("pinned", emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
        fetchedAt = prefs.getLong("fetchedAt", 0)
        items = runCatching { fromJson(JSONArray(prefs.getString("items", "[]"))) }.getOrDefault(emptyList())
    }

    fun isPinned(tmdbId: Long) = tmdbId in pinned

    fun toggle(tmdbId: Long) {
        pinned = if (tmdbId in pinned) pinned - tmdbId else pinned + tmdbId
        prefs.edit().putStringSet("pinned", pinned.map { it.toString() }.toSet()).apply()
        fetchedAt = 0
    }

    /** Cambió el idioma (2026-12-10): la próxima vez que se abra, se vuelve a pedir. */
    fun stale() { fetchedAt = 0 }

    /** Pone al día la lista. Sin [force], como mucho cada 3 horas. */
    suspend fun refresh(force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!Tmdb.hasKey) { error = t(R.string.tmdb_key_missing); return@withContext }
        if (!force && System.currentTimeMillis() - fetchedAt < 3 * 3600_000L) return@withContext
        if (!lock.tryLock()) return@withContext
        loading = true
        try {
            val ids = LinkedHashSet<Long>()
            ids += pinned
            ids += runCatching { Simkl.watchingShows() }.getOrDefault(emptySet())
            if (ids.isEmpty()) { save(emptyList()); error = null; return@withContext }
            val times = runCatching { calendar() }.getOrDefault(emptyMap())
            val known = Library.dao.titlesNow().filter { it.type == "tv" }.associateBy { it.tmdbId }
            val gate = Semaphore(4)
            val nexts = coroutineScope {
                ids.map { id -> async { gate.withPermit { runCatching { Tmdb.next(id) }.getOrNull() } } }.awaitAll()
            }.filterNotNull()
            val out = ArrayList<Upcoming>()
            val ended = ArrayList<String>()
            for (n in nexts) {
                val t = known[n.id]
                if (n.season == 0 && n.ended) {
                    // REQUISITOS §9: si la serie terminó, el interruptor se apaga solo y avisa.
                    if (n.id in pinned) { toggle(n.id); ended += (t?.title ?: n.title) }
                    continue
                }
                out += Upcoming(
                    tmdbId = n.id, title = t?.title?.ifBlank { null } ?: n.title, poster = t?.poster?.ifBlank { null } ?: n.poster,
                    season = n.season, episode = n.episode, name = n.name, airDate = n.date,
                    at = times[soonKey(n.id, n.season, n.episode)] ?: 0,
                )
            }
            save(out)
            error = if (nexts.isEmpty()) t(R.string.tmdb_noresp_retry) else null
            if (ended.isNotEmpty()) Aviso.show(t(R.string.show_ended) + ended.joinToString(", "))
        } catch (e: Exception) {
            error = t(R.string.update_failed_x, e.message)
        } finally {
            loading = false
            lock.unlock()
        }
    }

    private fun save(list: List<Upcoming>) {
        items = list
        fetchedAt = System.currentTimeMillis()
        prefs.edit().putString("items", toJson(list).toString()).putLong("fetchedAt", fetchedAt).apply()
        runCatching { Widgets.updateAll(app) }
    }

    /** Calendario público de Simkl (~33 días, con hora). Es grande (~2 MB): una vez cada 3 horas como mucho. */
    private fun calendar(): Map<String, Long> {
        val c = URL("https://data.simkl.in/calendar/tv.json").openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "FlareBelt")
        try {
            if (c.responseCode != 200) return emptyMap()
            return calendarTimes(JSONArray(c.inputStream.bufferedReader().readText()))
        } finally {
            c.disconnect()
        }
    }

    private fun toJson(list: List<Upcoming>) = JSONArray().apply {
        list.forEach { u ->
            put(JSONObject().put("id", u.tmdbId).put("t", u.title).put("p", u.poster).put("s", u.season).put("e", u.episode)
                .put("n", u.name).put("d", u.airDate).put("at", u.at))
        }
    }

    private fun fromJson(a: JSONArray) = (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        Upcoming(o.getLong("id"), o.optString("t"), o.optString("p"), o.optInt("s"), o.optInt("e"), o.optString("n"), o.optString("d"), o.optLong("at"))
    }
}
