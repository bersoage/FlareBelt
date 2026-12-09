package app.flarebelt.simkl

import app.flarebelt.data.WatchRow
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.temporal.ChronoUnit

/*
 * Simkl (beta 24, docs/REQUISITOS.md §8): lo que se puede probar sin Android.
 * Claves de FlareBelt: peli "m<tmdb>", capítulo "t<tmdb>:<temporada>:<capítulo>" (Simkl usa los mismos números de TMDb).
 */

/** Un cambio de visto hecho en FlareBelt que falta subir. */
data class Pending(val key: String, val watched: Boolean, val at: Long)

/** IDs de una peli o serie de la biblioteca, para mandarle a Simkl. */
data class TitleIds(val tmdb: Long, val imdb: String = "")

/** Lo que dijo Simkl. [watched]: clave → cuándo se vio. [notWatched]: pelis que figuran pero no vistas. [shows]: series que vinieron con su lista completa de capítulos. */
data class Remote(
    val watched: Map<String, Long> = emptyMap(),
    val notWatched: Set<String> = emptySet(),
    val shows: Set<String> = emptySet(),
)

fun isoToMs(s: String?): Long = s?.takeIf { it.isNotBlank() && it != "null" }?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: 0L

fun msToIso(ms: Long): String = Instant.ofEpochMilli(ms).truncatedTo(ChronoUnit.SECONDS).toString()

/** TMDb de un objeto `ids` de Simkl (a veces viene como texto); si no está, por IMDb con lo que hay en la biblioteca. */
private fun tmdbOf(ids: JSONObject?, byImdb: Map<String, Long>): Long? {
    if (ids == null) return null
    ids.opt("tmdb")?.toString()?.toLongOrNull()?.takeIf { it > 0 }?.let { return it }
    return ids.optString("imdb").takeIf { it.isNotBlank() }?.let { byImdb[it] }
}

/**
 * Lee la respuesta de `/sync/all-items` (pelis, series y anime). Las pelis "completed" están vistas; las demás no.
 * De las series se toman los capítulos con `watched_at` (hace falta `extended=full&episode_watched_at=yes&include_all_episodes=yes`).
 */
fun parseAllItems(j: JSONObject, movieImdb: Map<String, Long>, showImdb: Map<String, Long>): Remote {
    val watched = HashMap<String, Long>()
    val notWatched = HashSet<String>()
    val shows = HashSet<String>()
    j.optJSONArray("movies")?.forEachObj { m ->
        val id = tmdbOf(m.optJSONObject("movie")?.optJSONObject("ids"), movieImdb) ?: return@forEachObj
        if (m.optString("status") == "completed") watched["m$id"] = isoToMs(m.optString("last_watched_at")).takeIf { it > 0 } ?: 1L
        else notWatched += "m$id"
    }
    for (kind in listOf("shows", "anime")) j.optJSONArray(kind)?.forEachObj { s ->
        val id = tmdbOf(s.optJSONObject("show")?.optJSONObject("ids"), showImdb) ?: return@forEachObj
        val seasons = s.optJSONArray("seasons") ?: return@forEachObj
        shows += "t$id"
        seasons.forEachObj { season ->
            val n = season.optInt("number", 1)
            season.optJSONArray("episodes")?.forEachObj { e ->
                val at = e.optString("watched_at")
                // Con include_all_episodes=yes vienen todos los vistos; un capítulo sin fecha cuenta como "hace mucho".
                if (e.has("watched_at") && at != "null") watched["t$id:$n:${e.optInt("number")}"] = isoToMs(at).takeIf { it > 0 } ?: 1L
                else if (!e.has("watched_at")) watched["t$id:$n:${e.optInt("number")}"] = 1L
            }
        }
    }
    return Remote(watched, notWatched, shows)
}

/** Próximamente (beta 32): IDs de TMDb de las series que se están viendo en Simkl (`/sync/all-items/shows/watching`). */
fun parseWatching(j: JSONObject, showImdb: Map<String, Long>): Set<Long> {
    val out = LinkedHashSet<Long>()
    for (kind in listOf("shows", "anime")) j.optJSONArray(kind)?.forEachObj { s ->
        if (s.optString("status", "watching") == "watching") tmdbOf(s.optJSONObject("show")?.optJSONObject("ids"), showImdb)?.let { out += it }
    }
    return out
}

