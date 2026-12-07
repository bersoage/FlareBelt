package app.flarebelt.scan

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Beta 68: subtítulos online de OpenSubtitles.com (como NOVA, docs/NOVA-REFERENCIA.md).
 * - La clave es de la app (una sola, secreto de GitHub). Cada uno entra con SU cuenta: 20 por día gratis, 1000 VIP.
 *   Sin cuenta, 5 por día (por IP).
 * - Busca por la ficha de TMDb (serie: temporada y capítulo) y por la huella del archivo (moviehash); sin ficha, por el nombre.
 * - Se guarda al lado del video como «Peli.es.srt» (con prueba real de escritura). Si la carpeta no deja escribir, en
 *   Documentos/FlareBelt/Subtitulos con el mismo nombre, y se anota de qué video es (por la huella): así el reproductor
 *   lo recibe igual aunque el video esté en otro lado.
 */
object OpenSubs {
    private const val API = "https://api.opensubtitles.com/api/v1/"
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("opensubtitles", Context.MODE_PRIVATE)
    /** Huella → archivos en Documentos («nombre|idioma», separados por «\n»). */
    private val saved get() = app.getSharedPreferences("subs_online", Context.MODE_PRIVATE)

    var user by mutableStateOf(""); private set
    var hasPassword by mutableStateOf(false); private set
    /** Lo último que se supo de la cuenta («Te quedan 18 descargas hoy», «Usuario o contraseña mal»…). */
    var status by mutableStateOf(""); private set
    /** Cuántos se guardaron en esta sesión: la ficha lo mira para releer sus subtítulos externos. */
    var saves by mutableStateOf(0); private set

    val configured get() = BuildConfig.OPENSUBTITLES_API_KEY.isNotBlank()

