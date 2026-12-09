package app.flarebelt.simkl

import kotlinx.coroutines.flow.first
import app.flarebelt.ui.Aviso
import android.content.Context
import app.flarebelt.widget.Board
import app.flarebelt.widget.Widgets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.BuildConfig
import app.flarebelt.scan.Library
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Simkl (beta 24, docs/REQUISITOS.md §8 y docs/ARQUITECTURA.md "Simkl"). AUTH V2:
 * - Login con código de dispositivo (`/oauth2/device`): la tele muestra un código y se aprueba desde el teléfono.
 *   Sin `client_secret` (la app se registra como "TV, devices & command line"); el `client_id` es público.
 * - El token dura 7 días y se renueva solo con el de refresco (180 días). Si Simkl lo rechaza, se avisa.
 * - Sincronización en dos fases: `/sync/activities` y, si algo cambió, `/sync/all-items?date_from=…`.
 * - Lo que se marca acá va a una cola y se sube en lote (`/sync/history`, `/sync/history/remove`).
 * - Reproducción: `/scrobble/start` al abrir y `/scrobble/pause` al volver sin terminar. Vista según el umbral
 *   propio (no el 80% de Simkl): se sube como historial.
 * Límites: 1 POST y 10 GET por segundo; se va de a uno.
 */
object Simkl {
    private const val API = "https://api.simkl.com"
    val clientId: String get() = BuildConfig.SIMKL_CLIENT_ID
    val hasId get() = clientId.isNotBlank()

    private lateinit var app: Context
    val ready get() = ::app.isInitialized
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs get() = app.getSharedPreferences("simkl", Context.MODE_PRIVATE)
    private val syncLock = Mutex()

    var connected by mutableStateOf(false); private set
    /** Qué está pasando, para Ajustes ("Sincronizando…", "Simkl no responde…"). */
    var status by mutableStateOf<String?>(null); private set
    var lastSync by mutableStateOf(0L); private set
    var syncing by mutableStateOf(false); private set
    /** Cada cuánto traer cambios de Simkl, en minutos (beta 31): 10 (también al entrar), 30, 60 o 0 = solo a mano. */
    var every by mutableStateOf(10); private set

    fun chooseEvery(v: Int) { every = v; prefs.edit().putInt("every", v).apply() }

    /** Login en curso: el código a mostrar y hasta cuándo vale. */
    data class Login(val code: String, val url: String, val urlComplete: String, val until: Long)
    var login by mutableStateOf<Login?>(null); private set
    private var loginJob: Job? = null

    fun init(ctx: Context) {
        app = ctx.applicationContext
        connected = hasId && prefs.getString("refresh", "").orEmpty().isNotBlank()
        lastSync = prefs.getLong("lastSync", 0)
        every = prefs.getInt("every", 10)
        Ratings.load(ctx)
        if (prefs.getBoolean("reconnect", false)) status = "Simkl cortó la sesión: tocá «Conectar con Simkl» otra vez."
    }

    // ------------------------------------------------------------------ HTTP

    private class Reply(val code: Int, val body: String) {
        fun json() = runCatching { JSONObject(body) }.getOrDefault(JSONObject())
    }

    private val rate = Mutex()
    private var lastPost = 0L
    private var lastGet = 0L

