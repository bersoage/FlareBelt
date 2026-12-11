package app.flarebelt.play

import app.flarebelt.R
import app.flarebelt.t

import app.flarebelt.simkl.Simkl
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.data.WatchRow
import app.flarebelt.scan.Library
import app.flarebelt.scan.LocalFs
import app.flarebelt.scan.OpenSubs
import app.flarebelt.scan.Version
import app.flarebelt.scan.afterPlay
import app.flarebelt.scan.answered
import app.flarebelt.scan.externalSubs
import app.flarebelt.scan.joinPath
import app.flarebelt.scan.langKey
import app.flarebelt.scan.langName
import app.flarebelt.data.FileRow
import app.flarebelt.bg.StreamService
import app.flarebelt.widget.HomeChannels
import app.flarebelt.data.SourceRow
import app.flarebelt.simkl.Pending
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/**
 * Reproducción con un reproductor externo (docs/REQUISITOS.md §10, docs/ARQUITECTURA.md "Reproductor externo").
 * Se abre con la API de MX Player pidiendo resultado; al volver se guarda visto o la posición para retomar.
 * El archivo va por [StreamServer] (http://127.0.0.1), igual para la tele, un USB o la PC.
 */
object Player {
    const val JUST = "com.bersoage.justanotherplayer"

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs get() = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    /**
     * "just" = JustAnotherPlayer (recomendado); "otro" = FlareBelt pregunta cada vez con su propia lista
     * (Android TV muchas veces no muestra "Abrir con" y va derecho al predeterminado); o el paquete de otro reproductor.
     */
    var choice by mutableStateOf("just"); private set
    /** Umbral de visto, entre 80 y 95 (por defecto 90). */
    var threshold by mutableStateOf(90); private set
    /** Cartel para el usuario (null = nada). */
    var notice by mutableStateOf<String?>(null)
    /** El cartel ofrece el botón para instalar JustAnotherPlayer (beta 29). */
    var offerJust by mutableStateOf(false)

    /** Lo pone MainActivity: abre el reproductor pidiendo resultado. */
    var launch: ((Intent) -> Unit)? = null

    private var pending: String? = null

    /** Reproductor a elegir: se muestra la lista y, al elegir, se abre ese. */
    data class Pick(val intent: Intent, val key: String, val options: List<Pair<String, String>>)
    var picking by mutableStateOf<Pick?>(null)

