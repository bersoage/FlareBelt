package app.flarebelt.play

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.data.WatchRow
import app.flarebelt.scan.Library
import app.flarebelt.scan.Version
import app.flarebelt.scan.afterPlay
import app.flarebelt.scan.answered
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

    /** "just" = JustAnotherPlayer (recomendado); "otro" = Android pregunta con cuál abrir. */
    var choice by mutableStateOf("just"); private set
    /** Umbral de visto, entre 80 y 95 (por defecto 90). */
    var threshold by mutableStateOf(90); private set
    /** Cartel para el usuario (null = nada). */
    var notice by mutableStateOf<String?>(null)

    /** Lo pone MainActivity: abre el reproductor pidiendo resultado. */
    var launch: ((Intent) -> Unit)? = null

    private var pending: String? = null

    /** Cuántas veces se volvió del reproductor: la ficha lo mira para devolver el foco al botón. */
    var returned by mutableStateOf(0); private set

    private val server = StreamServer { id ->
        runBlocking {
            val f = Library.dao.file(id) ?: return@runBlocking null
            val s = Library.dao.source(f.sourceId) ?: return@runBlocking null
            StreamServer.Target({ Library.open(s) }, f.path, f.size)
        }
    }

    fun init(ctx: Context) {
        app = ctx.applicationContext
        choice = prefs.getString("reproductor", "just") ?: "just"
        threshold = prefs.getInt("umbralVisto", 90).coerceIn(80, 95)
    }

    fun choose(v: String) { choice = v; prefs.edit().putString("reproductor", v).apply() }
    fun chooseThreshold(v: Int) { threshold = v.coerceIn(80, 95); prefs.edit().putInt("umbralVisto", threshold).apply() }

    val justInstalled get() = runCatching { app.packageManager.getPackageInfo(JUST, 0) }.isSuccess

    /**
     * Reproduce [v] (la copia local si está, si no la de red). [key] es la peli, el capítulo o el otro video:
     * ahí se guarda lo visto. [fromStart] = "Desde el principio".
     */
    suspend fun play(v: Version, key: String, title: String, fromStart: Boolean = false) {
        val sources = Library.dao.sourcesNow().associateBy { it.id }
        val copy = Library.dao.filesWith(v.fingerprint)
            .filter { !it.missing && sources[it.sourceId]?.connected == true }
            .minByOrNull { if (sources[it.sourceId]?.kind == "smb") 1 else 0 }
        if (copy == null) { notice = "La fuente de este archivo está desconectada."; return }
        val url = runCatching { server.url(copy.id, copy.path.substringAfterLast('/')) }.getOrElse {
            notice = "No se pudo preparar el archivo: ${it.message}"; return
        }
        val at = if (fromStart) 0L else Library.dao.watch(key)?.takeIf { it.started }?.position ?: 0L
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(url), StreamServer.mime(copy.path))
            if (choice == "just" && justInstalled) setPackage(JUST)
            putExtra("return_result", true)
            putExtra("position", at.toInt())
            putExtra("title", title)
        }
        val go = launch ?: run { notice = "No se pudo abrir el reproductor."; return }
        pending = key
        try {
            go(intent)
        } catch (e: ActivityNotFoundException) {
            pending = null
            notice = "No hay ningún reproductor instalado. Instalá JustAnotherPlayer (recomendado)."
        }
    }

    /** Volvió del reproductor. */
    fun onResult(data: Intent?) {
        val key = pending ?: return
        pending = null
        returned++
        val endBy = data?.getStringExtra("end_by")
        val position = data?.takeIf { it.hasExtra("position") }?.getIntExtra("position", 0)?.toLong()
        val duration = data?.takeIf { it.hasExtra("duration") }?.getIntExtra("duration", 0)?.toLong()
        scope.launch {
            val old = Library.dao.watch(key)
            Library.dao.putWatch(afterPlay(key, old, endBy, position, duration, threshold, System.currentTimeMillis()))
            if (!answered(endBy, position)) notice = "Este reproductor no avisa hasta dónde viste. Si la terminaste, marcala como vista a mano."
        }
    }

    /** "Marcar vista" / "Marcar no vista". */
    suspend fun mark(key: String, watched: Boolean) {
        val now = System.currentTimeMillis()
        val old = Library.dao.watch(key) ?: WatchRow(key)
        Library.dao.putWatch(
            if (watched) old.copy(watched = true, position = 0, watchedAt = now)
            else old.copy(watched = false, position = 0, watchedAt = 0),
        )
    }
}