/** Claves de lo que sigue en las listas de Simkl (respuesta con `extended=ids_only`), para ver qué se sacó. */
fun parseIds(j: JSONObject, movieImdb: Map<String, Long>, showImdb: Map<String, Long>): Set<String> {
    val out = HashSet<String>()
    j.optJSONArray("movies")?.forEachObj { m -> tmdbOf(m.optJSONObject("movie")?.optJSONObject("ids"), movieImdb)?.let { out += "m$it" } }
    for (kind in listOf("shows", "anime")) j.optJSONArray(kind)?.forEachObj { s ->
        tmdbOf(s.optJSONObject("show")?.optJSONObject("ids"), showImdb)?.let { out += "t$it" }
    }
    return out
}

/**
 * Qué cambiar en FlareBelt con lo que dijo Simkl. Gana el cambio más reciente: lo que todavía no se subió
 * ([pending]) es más nuevo que Simkl y no se toca. En la primera sincronización ([first]) no se desmarca nada:
 * lo visto acá que Simkl no tiene se sube.
 */
fun merge(remote: Remote, local: Map<String, WatchRow>, pending: Set<String>, first: Boolean, present: Set<String>? = null): List<WatchRow> {
    val out = ArrayList<WatchRow>()
    for ((key, at) in remote.watched) {
        if (key in pending) continue
        val l = local[key]
        if (l == null) out += WatchRow(key, watched = true, watchedAt = at)
        else if (!l.watched) out += l.copy(watched = true, watchedAt = at, position = 0)
    }
    if (first) return out
    fun unwatch(l: WatchRow) { out += l.copy(watched = false, watchedAt = 0) }
    for (l in local.values) {
        if (!l.watched || l.key in pending) continue
        val key = l.key
        val show = if (key.startsWith("t")) key.substringBefore(':') else null
        when {
            key in remote.notWatched -> unwatch(l)
            show != null && show in remote.shows && key !in remote.watched -> unwatch(l)
            present != null && (key.startsWith("m") || show != null) && (show ?: key) !in present -> unwatch(l)
        }
    }
    return out
}

/** Lo visto acá que Simkl no tiene (primera sincronización): se sube. */
fun toUpload(remote: Remote, local: Collection<WatchRow>): List<Pending> =
    local.filter { it.watched && (it.key.startsWith("m") || it.key.startsWith("t")) && it.key !in remote.watched }
        .map { Pending(it.key, true, it.watchedAt.takeIf { at -> at > 0 } ?: System.currentTimeMillis()) }

/**
 * Cuerpos para `/sync/history` (vistos) y `/sync/history/remove` (no vistos). Lo que no es peli ni capítulo
 * de TMDb ("Otros videos") no se manda. [ids] da los IDs de "m<id>" o "t<id>".
 */
fun historyBodies(items: List<Pending>, ids: (String) -> TitleIds?): Pair<JSONObject?, JSONObject?> {
    fun body(list: List<Pending>, withDate: Boolean): JSONObject? {
        val movies = JSONArray()
        val shows = LinkedHashMap<String, MutableMap<Int, JSONArray>>()
        for (p in list) {
            when {
                p.key.startsWith("m") -> {
                    val t = ids(p.key) ?: continue
                    movies.put(JSONObject().put("ids", idsJson(t)).also { if (withDate) it.put("watched_at", msToIso(p.at)) })
                }
                p.key.startsWith("t") && p.key.count { it == ':' } == 2 -> {
                    val (show, s, e) = p.key.split(':')
                    ids(show) ?: continue
                    val ep = JSONObject().put("number", e.toInt()).also { if (withDate) it.put("watched_at", msToIso(p.at)) }
                    shows.getOrPut(show) { LinkedHashMap() }.getOrPut(s.toInt()) { JSONArray() }.put(ep)
                }
            }
        }
        if (movies.length() == 0 && shows.isEmpty()) return null
        val j = JSONObject()
        if (movies.length() > 0) j.put("movies", movies)
        if (shows.isNotEmpty()) j.put("shows", JSONArray().also { arr ->
            for ((show, seasons) in shows) arr.put(
                JSONObject().put("ids", idsJson(ids(show)!!)).put("seasons", JSONArray().also { sa ->
                    for ((n, eps) in seasons) sa.put(JSONObject().put("number", n).put("episodes", eps))
                }),
            )
        })
        return j
    }
    // Por clave vale el último cambio.
    val last = items.groupBy { it.key }.map { (_, l) -> l.maxBy { it.at } }
    return body(last.filter { it.watched }, true) to body(last.filter { !it.watched }, false)
}