    private var token: String? = null
    private var tokenAt = 0L
    private var base = API

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        user = prefs.getString("usuario", "") ?: ""
        hasPassword = !prefs.getString("clave", "").isNullOrEmpty()
        status = prefs.getString("estado", "") ?: ""
    }

    fun changeUser(u: String) { user = u.trim(); prefs.edit().putString("usuario", user).apply(); logout() }
    fun changePassword(p: String) { hasPassword = p.isNotEmpty(); prefs.edit().putString("clave", p).apply(); logout() }
    private fun logout() { token = null; base = API; note("") }
    private fun note(s: String) { status = s; prefs.edit().putString("estado", s).apply() }

    class Failure(msg: String) : IOException(msg)

    data class Result(
        val fileId: Long,
        val lang: String,
        val release: String,
        val downloads: Int,
        val exact: Boolean,
        val trusted: Boolean,
        val hearingImpaired: Boolean,
    )

    // ---------- HTTP ----------

    private fun call(method: String, path: String, body: JSONObject? = null, auth: Boolean = true): Pair<Int, JSONObject> {
        val c = URL(if (path.startsWith("http")) path else base + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("Api-Key", BuildConfig.OPENSUBTITLES_API_KEY)
            c.setRequestProperty("User-Agent", "FlareBelt v${BuildConfig.BETA}")
            c.setRequestProperty("Accept", "application/json")
            if (auth) token?.let { c.setRequestProperty("Authorization", "Bearer $it") }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to (runCatching { JSONObject(text) }.getOrNull() ?: JSONObject().put("message", text.take(200)))
        } finally { c.disconnect() }
    }

    /** Entra con la cuenta guardada (si hay). El token dura 24 h. */
    private fun login() {
        val pass = prefs.getString("clave", "") ?: ""
        if (user.isBlank() || pass.isEmpty()) return
        if (token != null && System.currentTimeMillis() - tokenAt < 23 * 3600_000L) return
        val (code, j) = call("POST", API + "login", JSONObject().put("username", user).put("password", pass), auth = false)
        when (code) {
            200 -> {
                token = j.optString("token").ifBlank { null }
                tokenAt = System.currentTimeMillis()
                j.optString("base_url").takeIf { it.isNotBlank() }?.let { base = "https://$it/api/v1/" }
                j.optJSONObject("user")?.let { u ->
                    note("Conectado como $user · ${u.optInt("allowed_downloads")} descargas por día" + if (u.optBoolean("vip")) " (VIP)" else "")
                }
            }
            401, 400 -> { note("Usuario o contraseña mal."); throw Failure("OpenSubtitles no aceptó el usuario o la contraseña (Ajustes › Subtítulos online).") }
            else -> throw Failure("OpenSubtitles no responde ($code). Probá más tarde.")
        }
    }

    // ---------- Buscar ----------

    /** Busca para la huella [fp] en los idiomas [langs]. Primero los que coinciden con el archivo exacto. */
    suspend fun search(fp: String, langs: List<String>): List<Result> = withContext(Dispatchers.IO) {
        if (!configured) throw Failure("Esta versión no tiene la clave de OpenSubtitles.")
        login()
        val q = sortedMapOf<String, String>()
        q["languages"] = langs.map { it.lowercase() }.distinct().sorted().joinToString(",").ifBlank { "es" }
        q["order_by"] = "from_trusted,ratings,download_count"
        val m = Library.dao.match(fp)
        when {
            m?.kind == "movie" && m.tmdbId > 0 -> q["tmdb_id"] = m.tmdbId.toString()
            m?.kind == "episode" && m.tmdbId > 0 -> {
                q["parent_tmdb_id"] = m.tmdbId.toString()
                q["season_number"] = m.season.toString(); q["episode_number"] = m.episode.toString()
            }
            else -> Library.dao.filesWith(fp).firstOrNull()?.let { q["query"] = it.path.substringAfterLast('/').substringBeforeLast('.').replace(Regex("[._]+"), " ").trim().lowercase() }
        }
        hashOf(fp)?.let { q["moviehash"] = it }
        val params = q.entries.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8").replace("%2C", ",") }
        val (code, j) = call("GET", "subtitles?$params")
        if (code == 401 && token != null) { token = null; login(); return@withContext search(fp, langs) }
        if (code != 200) throw Failure("OpenSubtitles contestó $code: ${j.optString("message").ifBlank { j.optString("errors") }}")
        val data = j.optJSONArray("data") ?: JSONArray()
        (0 until data.length()).mapNotNull { i ->
            val a = data.optJSONObject(i)?.optJSONObject("attributes") ?: return@mapNotNull null
            val file = a.optJSONArray("files")?.optJSONObject(0) ?: return@mapNotNull null
            Result(
                fileId = file.optLong("file_id"),
                lang = a.optString("language"),
                release = a.optString("release").ifBlank { file.optString("file_name") },
                downloads = a.optInt("download_count"),
                exact = a.optBoolean("moviehash_match"),
                trusted = a.optBoolean("from_trusted"),
                hearingImpaired = a.optBoolean("hearing_impaired"),
            )
        }.filter { it.fileId > 0 }.sortedByDescending { if (it.exact) 1 else 0 }
    }

    /** Moviehash de la copia que se pueda leer (local primero). */
    private suspend fun hashOf(fp: String): String? {
        val sources = Library.dao.sourcesNow().associateBy { it.id }
        for (f in Library.dao.filesWith(fp).filter { !it.missing }.sortedBy { if (sources[it.sourceId]?.kind == "smb") 1 else 0 }) {
            val s = sources[f.sourceId] ?: continue
            runCatching { Library.open(s).use { fs -> osHash(f.size) { off, len -> fs.read(f.path, off, len) } } }.getOrNull()?.let { return it }
        }
        return null
    }

    // ---------- Bajar y guardar ----------

    /** Baja [r] y lo guarda. Devuelve dónde quedó (para avisar). */
    suspend fun download(fp: String, r: Result): String = withContext(Dispatchers.IO) {
        login()
        val (code, j) = call("POST", "download", JSONObject().put("file_id", r.fileId))
        if (code == 401 && token != null) { token = null; login(); return@withContext download(fp, r) }
        if (code == 406 || code == 429) {
            val reset = j.optString("reset_time").ifBlank { "mañana" }
            note("Se terminaron las descargas de hoy. Se renuevan en $reset.")
            throw Failure(
                "Se terminaron las descargas de hoy (se renuevan en $reset)." +
                    if (user.isBlank()) " Con tu cuenta de OpenSubtitles (Ajustes › Subtítulos online) son 20 por día." else ""
            )
        }
        if (code != 200) throw Failure("OpenSubtitles no dejó bajarlo ($code): ${j.optString("message")}")
        val link = j.optString("link").ifBlank { throw Failure("OpenSubtitles no mandó el archivo.") }
        j.optInt("remaining", -1).takeIf { it >= 0 }?.let { left ->
            note((if (user.isNotBlank()) "Conectado como $user · " else "Sin cuenta · ") + "te quedan $left descargas hoy")
        }
        val bytes = (URL(link).openConnection() as HttpURLConnection).run {
            connectTimeout = 10_000; readTimeout = 30_000
            try { inputStream.use { it.readBytes() } } finally { disconnect() }
        }
        save(fp, r.lang.lowercase().ifBlank { "und" }.take(5), bytes)
    }

    /**
     * Al lado del video si se puede (probando de verdad: hay discos que dicen que sí y después no); si no, en
     * Documentos/FlareBelt/Subtitulos con el mismo nombre, anotado por la huella.
     */
    private suspend fun save(fp: String, lang: String, bytes: ByteArray): String {
        val sources = Library.dao.sourcesNow().associateBy { it.id }
        val copies = Library.dao.filesWith(fp).filter { !it.missing }.sortedBy { if (sources[it.sourceId]?.kind == "smb") 1 else 0 }
        for (f in copies) {
            val s = sources[f.sourceId] ?: continue
            val name = sidecarName(f.path.substringAfterLast('/'), lang)
            val path = joinPath(f.path.substringBeforeLast('/', ""), name)
            val ok = runCatching {
                Library.open(s).use { fs ->
                    fs.write(path, bytes)
                    fs.read(path, 0, minOf(bytes.size, 64)).size == minOf(bytes.size, 64)
                }
            }.getOrDefault(false)
            if (ok) { Library.forgetSubs(fp); saves++; return "Listo, se guardó junto al video:\n$name" }
        }
        // Beta 70: la carpeta del video no dejó. Documentos (directo o por la vía de Android para archivos) y, si
        // tampoco, la carpeta propia de FlareBelt, que siempre deja: la descarga ya se gastó, no se puede perder.
        val video = copies.firstOrNull()?.path?.substringAfterLast('/') ?: "video.mkv"
        val name = sidecarName(video, lang)
        val docs = File(Backup.localDir(), "Subtitulos")
        val (file, where) = runCatching { docs.mkdirs(); File(docs, name).also { it.writeBytes(bytes) } to "Documentos/FlareBelt/Subtitulos" }
            .recoverCatching { File(docs, name).also { writeByMediaStore(name, bytes); check(it.isFile) } to "Documentos/FlareBelt/Subtitulos" }
            .recoverCatching { File(app.getExternalFilesDir(null), "Subtitulos").apply { mkdirs() }.let { File(it, name) }.also { it.writeBytes(bytes) } to "la memoria de FlareBelt" }
            .getOrElse { throw Failure("No se pudo guardar el subtítulo en ningún lado (${it.message}).") }
        val list = (saved.getString(fp, "") ?: "").split('\n').filter { it.isNotBlank() && it.substringBefore('|').substringAfterLast('/') != name }
        saved.edit().putString(fp, (list + "${file.absolutePath}|$lang").joinToString("\n")).apply()
        ExtSubsRepo.putAll(mapOf(fp to ((ExtSubsRepo.langs(fp) ?: emptySet()) + lang)))
        Library.forgetSubs(fp); saves++
        return "Listo, se guardó en $where\n(la carpeta del video no deja escribir)."
    }

    /** Android 10+ sin permiso de «todos los archivos»: se crea el archivo por MediaStore en Documentos/FlareBelt/Subtitulos. */
    private fun writeByMediaStore(name: String, bytes: ByteArray) {
        val v = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/x-subrip")
            put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "Documents/FlareBelt/Subtitulos/")
        }
        val uri = app.contentResolver.insert(android.provider.MediaStore.Files.getContentUri("external"), v) ?: throw IOException("Android no creó el archivo")
        app.contentResolver.openOutputStream(uri, "w")?.use { it.write(bytes) } ?: throw IOException("Android no dejó escribir")
    }

    /** Los subtítulos guardados en Documentos para [fp] que siguen ahí: archivo e idioma. */
    fun inDocuments(fp: String): List<Pair<File, String>> {
        if (!::app.isInitialized) return emptyList()
        val dir = File(Backup.localDir(), "Subtitulos")
        return (saved.getString(fp, "") ?: "").split('\n').filter { it.isNotBlank() }.mapNotNull { e ->
            val p = e.substringBefore('|')
            val f = if (p.startsWith("/")) File(p) else File(dir, p)
            if (f.isFile) f to e.substringAfter('|', "") else null
        }
    }

}
