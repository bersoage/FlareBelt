package app.flarebelt.widget

import app.flarebelt.R
import app.flarebelt.t

import android.content.Context
import app.flarebelt.scan.Library
import app.flarebelt.scan.SoonRepo
import app.flarebelt.scan.countdown
import app.flarebelt.scan.soonDay
import app.flarebelt.scan.soonList
import app.flarebelt.simkl.Simkl
import app.flarebelt.tmdb.Tmdb
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Widgets del teléfono (beta 86). Lo que muestra cada uno sale de lo que FlareBelt ya guarda:
 * - Ver a continuación: el próximo capítulo ya emitido y sin ver de cada serie que estás viendo en Simkl.
 * - Próximos episodios: la lista de Próximamente.
 * - Pelis sin ver: las pelis del disco que no viste.
 * - Pelis por venir: las de tu lista de Simkl (Plan to watch) que todavía no se estrenaron (fecha de TMDb).
 * A Simkl se le pide solo cuando la sincronización vio que algo cambió allá (o cada 12 horas).
 */
object Board {
    enum class Kind(@androidx.annotation.StringRes private val titleId: Int, @androidx.annotation.StringRes private val emptyId: Int) {
        NEXT(app.flarebelt.R.string.w_next, app.flarebelt.R.string.w_next_empty),
        SOON(app.flarebelt.R.string.w_soon, app.flarebelt.R.string.w_soon_empty),
        MOVIES(app.flarebelt.R.string.w_movies, app.flarebelt.R.string.w_movies_empty),
        COMING(app.flarebelt.R.string.w_coming, app.flarebelt.R.string.w_coming_empty);
        val title get() = app.flarebelt.t(titleId)
        val empty get() = app.flarebelt.t(emptyId)
    }

    /** Un renglón. [open]: clave de la ficha ("m…"/"t…") o un link. [mark]: clave para marcar vista (null = sin cuadrito). */
    data class Row(val id: String, val title: String, val sub: String, val right: String, val poster: String, val open: String, val mark: String?)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    private val dayMonth get() = DateTimeFormatter.ofPattern("d MMM yyyy", app.flarebelt.Lang.locale())
    private fun simklPoster(p: String) = if (p.isBlank() || p == "null") "" else "https://simkl.in/posters/${p}_m.webp"

    // ------------------------------------------------------------------ Desde Simkl