/** Cuerpo de `/scrobble/start|pause|stop`: peli o capítulo, con el porcentaje. */
fun scrobbleBody(key: String, progress: Double, ids: (String) -> TitleIds?): JSONObject? {
    val p = Math.round(progress.coerceIn(0.0, 100.0) * 100) / 100.0
    return when {
        key.startsWith("m") -> ids(key)?.let { JSONObject().put("progress", p).put("movie", JSONObject().put("ids", idsJson(it))) }
        key.startsWith("t") && key.count { it == ':' } == 2 -> {
            val (show, s, e) = key.split(':')
            ids(show)?.let {
                JSONObject().put("progress", p).put("show", JSONObject().put("ids", idsJson(it)))
                    .put("episode", JSONObject().put("season", s.toInt()).put("number", e.toInt()))
            }
        }
        else -> null
    }
}

/**
 * Beta 33: lo que está en el disco ([onDisk], claves "m<id>"/"t<id>") y Simkl no tiene en ninguna lista ([inSimkl]).
 * No va lo que ya tiene algo visto acá (eso viaja como historial) ni lo que ya se mandó una vez ([sent]):
 * si lo sacás de Simkl a propósito, no vuelve.
 */
fun missingInSimkl(onDisk: Set<String>, inSimkl: Set<String>, watchedLocal: Set<String>, sent: Set<String>): List<String> =
    onDisk.filter { (it.startsWith("m") || it.startsWith("t")) && it !in inSimkl && it !in watchedLocal && it !in sent }.sorted()

/** Cuerpo de `/sync/add-to-list`: todo a [list] ("plantowatch"). Null si no hay nada con IDs. */
fun addToListBody(keys: List<String>, ids: (String) -> TitleIds?, list: String = "plantowatch"): JSONObject? {
    val movies = JSONArray()
    val shows = JSONArray()
    for (k in keys) {
        val t = ids(k) ?: continue
        val o = JSONObject().put("to", list).put("ids", idsJson(t))
        if (k.startsWith("m")) movies.put(o) else shows.put(o)
    }
    if (movies.length() == 0 && shows.length() == 0) return null
    return JSONObject().apply { if (movies.length() > 0) put("movies", movies); if (shows.length() > 0) put("shows", shows) }
}

/** Beta 42: una pausa guardada en Simkl (desde cualquier dispositivo). [progress] en %, [at] cuándo se pausó. */
data class Paused(val key: String, val progress: Double, val at: Long)

/** Lee `GET /sync/playback` (pelis, capítulos de series y de anime). */
fun parsePlayback(a: JSONArray, movieImdb: Map<String, Long>, showImdb: Map<String, Long>): List<Paused> {
    val out = ArrayList<Paused>()
    a.forEachObj { p ->
        val at = isoToMs(p.optString("paused_at"))
        val progress = p.optDouble("progress", 0.0)
        val key = when (p.optString("type")) {
            "movie" -> tmdbOf(p.optJSONObject("movie")?.optJSONObject("ids"), movieImdb)?.let { "m$it" }
            "episode" -> {
                val show = p.optJSONObject("show") ?: p.optJSONObject("anime")
                val e = p.optJSONObject("episode")
                val id = tmdbOf(show?.optJSONObject("ids"), showImdb)
                if (id == null || e == null || !e.has("number")) null else "t$id:${e.optInt("season", 1)}:${e.optInt("number")}"
            }
            else -> null
        }
        if (key != null && at > 0 && progress > 0) out += Paused(key, progress, at)
    }
    return out
}