    private fun enc(m: Map<String, String>) = m.entries.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }

    /** Un pedido, respetando los límites (1 POST/s, 10 GET/s). */
    private suspend fun http(method: String, path: String, query: Map<String, String> = emptyMap(), json: JSONObject? = null, form: Map<String, String>? = null, token: String? = null): Reply {
        rate.withLock {
            val now = System.currentTimeMillis()
            val wait = if (method == "GET") lastGet + 120 - now else lastPost + 1100 - now
            if (wait > 0) delay(wait)
            if (method == "GET") lastGet = System.currentTimeMillis() else lastPost = System.currentTimeMillis()
        }
        val q = query + mapOf("client_id" to clientId, "app-name" to "flarebelt", "app-version" to BuildConfig.VERSION_CODE.toString())
        val c = URL("$API$path?${enc(q)}").openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", "flarebelt/${BuildConfig.VERSION_CODE}")
            c.setRequestProperty("Accept", "application/json")
            if (token != null) c.setRequestProperty("Authorization", "Bearer $token")
            val body = json?.toString() ?: form?.let { enc(it) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", if (json != null) "application/json" else "application/x-www-form-urlencoded")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return Reply(code, text)
        } finally {
            c.disconnect()
        }
    }

    /** Pedido con la sesión del usuario: renueva el token si está por vencer o si Simkl contesta 401 (una vez). */
    private suspend fun authed(method: String, path: String, query: Map<String, String> = emptyMap(), json: JSONObject? = null): Reply {
        var token = token() ?: throw IOException("Sin sesión de Simkl")
        var r = http(method, path, query, json, token = token)
        if (r.code == 401) {
            token = refresh() ?: throw IOException("Simkl cortó la sesión")
            r = http(method, path, query, json, token = token)
        }
        if (r.code == 401) { lost(); throw IOException("Simkl cortó la sesión") }
        if (r.code >= 400) throw IOException("Simkl contestó ${r.code}")
        return r
    }

    private val tokenLock = Mutex()

    private suspend fun token(): String? = tokenLock.withLock {
        val access = prefs.getString("access", "").orEmpty()
        if (access.isBlank()) return@withLock null
        // Se renueva un día antes de que venza.
        if (prefs.getLong("expiresAt", 0) - System.currentTimeMillis() < 24 * 3600_000L) refreshLocked() ?: access else access
    }

    private suspend fun refresh(): String? = tokenLock.withLock { refreshLocked() }

    /** Renueva el token de acceso (el de refresco no cambia). Un solo dueño: este objeto. */
    private suspend fun refreshLocked(): String? {
        val rt = prefs.getString("refresh", "").orEmpty().ifBlank { return null }
        val r = runCatching { http("POST", "/oauth2/token", form = mapOf("grant_type" to "refresh_token", "client_id" to clientId, "refresh_token" to rt)) }.getOrNull() ?: return null
        if (r.code == 400 || r.code == 401) { lost(); return null }
        if (r.code >= 400) return null
        saveTokens(r.json())
        return prefs.getString("access", null)
    }

    private fun saveTokens(j: JSONObject) {
        prefs.edit()
            .putString("access", j.optString("access_token"))
            .putString("refresh", j.optString("refresh_token").ifBlank { prefs.getString("refresh", "") })
            .putLong("expiresAt", System.currentTimeMillis() + j.optLong("expires_in", 7 * 24 * 3600L) * 1000)
            .putBoolean("reconnect", false)
            .apply()
    }

    /** Simkl no acepta más la sesión (la revocaron o venció): se avisa, no se desconecta en silencio. */
    private fun lost() {
        prefs.edit().remove("access").remove("refresh").putBoolean("reconnect", true).apply()
        connected = false
        status = "Simkl cortó la sesión: tocá «Conectar con Simkl» otra vez. Lo marcado mientras tanto queda guardado y se sube al volver."
    }

    // ------------------------------------------------------------------ Login

    fun startLogin() {
        if (!hasId || loginJob?.isActive == true) return
        loginJob = scope.launch {
            status = null
            val r = runCatching { http("POST", "/oauth2/device", form = mapOf("client_id" to clientId, "scope" to "media:read media:write")) }
                .getOrElse { status = "Simkl no responde (${it.message}). Probá de nuevo."; return@launch }
            val j = r.json()
            if (r.code >= 400 || !j.has("device_code")) {
                status = if (r.code == 401) "Simkl no reconoce esta app (client_id de AUTH V2)." else "Simkl contestó ${r.code}. Probá de nuevo."
                return@launch
            }
            val device = j.getString("device_code")
            var interval = j.optLong("interval", 5).coerceAtLeast(5) * 1000
            // Nuestro propio límite (Simkl no avisa si el usuario dice que no): 10 minutos.
            val until = System.currentTimeMillis() + minOf(j.optLong("expires_in", 900), 600) * 1000
            login = Login(j.optString("user_code"), j.optString("verification_uri", "https://simkl.com/pin"), j.optString("verification_uri_complete"), until)
            try {
                while (System.currentTimeMillis() < until) {
                    delay(interval)
                    val p = runCatching {
                        http("POST", "/oauth2/token", form = mapOf("grant_type" to "urn:ietf:params:oauth:grant-type:device_code", "client_id" to clientId, "device_code" to device))
                    }.getOrNull() ?: continue
                    val pj = p.json()
                    if (p.code < 400 && pj.has("access_token")) {
                        saveTokens(pj)
                        connected = true
                        if (!pj.optString("scope").contains("media:write")) status = "Ojo: Simkl dio permiso solo para leer; lo que marques acá no se va a subir."
                        prefs.edit().remove("snapshot").apply()
                        login = null
                        runCatching { Widgets.updateAll(app) }
                        sync(force = true)
                        return@launch
                    }
                    when (pj.optString("error")) {
                        "slow_down" -> interval += 5000
                        "expired_token" -> break
                        "invalid_client" -> { status = "Simkl no reconoce esta app (client_id de AUTH V2)."; break }
                    }
                }
                if (!connected && status == null) status = "Se venció el código. Tocá «Conectar con Simkl» para pedir otro."
            } finally {
                login = null
            }
        }
    }

    fun cancelLogin() { loginJob?.cancel(); login = null }

    fun disconnect() = scope.launch {
        val rt = prefs.getString("refresh", "").orEmpty()
        if (rt.isNotBlank()) runCatching { http("POST", "/oauth2/revoke", form = mapOf("client_id" to clientId, "token" to rt)) }
        prefs.edit().clear().apply()
        Ratings.clear()
        connected = false
        lastSync = 0
        status = "Desconectado de Simkl. Lo visto queda en FlareBelt."
        runCatching { Widgets.updateAll(app) }
    }

    // ------------------------------------------------------------------ Cola y subida

    private fun queue(): MutableList<Pending> {
        val a = runCatching { JSONArray(prefs.getString("queue", "[]")) }.getOrDefault(JSONArray())
        return (0 until a.length()).mapTo(ArrayList()) { i -> a.getJSONObject(i).let { Pending(it.getString("k"), it.getBoolean("w"), it.getLong("t")) } }
    }

    private fun saveQueue(q: List<Pending>) {
        val a = JSONArray()
        q.forEach { a.put(JSONObject().put("k", it.key).put("w", it.watched).put("t", it.at)) }
        prefs.edit().putString("queue", a.toString()).apply()
    }

    private val queueLock = Any()

    /** FlareBelt marcó algo visto o no visto: a la cola y, si hay internet, se sube. */
    fun changed(key: String, watched: Boolean, at: Long) {
        if (!hasId || !(key.startsWith("m") || key.startsWith("t"))) return
        // Sin sesión también se guarda: se sube al conectar.
        synchronized(queueLock) { saveQueue(queue().filter { it.key != key } + Pending(key, watched, at)) }
        if (connected) scope.launch { runCatching { flush() } }
    }

    /** Marcar en bloque (beta 26): todo a la cola de una vez y un solo envío. */
    fun changedMany(items: List<Pending>) {
        val ok = items.filter { it.key.startsWith("m") || it.key.startsWith("t") }
        if (!hasId || ok.isEmpty()) return
        val keys = ok.map { it.key }.toSet()
        synchronized(queueLock) { saveQueue(queue().filter { it.key !in keys } + ok) }
        if (connected) scope.launch { runCatching { flush() } }
    }

    private suspend fun ids(key: String): TitleIds? {
        val t = Library.dao.title(key) ?: return null
        return TitleIds(t.tmdbId, t.imdbId)
    }

    /** Sube lo que está en la cola, en lote. Si falla, queda para la próxima. */
    private suspend fun flush() {
        val q = synchronized(queueLock) { queue() }
        if (q.isEmpty()) return
        val known = HashMap<String, TitleIds?>()
        for (p in q) { val k = p.key.substringBefore(':'); if (k !in known) known[k] = ids(k) }
        val (add, remove) = historyBodies(q) { known[it] }
        if (add != null) authed("POST", "/sync/history", json = add)
        if (remove != null) authed("POST", "/sync/history/remove", json = remove)
        // Lo subido sale de la cola (lo que se marcó mientras tanto queda).
        synchronized(queueLock) { saveQueue(queue().filter { n -> q.none { it.key == n.key && it.at == n.at } }) }
    }

    /** Beta 115: puntuaste en la ficha. Si hay sesión se sube ya; si no, al conectar o en la próxima sincronización. */
    fun rated() { if (connected) scope.launch { runCatching { flushRatings() } } }

    private val rateLock = Mutex()

    private suspend fun flushRatings() = rateLock.withLock {
        val p = Ratings.pendingNow()
        if (p.isEmpty()) return@withLock
        val known = p.keys.associateWith { ids(it) }
        val (add, remove) = ratingBodies(p) { known[it] }
        if (add != null) authed("POST", "/sync/ratings", json = add)
        if (remove != null) authed("POST", "/sync/ratings/remove", json = remove)
        Ratings.sent(p)
    }

    // ------------------------------------------------------------------ Reproducción

    /** Abrió el reproductor: a Simkl, "estoy viendo esto" desde [progress] %. */
    fun playing(key: String, progress: Double) = scrobble("/scrobble/start", key, progress)

    /** Volvió sin terminar: queda como pausa en Simkl (para retomar desde otro lado). Por debajo del 80% de Simkl. */
    fun paused(key: String, progress: Double) = scrobble("/scrobble/pause", key, minOf(progress, 79.0))

    private fun scrobble(path: String, key: String, progress: Double) {
        if (!connected) return
        scope.launch {
            runCatching {
                val title = key.substringBefore(':')
                val t = ids(title)
                scrobbleBody(key, progress) { if (it == title) t else null }?.let { authed("POST", path, json = it) }
            }
        }
    }

    /**
     * Beta 33: lo que está en el disco y Simkl no tiene en ninguna lista va a «Plan to watch», todo junto.
     * Se revisa si cambió lo del disco o cada 6 horas. Lo ya mandado no se vuelve a mandar (si lo sacás de Simkl, no vuelve).
     */
    private suspend fun addMissing(movieImdb: Map<String, Long>, showImdb: Map<String, Long>) {
        val dao = Library.dao
        val excluded = dao.excluded().first().mapTo(HashSet()) { it.fingerprint }
        val present = dao.filesNow().mapTo(HashSet()) { it.fingerprint } - excluded
        val onDisk = dao.matchesNow().filter { it.fingerprint in present && it.tmdbId > 0 }.mapNotNull {
            when (it.kind) { "movie" -> "m${it.tmdbId}"; "episode" -> "t${it.tmdbId}"; else -> null }
        }.toSortedSet()
        val hash = onDisk.hashCode()
        if (hash == prefs.getInt("diskHash", 0) && System.currentTimeMillis() - prefs.getLong("listCheck", 0) < 6 * 3600_000L) return
        val inSimkl = parseIds(authed("GET", "/sync/all-items", mapOf("extended" to "ids_only")).json(), movieImdb, showImdb)
        val watched = dao.watchesNow().mapTo(HashSet()) { it.key.substringBefore(':') }
        val sent = prefs.getStringSet("sentToList", emptySet()).orEmpty()
        val missing = missingInSimkl(onDisk, inSimkl, watched, sent)
        var added = 0
        for (chunk in missing.chunked(50)) {
            val known = chunk.associateWith { ids(it) }
            addToListBody(chunk, { known[it] })?.let { authed("POST", "/sync/add-to-list", json = it) }
            // Se anota aunque Simkl no lo encuentre, así no se reintenta en cada sincronización.
            prefs.edit().putStringSet("sentToList", prefs.getStringSet("sentToList", emptySet()).orEmpty() + chunk).apply()
            added += known.values.count { it != null }
        }
        prefs.edit().putInt("diskHash", hash).putLong("listCheck", System.currentTimeMillis()).apply()
        if (added > 0) Aviso.show("Se agregaron $added a tu lista de Simkl (Plan to watch)")
    }

    /** Próximamente (beta 32): las series que estás viendo en Simkl (IDs de TMDb). Vacío si no hay sesión. */
    suspend fun watchingShows(): Set<Long> {
        if (!connected) return emptySet()
        val showImdb = Library.dao.titlesNow().filter { it.type == "tv" && it.imdbId.isNotBlank() }.associate { it.imdbId to it.tmdbId }
        val out = LinkedHashSet<Long>()
        for (type in listOf("shows", "anime")) {
            runCatching { out += parseWatching(authed("GET", "/sync/all-items/$type/watching").json(), showImdb) }
        }
        return out
    }

    // ------------------------------------------------------------------ Sincronización

    /**
     * Al entrar a la app y cada 10 minutos con la app abierta (beta 30), como mucho una vez por minuto.
     * Es liviano: primero solo /sync/activities, y baja datos únicamente si algo cambió en Simkl.
     */
    fun syncSoon() {
        if (!connected || every == 0) return
        val wait = if (every <= 10) 60_000L else every * 60_000L - 30_000L
        if (System.currentTimeMillis() - lastSync > wait) scope.launch { sync(force = false) }
    }

    fun syncNow() { if (connected) scope.launch { sync(force = true) } }

    private suspend fun sync(force: Boolean) {
        if (!syncLock.tryLock()) return
        syncing = true
        try {
            if (!force && System.currentTimeMillis() - lastSync < 60_000L) return
            status = "Sincronizando con Simkl…"
            runCatching { flush() }
            val act = authed("GET", "/sync/activities").json()
            val prev = prefs.getString("snapshot", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
            val titles = Library.dao.titlesNow()
            val movieImdb = titles.filter { it.type == "movie" && it.imdbId.isNotBlank() }.associate { it.imdbId to it.tmdbId }
            val showImdb = titles.filter { it.type == "tv" && it.imdbId.isNotBlank() }.associate { it.imdbId to it.tmdbId }
            val local = Library.dao.watchesNow().associateBy { it.key }
            val pending = synchronized(queueLock) { queue() }.map { it.key }.toSet()
            val episodes = mapOf("extended" to "full", "episode_watched_at" to "yes", "include_all_episodes" to "yes")
            if (prev == null) {
                // Primera vez: todo, de a un tipo por vez.
                var remote = Remote()
                for (type in listOf("movies", "shows", "anime")) {
                    val r = parseAllItems(authed("GET", "/sync/all-items/$type", if (type == "movies") emptyMap() else episodes).json(), movieImdb, showImdb)
                    remote = Remote(remote.watched + r.watched, remote.notWatched + r.notWatched, remote.shows + r.shows)
                }
                merge(remote, local, pending, first = true).forEach { Library.dao.putWatch(it) }
                // Lo visto acá que Simkl no tenía, se sube.
                val up = toUpload(remote, local.values).filter { it.key !in pending }
                if (up.isNotEmpty()) {
                    synchronized(queueLock) { saveQueue(queue() + up) }
                    flush()
                }
            } else if (act.optString("all") != prev.optString("all")) {
                val from = prev.optString("all")
                val remote = parseAllItems(authed("GET", "/sync/all-items", episodes + ("date_from" to from)).json(), movieImdb, showImdb)
                val removed = listOf("movies", "tv_shows", "anime").any {
                    act.optJSONObject(it)?.optString("removed_from_list") != prev.optJSONObject(it)?.optString("removed_from_list")
                }
                val present = if (removed) parseIds(authed("GET", "/sync/all-items", mapOf("extended" to "ids_only")).json(), movieImdb, showImdb) else null
                merge(remote, local, pending, first = false, present = present).forEach { Library.dao.putWatch(it) }
            }
            runCatching { addMissing(movieImdb, showImdb) }
            // Widgets del teléfono (beta 86): solo si Simkl avisó cambios (o cada 12 h).
            val changed = prev == null || act.optString("all") != prev.optString("all")
            runCatching { Board.pull(app, changed) { path, q -> authed("GET", path, q).json() } }
            runCatching { pullPlayback(movieImdb, showImdb) }
            // Beta 115: primero sube lo puntuado acá, después baja lo de Simkl.
            runCatching { flushRatings() }
            runCatching { pullRatings(act, prev, movieImdb, showImdb) }
            prefs.edit().putString("snapshot", act.toString()).putLong("lastSync", System.currentTimeMillis()).apply()
            lastSync = System.currentTimeMillis()
            status = null
        } catch (e: Exception) {
            if (connected) status = "Simkl no responde (${e.message}). Se reintenta solo; lo marcado queda en cola."
        } finally {
            syncing = false
            syncLock.unlock()
        }
    }

    /**
     * Beta 42: retomar donde lo dejaste en otro dispositivo. Las pausas de Simkl más nuevas que lo de acá
     * pasan a ser la posición de «Retomar» (y aparecen en Empezadas).
     */
    private suspend fun pullPlayback(movieImdb: Map<String, Long>, showImdb: Map<String, Long>) {
        val r = authed("GET", "/sync/playback")
        val arr = runCatching { org.json.JSONArray(r.body) }.getOrNull() ?: return
        val list = parsePlayback(arr, movieImdb, showImdb)
        if (list.isEmpty()) return
        val dao = Library.dao
        val dur = dao.techs().first().associate { it.fingerprint to it.durationMs }
        val durations = HashMap<String, Long>()
        for (m in dao.matchesNow()) {
            val d = dur[m.fingerprint]?.takeIf { it > 0 } ?: continue
            val key = when (m.kind) { "movie" -> "m${m.tmdbId}"; "episode" -> "t${m.tmdbId}:${m.season}:${m.episode}"; else -> continue }
            durations.merge(key, d) { a, b -> maxOf(a, b) }
        }
        val upd = applyPlayback(list, dao.watchesNow().associateBy { it.key }, durations)
        if (upd.isNotEmpty()) dao.putWatches(upd)
    }

    /**
     * Beta 108: tus puntajes. Se bajan enteros (son pocos) la primera vez, cuando Simkl avisa que cambió alguno
     * (`rated_at` de /sync/activities) o cada 6 horas (por si entraron a la biblioteca pelis que ya tenían puntaje).
     */
    private suspend fun pullRatings(act: JSONObject, prev: JSONObject?, movieImdb: Map<String, Long>, showImdb: Map<String, Long>) {
        val changed = prev == null || Ratings.pulledAt == 0L || System.currentTimeMillis() - Ratings.pulledAt > 6 * 3600_000L ||
            listOf("movies", "tv_shows", "anime").any { act.optJSONObject(it)?.optString("rated_at") != prev.optJSONObject(it)?.optString("rated_at") }
        if (!changed) return
        val all = HashMap<String, Int>()
        for (type in listOf("movies", "shows", "anime")) {
            val r = authed("GET", "/sync/ratings/$type/1,2,3,4,5,6,7,8,9,10")
            // Si una falla no se pisa lo guardado (mejor viejo que vacío).
            if (r.code != 200) return
            all += parseRatings(r.json(), movieImdb, showImdb)
        }
        Ratings.save(all)
    }

    /** Página de Simkl de una peli o serie (obligatorio por las reglas de Simkl). */
    fun pageUrl(tmdbId: Long, show: Boolean): String =
        "$API/redirect?" + enc(
            mapOf("to" to "simkl", "tmdb" to tmdbId.toString()) + (if (show) mapOf("type" to "show") else emptyMap()) +
                mapOf("client_id" to clientId, "app-name" to "flarebelt", "app-version" to BuildConfig.VERSION_CODE.toString()),
        )
}