    /**
     * Lo llama la sincronización de Simkl. [changed]: Simkl avisó cambios (o es la primera vez).
     * [get] hace un GET con sesión y devuelve el JSON.
     */
    suspend fun pull(ctx: Context, changed: Boolean, get: suspend (String, Map<String, String>) -> JSONObject) {
        val p = prefs(ctx)
        if (!changed && System.currentTimeMillis() - p.getLong("pulledAt", 0) < 12 * 3600_000L) return
        // Ver a continuación.
        val next = JSONArray()
        for (type in listOf("shows", "anime")) {
            val full = get("/sync/all-items/$type/watching", mapOf("next_watch_info" to "yes"))
            val ids = get("/sync/all-items/$type/watching", mapOf("extended" to "ids_only"))
            val tmdb = HashMap<String, Long>()
            ids.optJSONArray(type)?.let { a ->
                for (i in 0 until a.length()) {
                    val o = a.optJSONObject(i)?.optJSONObject("show")?.optJSONObject("ids") ?: continue
                    val t = o.opt("tmdb")?.toString()?.toLongOrNull() ?: continue
                    tmdb[o.opt("simkl")?.toString().orEmpty()] = t
                }
            }
            val a = full.optJSONArray(type) ?: continue
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i) ?: continue
                if (o.optString("status", "watching") != "watching") continue
                val code = o.optString("next_to_watch").takeIf { it.isNotBlank() && it != "null" } ?: continue
                val show = o.optJSONObject("show") ?: continue
                val info = o.optJSONObject("next_to_watch_info")
                val m = Regex("""(?:S(\d+))?E(\d+)""").find(code)
                val season = info?.optInt("season", 0)?.takeIf { it > 0 } ?: m?.groupValues?.get(1)?.toIntOrNull() ?: 1
                val episode = info?.optInt("episode", 0)?.takeIf { it > 0 } ?: m?.groupValues?.get(2)?.toIntOrNull() ?: continue
                val simkl = show.optJSONObject("ids")?.opt("simkl")?.toString().orEmpty()
                next.put(JSONObject()
                    .put("title", show.optString("title"))
                    .put("poster", show.optString("poster"))
                    .put("simkl", simkl)
                    .put("tmdb", tmdb[simkl] ?: 0L)
                    .put("s", season).put("e", episode)
                    .put("seen", o.optInt("watched_episodes_count")).put("total", o.optInt("total_episodes_count"))
                    .put("last", o.optString("last_watched_at")))
            }
        }
        // Pelis por venir: las de Plan to watch con estreno de este año en adelante (o sin año).
        val list = get("/sync/all-items/movies/plantowatch", emptyMap())
        val listIds = get("/sync/all-items/movies/plantowatch", mapOf("extended" to "ids_only"))
        val tmdbM = HashMap<String, Long>()
        listIds.optJSONArray("movies")?.let { a ->
            for (i in 0 until a.length()) {
                val o = a.optJSONObject(i)?.optJSONObject("movie")?.optJSONObject("ids") ?: continue
                val t = o.opt("tmdb")?.toString()?.toLongOrNull() ?: continue
                tmdbM[o.opt("simkl")?.toString().orEmpty()] = t
            }
        }
        val year = LocalDate.now().year
        val dates = runCatching { JSONObject(p.getString("dates", "{}")!!) }.getOrDefault(JSONObject())
        val coming = JSONArray()
        var asked = 0
        list.optJSONArray("movies")?.let { a ->
            for (i in 0 until a.length()) {
                val mv = a.optJSONObject(i)?.optJSONObject("movie") ?: continue
                val y = mv.optInt("year", 0)
                if (y in 1 until year) continue
                val simkl = mv.optJSONObject("ids")?.opt("simkl")?.toString().orEmpty()
                val id = tmdbM[simkl] ?: continue
                // La fecha de TMDb se guarda y se vuelve a mirar cada semana.
                var d = dates.optJSONObject(id.toString())
                if ((d == null || System.currentTimeMillis() - d.optLong("at") > 7 * 86400_000L) && Tmdb.hasKey && asked < 40) {
                    asked++
                    runCatching { Tmdb.movie(id) }.getOrNull()?.let {
                        d = JSONObject().put("date", it.date).put("title", it.title).put("poster", it.poster).put("at", System.currentTimeMillis())
                        dates.put(id.toString(), d)
                    }
                }
                val date = d?.optString("date").orEmpty()
                coming.put(JSONObject()
                    .put("title", d?.optString("title")?.ifBlank { null } ?: mv.optString("title"))
                    .put("poster", d?.optString("poster")?.takeIf { it.isNotBlank() }?.let { Tmdb.poster(it, 154) } ?: simklPoster(mv.optString("poster")))
                    .put("tmdb", id).put("date", date))
            }
        }
        p.edit().putString("next", next.toString()).putString("coming", coming.toString()).putString("dates", dates.toString())
            .putLong("pulledAt", System.currentTimeMillis()).apply()
        Widgets.updateAll(ctx)
    }

    /** Se marcó desde el widget: sale de la lista ya, sin esperar a Simkl. */
    fun drop(ctx: Context, kind: Kind, id: String) {
        if (kind != Kind.NEXT) return
        val p = prefs(ctx)
        val a = runCatching { JSONArray(p.getString("next", "[]")) }.getOrDefault(JSONArray())
        val out = JSONArray()
        for (i in 0 until a.length()) a.optJSONObject(i)?.let { if (it.optString("simkl") != id) out.put(it) }
        p.edit().putString("next", out.toString()).apply()
    }

    // ------------------------------------------------------------------ Renglones

    suspend fun rows(ctx: Context, kind: Kind): List<Row> {
        val p = prefs(ctx)
        val titles = Library.dao.titlesNow().associateBy { it.key }
        fun poster(key: String, fallback: String) = titles[key]?.poster?.takeIf { it.isNotBlank() }?.let { Tmdb.poster(it, 154) } ?: fallback
        fun page(tmdb: Long, show: Boolean) = if (Simkl.hasId && tmdb > 0) Simkl.pageUrl(tmdb, show) else ""
        val today = LocalDate.now()
        return when (kind) {
            Kind.NEXT -> {
                val a = runCatching { JSONArray(p.getString("next", "[]")) }.getOrDefault(JSONArray())
                (0 until a.length()).mapNotNull { a.optJSONObject(it) }.sortedByDescending { it.optString("last") }.map { o ->
                    val tmdb = o.optLong("tmdb")
                    val key = "t$tmdb"
                    val s = o.optInt("s"); val e = o.optInt("e")
                    val count = if (o.optInt("total") > 0) " · ${o.optInt("seen")}/${o.optInt("total")}" else ""
                    Row(
                        id = o.optString("simkl"),
                        title = titles[key]?.title?.ifBlank { null } ?: o.optString("title"),
                        sub = "T%02d E%02d".format(s, e) + count,
                        right = "",
                        poster = poster(key, simklPoster(o.optString("poster"))),
                        open = if (key in titles) key else page(tmdb, true),
                        mark = if (tmdb > 0) "$key:$s:$e" else null,
                    )
                }
            }
            Kind.SOON -> {
                SoonRepo.init(ctx)
                val zone = ZoneId.systemDefault()
                val now = System.currentTimeMillis()
                // Beta 89: el mismo orden que la pantalla Próximamente (lo que sale antes primero, sin fecha al final).
                soonList(SoonRepo.items, now, zone).map { u ->
                    val key = "t${u.tmdbId}"
                    val announced = u.season > 0
                    val (n, unit) = countdown(u, now, zone)
                    Row(
                        id = "${u.tmdbId}:${u.season}:${u.episode}",
                        title = u.title,
                        sub = if (!announced) t(R.string.no_ep_announced_short)
                            else "T%02d E%02d".format(u.season, u.episode) + if (u.name.isNotBlank()) " · ${u.name}" else "",
                        right = if (announced && soonDay(u, zone) != null) "$n $unit".trim() else "",
                        poster = poster(key, if (u.poster.startsWith("http")) u.poster else Tmdb.poster(u.poster, 154)),
                        open = if (key in titles) key else page(u.tmdbId, true),
                        mark = null,
                    )
                }
            }
            Kind.MOVIES -> {
                val dao = Library.dao
                val excluded = dao.excluded().first().mapTo(HashSet()) { it.fingerprint }
                // Beta 90: la misma fecha que Recientes (la más vieja entre la peli y sus archivos = la de descarga).
                val added = HashMap<Long, Long>()
                val files = dao.filesNow().filter { it.fingerprint !in excluded }.associateBy { it.fingerprint }
                for (m in dao.matchesNow()) {
                    if (m.kind != "movie" || m.tmdbId <= 0) continue
                    val f = files[m.fingerprint] ?: continue
                    added.merge(m.tmdbId, f.addedAt) { x, y -> minOf(x, y) }
                }
                val seen = dao.watchesNow().filter { it.watched }.mapTo(HashSet()) { it.key }
                added.entries.filter { "m${it.key}" !in seen }.sortedByDescending { minOf(titles["m${it.key}"]?.addedAt?.takeIf { a -> a > 0 } ?: Long.MAX_VALUE, it.value) }.mapNotNull { (id, _) ->
                    val t = titles["m$id"] ?: return@mapNotNull null
                    Row(id = t.key, title = t.title, sub = t.releaseDate.take(4), right = "", poster = poster(t.key, ""), open = t.key, mark = t.key)
                }
            }
            Kind.COMING -> {
                val a = runCatching { JSONArray(p.getString("coming", "[]")) }.getOrDefault(JSONArray())
                (0 until a.length()).mapNotNull { a.optJSONObject(it) }.mapNotNull { o ->
                    val date = runCatching { LocalDate.parse(o.optString("date")) }.getOrNull()
                    if (date != null && !date.isAfter(today)) return@mapNotNull null
                    date to o
                }.sortedWith(compareBy(nullsLast()) { it.first }).map { (date, o) ->
                    val tmdb = o.optLong("tmdb")
                    val days = date?.let { ChronoUnit.DAYS.between(today, it) }
                    Row(
                        id = "m$tmdb",
                        title = o.optString("title"),
                        sub = date?.format(dayMonth) ?: t(R.string.no_release_date),
                        right = when (days) { null -> ""; 1L -> t(R.string.one_day); else -> t(R.string.days_n, days) },
                        poster = o.optString("poster"),
                        open = if ("m$tmdb" in titles) "m$tmdb" else page(tmdb, false),
                        mark = null,
                    )
                }
            }
        }
    }
}