/**
 * Qué posiciones traer de Simkl: solo si la pausa de allá es más nueva que lo último reproducido acá (con un minuto
 * de margen: la pausa que mandó FlareBelt misma vuelve con casi la misma hora) y no se terminó de ver después.
 * Hace falta saber cuánto dura ([durations] o lo guardado): el % de Simkl se pasa a milisegundos.
 */
fun applyPlayback(list: List<Paused>, local: Map<String, WatchRow>, durations: Map<String, Long>): List<WatchRow> {
    val out = ArrayList<WatchRow>()
    for (p in list.groupBy { it.key }.map { (_, l) -> l.maxBy { it.at } }) {
        val w = local[p.key] ?: WatchRow(p.key)
        val dur = w.duration.takeIf { it > 0 } ?: durations[p.key] ?: continue
        if (dur <= 0 || p.at <= w.lastPlayed + 60_000) continue
        if (w.watched && w.watchedAt >= p.at) continue
        val pos = (dur * p.progress.coerceIn(0.0, 100.0) / 100).toLong()
        if (pos < 60_000) continue
        out += w.copy(position = pos, duration = dur, lastPlayed = p.at)
    }
    return out
}

private fun idsJson(t: TitleIds) = JSONObject().put("tmdb", t.tmdb).also { if (t.imdb.isNotBlank()) it.put("imdb", t.imdb) }

private inline fun JSONArray.forEachObj(f: (JSONObject) -> Unit) {
    for (i in 0 until length()) optJSONObject(i)?.let(f)
}

/**
 * Beta 108: puntajes personales (`/sync/ratings/{type}/1,…,10`): clave de FlareBelt → estrellas (1 a 10).
 * Pelis "m<tmdb>"; series y anime "t<tmdb>". Lo que no está en la biblioteca (sin TMDb ni IMDb conocido) se descarta.
 */
fun parseRatings(j: JSONObject, movieImdb: Map<String, Long>, showImdb: Map<String, Long>): Map<String, Int> {
    val out = HashMap<String, Int>()
    fun stars(o: JSONObject) = o.optInt("user_rating", 0).takeIf { it in 1..10 }
    j.optJSONArray("movies")?.forEachObj { m ->
        val r = stars(m) ?: return@forEachObj
        tmdbOf(m.optJSONObject("movie")?.optJSONObject("ids"), movieImdb)?.let { out["m$it"] = r }
    }
    for (kind in listOf("shows", "anime")) j.optJSONArray(kind)?.forEachObj { s ->
        val r = stars(s) ?: return@forEachObj
        tmdbOf(s.optJSONObject("show")?.optJSONObject("ids"), showImdb)?.let { out["t$it"] = r }
    }
    return out
}

/**
 * Beta 115: puntajes puestos en FlareBelt para subir a Simkl (`POST /sync/ratings` y `/sync/ratings/remove`).
 * [pending]: clave ("m<tmdb>" o "t<tmdb>") → estrellas 1 a 10, o 0 para sacarlo. Devuelve (poner, sacar).
 */
fun ratingBodies(pending: Map<String, Int>, ids: (String) -> TitleIds?): Pair<JSONObject?, JSONObject?> {
    val addM = JSONArray(); val addS = JSONArray(); val remM = JSONArray(); val remS = JSONArray()
    for ((k, r) in pending) {
        if (k.contains(':') || !(k.startsWith("m") || k.startsWith("t"))) continue
        val t = ids(k) ?: continue
        val o = JSONObject().put("ids", idsJson(t))
        val movie = k.startsWith("m")
        when {
            r in 1..10 -> (if (movie) addM else addS).put(o.put("rating", r))
            r == 0 -> (if (movie) remM else remS).put(o)
        }
    }
    fun body(m: JSONArray, s: JSONArray): JSONObject? =
        if (m.length() + s.length() == 0) null
        else JSONObject().apply { if (m.length() > 0) put("movies", m); if (s.length() > 0) put("shows", s) }
    return body(addM, addS) to body(remM, remS)
}