    /** Reproductores instalados que abren video por http (paquete, nombre), JustAnotherPlayer primero. */
    fun players(): List<Pair<String, String>> {
        val pm = app.packageManager
        val probe = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("http://127.0.0.1/video.mkv"), "video/*")
        return runCatching { pm.queryIntentActivities(probe, 0) }.getOrDefault(emptyList())
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != app.packageName }
            .distinctBy { it.first }
            .sortedWith(compareBy({ it.first != JUST }, { it.second.lowercase() }))
    }

    private fun installed(pkg: String) = runCatching { app.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    /** Eligió un reproductor de la lista. */
    fun pick(pkg: String) {
        val p = picking ?: return
        picking = null
        start(p.intent.setPackage(pkg), p.key)
    }

    private fun start(intent: Intent, key: String) {
        val go = launch ?: run { notice = t(R.string.player_open_failed); return }
        pending = key
        StreamService.start(app)
        try {
            go(intent)
        } catch (e: ActivityNotFoundException) {
            StreamService.stop(app)
            pending = null
            notice = t(R.string.player_failed_install); offerJust = true
        }
    }

    /** Cuántas veces se volvió del reproductor: la ficha lo mira para devolver el foco al botón. */
    var returned by mutableStateOf(0); private set

    private val server = StreamServer { id ->
        runBlocking {
            val f = Library.dao.file(id) ?: return@runBlocking null
            val s = Library.dao.source(f.sourceId) ?: return@runBlocking null
            StreamServer.Target({ Library.open(s, stream = true) }, f.path, f.size, streamKey(s))
        }
    }

    /** Beta 130: misma fuente con los mismos datos = misma conexión al reproducir (cambiar la clave abre otra). */
    private fun streamKey(s: app.flarebelt.data.SourceRow) =
        if (s.kind == "smb") "${s.id}|${s.host}|${s.share}|${s.root}|${s.user}|${s.password.hashCode()}" else ""

    fun init(ctx: Context) {
        app = ctx.applicationContext
        choice = prefs.getString("reproductor", "just") ?: "just"
        threshold = prefs.getInt("umbralVisto", 90).coerceIn(80, 95)
    }

    fun choose(v: String) { choice = v; prefs.edit().putString("reproductor", v).apply() }
    fun chooseThreshold(v: Int) { threshold = v.coerceIn(80, 95); prefs.edit().putInt("umbralVisto", threshold).apply() }

    val justInstalled get() = installed(JUST)

    /** Beta 44: el número de la beta de Just instalada (su versionName es "beta 14"); null si no está, 0 si no se entiende. */
    val justBeta: Int? get() = runCatching { app.packageManager.getPackageInfo(JUST, 0).versionName }.getOrNull()
        ?.let { v -> Regex("beta (\\d+)").find(v)?.groupValues?.get(1)?.toIntOrNull() ?: 0 }

    /**
     * Reproduce [v] (la copia local si está, si no la de red). [key] es la peli, el capítulo o el otro video:
     * ahí se guarda lo visto. [fromStart] = "Desde el principio".
     */
    suspend fun play(v: Version, key: String, title: String, fromStart: Boolean = false) {
        val sources = Library.dao.sourcesNow().associateBy { it.id }
        val copy = Library.dao.filesWith(v.fingerprint)
            .filter { !it.missing && sources[it.sourceId]?.connected == true }
            .minByOrNull { if (sources[it.sourceId]?.kind == "smb") 1 else 0 }
            ?: Library.dao.filesWith(v.fingerprint)
                .filter { !it.missing }
                .sortedBy { if (sources[it.sourceId]?.kind == "smb") 1 else 0 }
                .firstOrNull { c -> sources[c.sourceId]?.let { Library.probe(it) } == true }
        if (copy == null) { notice = t(R.string.file_source_offline); return }
        val url = runCatching { server.url(copy.id, copy.path.substringAfterLast('/')) }.getOrElse {
            notice = t(R.string.file_prepare_failed, it.message); return
        }
        val at = if (fromStart) 0L else Library.dao.watch(key)?.takeIf { it.resumable }?.position ?: 0L
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), StreamServer.mime(copy.path))
            putExtra("return_result", true)
            putExtra("position", at.toInt())
            putExtra("title", title)
        }
        // Beta 68: los subtítulos externos (al lado del video y los bajados que quedaron en Documentos) van al reproductor,
        // así los toma aunque el video le llegue por http. Si algo falla, se reproduce igual sin ellos.
        runCatching { addSubs(intent, v, copy, sources[copy.sourceId]) }
        val fixed = when (choice) {
            "just" -> JUST.takeIf { justInstalled }
            "otro" -> null
            else -> choice.takeIf { installed(it) }
        }
        // Simkl (beta 24): "estoy viendo esto", desde donde se retoma.
        Library.dao.watch(key)?.takeIf { it.duration > 0 }.let { w -> Simkl.playing(key, if (w == null) 0.0 else at * 100.0 / w.duration) }
        if (fixed != null) { start(intent.setPackage(fixed), key); return }
        val options = players()
        when (options.size) {
            0 -> { notice = t(R.string.no_player); offerJust = true }
            1 -> start(intent.setPackage(options[0].first), key)
            else -> picking = Pick(intent, key, options)
        }
    }

    private suspend fun addSubs(intent: Intent, v: Version, copy: FileRow, s: SourceRow?) {
        val found = kotlinx.coroutines.withContext(Dispatchers.IO) {
            val out = ArrayList<Triple<String, String, StreamServer.Target>>() // idioma, nombre, archivo
            if (s != null) runCatching {
                val dir = copy.path.substringBeforeLast('/', "")
                val listed = Library.open(s).use { it.listAll(dir).second }
                val sizes = listed.associate { it.path.substringAfterLast('/') to it.size }
                externalSubs(copy.path.substringAfterLast('/'), sizes.keys.toList()).forEach { x ->
                    out += Triple(x.lang, x.file, StreamServer.Target({ Library.open(s, stream = true) }, joinPath(dir, x.file), sizes[x.file] ?: 0, streamKey(s)))
                }
            }
            OpenSubs.inDocuments(v.fingerprint).forEach { (f, lang) ->
                if (out.none { it.second == f.name }) out += Triple(lang, f.name, StreamServer.Target({ LocalFs(f.parentFile!!) }, f.name, f.length()))
            }
            out
        }
        if (found.isEmpty()) return
        val uris = found.map { (_, name, t) -> Uri.parse(server.extraUrl(t, name)) }
        intent.putExtra("subs", uris.toTypedArray<android.os.Parcelable>())
        intent.putExtra("subs.name", found.map { (lang, _, _) -> langName(lang).ifEmpty { t(R.string.external_player) } + t(R.string.external_suffix) }.toTypedArray())
        // Si el video no trae subtítulos en el idioma de la tele y hay uno externo, ese arranca prendido.
        val tv = java.util.Locale.getDefault().language
        val inside = v.tech?.subs?.any { !it.forced && langKey(it.lang) == langKey(tv) } == true
        if (!inside) found.indexOfFirst { langKey(it.first) == langKey(tv) }.takeIf { it >= 0 }?.let {
            intent.putExtra("subs.enable", arrayOf<android.os.Parcelable>(uris[it]))
        }
    }

    /** Volvió del reproductor. */
    fun onResult(data: Intent?) {
        StreamService.stop(app)
        val key = pending ?: return
        pending = null
        returned++
        val endBy = data?.getStringExtra("end_by")
        val position = data?.takeIf { it.hasExtra("position") }?.getIntExtra("position", 0)?.toLong()
        val duration = data?.takeIf { it.hasExtra("duration") }?.getIntExtra("duration", 0)?.toLong()
        scope.launch {
            val old = Library.dao.watch(key)
            val now = System.currentTimeMillis()
            val new = afterPlay(key, old, endBy, position, duration, threshold, now)
            Library.dao.putWatch(new)
            // Simkl (beta 24): vista según el umbral propio → al historial; si no, queda en pausa allá.
            if (new.watched && old?.watched != true) Simkl.changed(key, true, now)
            else if (!new.watched && new.duration > 0 && position != null) Simkl.paused(key, position * 100.0 / new.duration)
            if (!answered(endBy, position)) notice = t(R.string.player_no_progress)
            HomeChannels.updateAll(app) // Beta 133: «Seguir viendo» del inicio de la tele.
        }
    }

    /** "Marcar vista" / "Marcar no vista". Beta 126: la posición no se toca (carriles separados). */
    suspend fun mark(key: String, watched: Boolean) {
        val now = System.currentTimeMillis()
        val old = Library.dao.watch(key) ?: WatchRow(key)
        Library.dao.putWatch(
            if (watched) old.copy(watched = true, watchedAt = now)
            else old.copy(watched = false, watchedAt = 0),
        )
        Simkl.changed(key, watched, now)
    }

    /** Marcar en bloque (beta 26). Devuelve cómo estaban antes, para "Deshacer". */
    suspend fun markMany(keys: List<String>, watched: Boolean): List<WatchRow> {
        if (keys.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val old = keys.distinct().map { Library.dao.watch(it) ?: WatchRow(it) }
        Library.dao.putWatches(old.map {
            if (watched) it.copy(watched = true, watchedAt = now) else it.copy(watched = false, watchedAt = 0)
        })
        Simkl.changedMany(old.map { Pending(it.key, watched, now) })
        return old
    }

    /** "Deshacer": vuelve todo a como estaba. */
    suspend fun restore(old: List<WatchRow>) {
        if (old.isEmpty()) return
        val now = System.currentTimeMillis()
        Library.dao.putWatches(old)
        Simkl.changedMany(old.map { Pending(it.key, it.watched, now) })
    }
}
