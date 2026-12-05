package app.flarebelt.scan

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.data.FileRow
import app.flarebelt.data.LibDao
import app.flarebelt.data.LibDb
import app.flarebelt.data.PcRow
import app.flarebelt.data.SourceRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** "Falta algo": se le pregunta al usuario antes de sacarlo del índice (docs/REQUISITOS.md §2). */
data class MissingAsk(
    val sourceId: Long,
    val sourceName: String,
    val ids: List<Long>,
    val names: List<String>,
    val wholeFolder: Boolean,
)

/**
 * Fuentes, escaneo y limpieza. Regla de oro: "no está" no es lo mismo que "no lo puedo ver".
 * - Fuente que no responde: no se toca nada, queda "desconectada".
 * - Escaneo automático: agrega lo nuevo, reconoce movidos y renombrados, y PREGUNTA por lo que falta.
 * - "Reindexar y limpiar": backup del índice y después saca sin preguntar lo que falta, solo en fuentes conectadas.
 */
object Library {
    private lateinit var app: Context
    val dao: LibDao get() = LibDb.get(app).dao()

    private val mutex = Mutex()
    private var lastAuto = 0L

    /** Lo que está haciendo ahora (null = nada). */
    var status by mutableStateOf<String?>(null)
        private set
    /** Resultado del último escaneo. */
    var summary by mutableStateOf<String?>(null)
        private set
    val asks = mutableStateListOf<MissingAsk>()

    fun init(ctx: Context) { app = ctx.applicationContext }

    /** Abre la fuente. Tira IOException con un mensaje entendible si no se puede ver. */
    fun open(s: SourceRow): SourceFs = try {
        when (s.kind) {
            "smb" -> SmbFs(s.host, s.share, s.root, s.user, s.password)
            else -> {
                val dir = Volumes.dirOf(app, s.volume)
                    ?: throw IOException(if (s.kind == "usb") "El USB no está enchufado" else "No se encuentra la memoria")
                if (!Volumes.canRead(app)) throw IOException("FlareBelt no tiene permiso para leer los videos")
                LocalFs(File(dir, s.root))
            }
        }
    } catch (e: Exception) {
        throw IOException(friendly(e), e)
    }

    /** Traduce los errores de red y de Windows a algo que se entienda. */
    fun friendly(e: Throwable): String {
        val all = generateSequence(e) { it.cause }.toList()
        val text = all.joinToString(" ") { (it.message ?: "") + " " + it.javaClass.simpleName }
        return when {
            all.any { it is UnknownHostException } -> "No encuentro esa PC en la red. Probá con su IP (ej. 192.168.0.10)."
            all.any { it is ConnectException || it is SocketTimeoutException } || "TransportException" in text ->
                "La PC no responde. ¿Está prendida y en la misma red?"
            "STATUS_LOGON_FAILURE" in text -> "Usuario o contraseña incorrectos."
            "STATUS_BAD_NETWORK_NAME" in text -> "No existe esa carpeta compartida en la PC."
            "STATUS_ACCESS_DENIED" in text || "STATUS_USER_SESSION_DELETED" in text ->
                "Windows no deja entrar. Probá con usuario y contraseña."
            "STATUS_ACCOUNT_RESTRICTION" in text -> "Windows no acepta esa cuenta sin contraseña."
            e is IOException && e.message != null && all.size == 1 -> e.message!!
            else -> e.message ?: e.javaClass.simpleName
        }
    }

    /** Al abrir la app (como mucho cada 10 minutos). */
    suspend fun autoScan() {
        val now = System.currentTimeMillis()
        if (now - lastAuto < 10 * 60_000) return
        lastAuto = now
        scanAll(clean = false)
    }

