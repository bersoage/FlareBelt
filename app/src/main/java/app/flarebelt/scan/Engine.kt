package app.flarebelt.scan

import app.flarebelt.data.FileRow
import app.flarebelt.data.ScanStateRow

/*
 * Motor del escaneo de UNA fuente, de a una carpeta por vez (beta 12). Sin nada de Android: se prueba en JVM.
 * - Guarda lo que encuentra de a tandas: las carátulas van apareciendo mientras indexa.
 * - Se puede pausar o cancelar entre archivo y archivo. Al pausar guarda qué carpetas faltan y sigue desde ahí.
 * - Regla de oro: solo una pasada COMPLETA puede decir que algo falta (docs/REQUISITOS.md §2).
 */

/** Lo que el motor necesita del índice. */
interface ScanStore {
    suspend fun filesOf(sourceId: Long): List<FileRow>
    suspend fun firstAdded(fingerprint: String): Long?
    suspend fun insertFiles(f: List<FileRow>)
    suspend fun updateFiles(f: List<FileRow>)
    suspend fun saveState(s: ScanStateRow)
}

/** Botones de la pantalla. Se leen entre archivo y archivo. */
class ScanControl {
    @Volatile var pause = false
    @Volatile var cancel = false
}

data class ScanProgress(val dirsDone: Int, val dirsLeft: Int, val videos: Int, val reading: String?, val skipped: Int)

sealed interface ScanOutcome {
    /** Pasada completa. [missing]: lo que no apareció (sin contar los movidos). [moved]: filas viejas de archivos que se movieron. */
    data class Done(val missing: List<FileRow>, val moved: List<FileRow>, val added: Int, val changed: Int, val videos: Int, val skipped: List<String>) : ScanOutcome
    data class Paused(val state: ScanStateRow) : ScanOutcome
    data object Cancelled : ScanOutcome
    /** Se cortó la conexión a la mitad: el estado queda guardado para seguir. */
    data class Failed(val error: Exception, val state: ScanStateRow) : ScanOutcome
}

/** Estado inicial de una pasada nueva. */
fun newPass(sourceId: Long, now: Long, clean: Boolean) = ScanStateRow(sourceId, passStart = now, queue = "", clean = clean, updatedAt = now)

private fun ScanStateRow.queueList() = if (queue.isEmpty() && dirsDone == 0) mutableListOf("") else queue.split('\n').filter { it.isNotEmpty() || dirsDone == 0 }.toMutableList()

suspend fun runPass(
    fs: SourceFs,
    start: ScanStateRow,
    store: ScanStore,
    control: ScanControl,
    /** Huella del archivo, o null si no se pudo leer a tiempo (queda salteado). */
    hash: (Listed) -> String?,
    clock: () -> Long = System::currentTimeMillis,
    progress: (ScanProgress) -> Unit = {},
): ScanOutcome {
    val sid = start.sourceId
    val known = store.filesOf(sid).associateBy { it.path }.toMutableMap()
    // Pila (recorrido en profundidad: la lista de pendientes queda corta aunque el disco sea enorme).
    val queue = ArrayDeque(start.queueList())
    val skipped = LinkedHashSet(start.skipped.split('\n').filter { it.isNotEmpty() })
    var dirsDone = start.dirsDone
    var videos = start.videos
    var added = 0
    var changed = 0
    val updates = ArrayList<FileRow>()
    val inserts = ArrayList<FileRow>()
    var lastSave = clock()

    fun state(paused: Boolean) = start.copy(
        queue = queue.joinToString("\n"), dirsDone = dirsDone, videos = videos, paused = paused,
        skipped = skipped.joinToString("\n"), updatedAt = clock(),
    )
    suspend fun flush() {
        if (updates.isNotEmpty()) { store.updateFiles(updates.toList()); updates.clear() }
        if (inserts.isNotEmpty()) { store.insertFiles(inserts.toList()); inserts.clear() }
    }
    suspend fun stop(): ScanOutcome? {
        if (control.cancel) { flush(); return ScanOutcome.Cancelled }
        if (control.pause) { flush(); val s = state(paused = true); store.saveState(s); return ScanOutcome.Paused(s) }
        return null
    }

    while (queue.isNotEmpty()) {
        stop()?.let { return it }
        val dir = queue.first()
        val (dirs, files) = try { fs.list(dir) } catch (e: Exception) {
            flush(); val s = state(paused = false); store.saveState(s); return ScanOutcome.Failed(e, s)
        }
        for (l in files) {
            stop()?.let { return it }
            val k = known[l.path]
            val now = clock()
            if (k != null && k.size == l.size) {
                // Ya estaba: solo se marca como visto (una vez por pasada). Beta 87: y se corrige a la fecha de descarga.
                val dl = downloadDate(k.addedAt, l.modified, now)
                if (k.lastSeen < start.passStart || k.missing || dl < k.addedAt) {
                    val u = k.copy(lastSeen = now, missing = false, keepMissing = false, addedAt = dl)
                    updates += u; known[l.path] = u
                }
                videos++
            } else {
                progress(ScanProgress(dirsDone, queue.size, videos, l.path, skipped.size))
                val fp = try { hash(l) } catch (e: Exception) { null }
                if (fp == null) { skipped += l.path; continue }
                skipped -= l.path
                if (k != null) {
                    // Mismo nombre, otro contenido: conserva su fecha.
                    val u = k.copy(size = l.size, fingerprint = fp, lastSeen = now, missing = false, keepMissing = false, addedAt = downloadDate(k.addedAt, l.modified, now))
                    updates += u; known[l.path] = u; changed++
                } else {
                    // Nuevo (o movido / copia de algo que ya estaba: conserva la fecha más vieja de esa huella).
                    val pending = inserts.firstOrNull { it.fingerprint == fp }?.addedAt
                    val row = FileRow(sourceId = sid, path = l.path, size = l.size, fingerprint = fp,
                        addedAt = downloadDate(pending ?: store.firstAdded(fp) ?: now, l.modified, now), lastSeen = now)
                    inserts += row; known[l.path] = row; added++
                }
                videos++
            }
            if (updates.size + inserts.size >= 200) flush()
        }
        queue.removeFirst()
        dirs.asReversed().forEach { queue.addFirst(it) }
        dirsDone++
        progress(ScanProgress(dirsDone, queue.size, videos, null, skipped.size))
        if (clock() - lastSave > 2_000) { flush(); store.saveState(state(paused = false)); lastSave = clock() }
    }
    flush()

    // Pasada completa: lo que no se vio falta. Si su huella apareció en otra ruta de esta fuente, se movió.
    val all = store.filesOf(sid)
    val seenFp = all.filter { it.lastSeen >= start.passStart }.map { it.fingerprint }.toHashSet()
    val notSeen = all.filter { it.lastSeen < start.passStart && it.path !in skipped }
    val (moved, missing) = notSeen.partition { it.fingerprint in seenFp }
    return ScanOutcome.Done(missing, moved, added, changed, videos, skipped.toList())
}