    /** Escanea todas las fuentes (o solo [only]). [clean] = "Reindexar y limpiar". */
    suspend fun scanAll(clean: Boolean, only: Long? = null) = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) return@withContext
        try {
            val sources = dao.sourcesNow().filter { only == null || it.id == only }
            if (sources.isEmpty()) { summary = "No hay fuentes para escanear."; return@withContext }
            if (clean) {
                status = "Haciendo backup del índice…"
                if (backupIndex() == null) { summary = "No se pudo hacer el backup del índice: no se limpió nada."; return@withContext }
            }
            val lines = sources.map { scanOne(it, clean) }
            summary = lines.joinToString("\n")
        } finally {
            status = null
            mutex.unlock()
        }
    }

    private suspend fun scanOne(s: SourceRow, clean: Boolean): String {
        status = "Conectando con ${s.name}…"
        val fs = try { open(s) } catch (e: Exception) {
            dao.update(s.copy(connected = false, lastError = e.message ?: "No responde"))
            return "${s.name}: desconectada (${e.message}). No se tocó nada" + if (clean) ", tampoco se limpió." else "."
        }
        fs.use {
            val now = System.currentTimeMillis()
            val known = dao.filesOf(s.id)
            if (!fs.rootExists()) {
                dao.update(s.copy(connected = true, lastScan = now, lastError = "No está la carpeta"))
                if (known.isNotEmpty()) ask(s, known, wholeFolder = true)
                return "${s.name}: la carpeta no está. Te pregunto antes de sacar algo."
            }
            status = "Buscando videos en ${s.name}…"
            val listed = try { fs.walk() } catch (e: Exception) {
                dao.update(s.copy(connected = false, lastError = friendly(e)))
                return "${s.name}: se cortó mientras la recorría (${friendly(e)}). No se tocó nada."
            }
            val toHash = listed.count { l -> known.none { it.path == l.path && it.size == l.size } }
            var done = 0
            val p = plan(known.map { Known(it.id, it.path, it.size, it.fingerprint) }, listed) { l ->
                done++
                status = "Leyendo huellas en ${s.name}: $done de $toHash"
                runCatching { Fingerprint.of(l.size) { o, n -> fs.read(l.path, o, n) } }.getOrNull()
            }
            val byId = known.associateBy { it.id }
            val updates = ArrayList<FileRow>()
            p.seen.forEach { id -> byId[id]?.let { updates += it.copy(lastSeen = now, missing = false, keepMissing = false) } }
            p.moved.forEach { (id, l) -> byId[id]?.let { updates += it.copy(path = l.path, size = l.size, lastSeen = now, missing = false, keepMissing = false) } }
            // Pendiente de decidir con Ber (docs/PENDIENTES.md #1): por ahora el archivo reemplazado conserva su fecha.
            p.changed.forEach { (id, l, f) -> byId[id]?.let { updates += it.copy(size = l.size, fingerprint = f, lastSeen = now, missing = false, keepMissing = false) } }
            val missing = p.missing.mapNotNull { byId[it] }
            if (!clean) missing.forEach { updates += it.copy(missing = true) }
            if (updates.isNotEmpty()) dao.updateFiles(updates)
            // Una copia de algo que ya está en otra fuente no aparece como "recién agregada".
            val inserts = p.added.map { (l, f) ->
                FileRow(sourceId = s.id, path = l.path, size = l.size, fingerprint = f, addedAt = dao.firstAdded(f) ?: now, lastSeen = now)
            }
            if (inserts.isNotEmpty()) dao.insertFiles(inserts)
            if (clean && missing.isNotEmpty()) dao.deleteFiles(missing.map { it.id })
            if (!clean) missing.filter { !it.keepMissing }.takeIf { it.isNotEmpty() }?.let { ask(s, it, wholeFolder = false) }
            dao.update(s.copy(connected = true, lastScan = now, lastError = ""))

            val parts = buildList {
                if (inserts.isNotEmpty()) add("${inserts.size} nuevos")
                if (p.moved.isNotEmpty()) add("${p.moved.size} movidos o renombrados")
                if (p.changed.isNotEmpty()) add("${p.changed.size} reemplazados")
                if (missing.isNotEmpty()) add(if (clean) "${missing.size} sacados del índice" else "${missing.size} faltan")
            }
            return "${s.name}: ${listed.size} videos" + if (parts.isEmpty()) ", sin cambios." else " (${parts.joinToString(", ")})."
        }
    }

    private fun ask(s: SourceRow, files: List<FileRow>, wholeFolder: Boolean) {
        asks.removeAll { it.sourceId == s.id }
        asks += MissingAsk(s.id, s.name, files.map { it.id }, files.map { it.path.substringAfterLast('/') }, wholeFolder)
    }

    /** Respuesta del usuario: sacar del índice o dejarlos (no vuelve a preguntar por esos). */
    suspend fun answer(a: MissingAsk, remove: Boolean) = withContext(Dispatchers.IO) {
        asks.remove(a)
        if (remove) dao.deleteFiles(a.ids)
        else dao.updateFiles(dao.filesOf(a.sourceId).filter { it.id in a.ids }.map { it.copy(missing = true, keepMissing = true) })
    }

    /** Guarda la PC y copia sus datos a todas sus carpetas (si cambió la IP o la contraseña, vale para todas). */
    suspend fun savePc(pc: PcRow): Long = withContext(Dispatchers.IO) {
        if (pc.id == 0L) dao.insertPc(pc)
        else {
            dao.updatePc(pc)
            dao.sourcesOfPc(pc.id).forEach { dao.update(it.copy(host = pc.host, user = pc.user, password = pc.password)) }
            pc.id
        }
    }

    suspend fun removePc(pc: PcRow) = withContext(Dispatchers.IO) {
        dao.sourcesOfPc(pc.id).forEach { removeSource(it) }
        dao.deletePc(pc.id)
    }

    suspend fun addSource(s: SourceRow): Long = withContext(Dispatchers.IO) { dao.insert(s) }
    suspend fun updateSource(s: SourceRow) = withContext(Dispatchers.IO) { dao.update(s) }
    suspend fun removeSource(s: SourceRow) = withContext(Dispatchers.IO) {
        asks.removeAll { it.sourceId == s.id }
        dao.deleteFilesOf(s.id)
        dao.deleteSource(s.id)
    }

    /** Copia del índice antes de limpiar (se guardan las últimas 5). */
    private fun backupIndex(): File? = runCatching {
        LibDb.get(app).openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val dir = File(app.filesDir, "backups").apply { mkdirs() }
        val out = File(dir, "indice-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".db")
        app.getDatabasePath(LibDb.NAME).copyTo(out, overwrite = true)
        dir.listFiles()?.sortedByDescending { it.name }?.drop(5)?.forEach { it.delete() }
        out
    }.getOrNull()
}
