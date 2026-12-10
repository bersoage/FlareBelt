package app.flarebelt.scan

import app.flarebelt.Lang
import app.flarebelt.R
import app.flarebelt.t

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.data.EpisodeInfoRow
import app.flarebelt.data.FileRow
import app.flarebelt.data.SeasonFetchRow
import app.flarebelt.data.LibDao
import app.flarebelt.data.LibDb
import app.flarebelt.data.MatchRow
import app.flarebelt.data.PcRow
import app.flarebelt.data.ScanStateRow
import app.flarebelt.data.SourceRow
import app.flarebelt.data.TitleRow
import app.flarebelt.tmdb.Tmdb
import app.flarebelt.bg.Background
import app.flarebelt.data.TechRow
import app.flarebelt.bg.IndexService
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger

/** "Falta algo": se le pregunta al usuario antes de sacarlo del índice (docs/REQUISITOS.md §2). */
data class MissingAsk(
    val sourceId: Long,
    val sourceName: String,
    val ids: List<Long>,
    val names: List<String>,
    val wholeFolder: Boolean,
)

/** Cómo va el escaneo de una fuente (Index → Indexación). */
data class SourceRun(val name: String, val detail: String, val running: Boolean, val paused: Boolean)

/**
 * Fuentes, escaneo y limpieza. Regla de oro: "no está" no es lo mismo que "no lo puedo ver".
 * - Fuente que no responde: no se toca nada, queda "desconectada".
 * - Cada fuente se escanea por su lado y en paralelo; TMDb identifica a la par lo que va apareciendo (beta 12).
 * - Se puede pausar, seguir donde quedó y cancelar. Solo una pasada completa dice que algo falta.
 * - Escaneo automático (si está en "Automática"): agrega lo nuevo, reconoce movidos y PREGUNTA por lo que falta.
 * - "Reindexar y limpiar": backup del índice y después saca sin preguntar lo que falta, solo en fuentes conectadas.
 */
object Library {
    lateinit var app: Context
        private set
    val ready get() = ::app.isInitialized
    val dao: LibDao get() = LibDb.get(app).dao()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<Long, Job>()
    private val controls = HashMap<Long, ScanControl>()
    private var lastAuto = 0L
    private var askedPaused = false

    /** Cómo va cada fuente (las que se están escaneando o quedaron pausadas). */
    val runs = mutableStateMapOf<Long, SourceRun>()
    /** Resultado del último escaneo de cada fuente. */
    private val lines = mutableStateMapOf<Long, String>()
    /** Lo que está haciendo TMDb (null = nada). */
    var tmdb by mutableStateOf<String?>(null)
        private set
    private var tmdbLine by mutableStateOf<String?>(null)
    val asks = mutableStateListOf<MissingAsk>()
    /** Indexaciones pausadas al abrir la app: se pregunta si seguir (cartel). */
    var pausedAsk by mutableStateOf<List<ScanStateRow>>(emptyList())

    /**
     * Cada cuánto se revisa el disco (beta 31, Index → Indexación), en minutos:
     * [EVERY_MANUAL] solo a mano, [EVERY_OPEN] al abrir la app (como mucho cada 10 min),
     * o 60 / 360 / 1440: en segundo plano cada tanto y, al abrir, solo si ya pasó ese tiempo.
     */
    var every by mutableStateOf(360)
        private set
    /** Al enchufar un USB, buscar ahí (aparte de [every]). */
    var usbScan by mutableStateOf(true)
        private set
    val auto: Boolean get() = every != EVERY_MANUAL
    const val EVERY_MANUAL = 0
    const val EVERY_OPEN = 1

    val scanning: Boolean get() = runs.values.any { it.running }

    /** Hay algo trabajando (escaneo, TMDb o análisis): lo usa el aviso de Android para saber cuándo irse. */
    val busy: Boolean get() = scanning || tmdb != null || analyzing != null

    /** Cómo va el análisis técnico (null = nada). */
    var analyzing by mutableStateOf<String?>(null)
        private set
    /** "Pausar" también frena el análisis; sigue con "Seguir" (beta 19). */
    var analysisPaused by mutableStateOf(false)
        private set

    fun pauseAnalysis() { analysisPaused = true }
    fun resumeAnalysis() { analysisPaused = false; kickAnalyze() }

    /** Lo que se está escaneando ahora (null = nada). */
    val status: String?
        get() = runs.values.filter { it.running }.takeIf { it.isNotEmpty() }?.joinToString("\n") { "${it.name}: ${it.detail}" }

    /** Resultado de los últimos escaneos y de TMDb. */
    val summary: String?
        get() = (lines.values.toList() + listOfNotNull(tmdbLine)).takeIf { it.isNotEmpty() }?.joinToString("\n")

    fun init(ctx: Context) {
        // Beta 61: si se pidió restaurar un backup, se pone en su lugar antes de abrir el índice o los ajustes.
        Backup.applyPending(ctx.applicationContext)
        app = ctx.applicationContext
        FolderRepo.init(app)
        WhyRepo.init(app)
        ExtSubsRepo.init(app)
        OpenSubs.init(app)
        ArtRepo.init(app)
        Backup.load(app)
        val p = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        // Antes era Automática/Manual: Automática = cada 6 h, como hacía.
        every = p.getInt("reindexEvery", if (p.getBoolean("reindexAuto", true)) 360 else EVERY_MANUAL)
        usbScan = p.getBoolean("reindexUsb", true)
        lastAuto = p.getLong("lastAutoScan", 0)
        lastRetry = p.getLong("tmdbRetry", 0)
    }

    private fun saveLastAuto(t: Long) {
        lastAuto = t
        if (::app.isInitialized) app.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putLong("lastAutoScan", t).apply()
    }

    /** Arranca el aviso de Android que mantiene viva la indexación con la app cerrada. */
    private fun keepAlive() {
        if (::app.isInitialized) IndexService.start(app)
    }

    /**
     * Indexación en segundo plano (WorkManager: cada unas horas o al enchufar un USB). Solo en modo automático.
     * Sigue las que se cortaron, nunca toca las pausadas y espera a que TMDb termine.
     */
    suspend fun background(onlyLocal: Boolean) = withContext(Dispatchers.IO) {
        if (if (onlyLocal) !usbScan else !auto) return@withContext
        kickIdentify()
        if (!onlyLocal) runCatching { Backup.autoCopy(app) }
        val sources = dao.sourcesNow().filter { !onlyLocal || it.kind != "smb" }.associateBy { it.id }
        val states = dao.scanStates().filter { it.sourceId in sources }
        val started = states.filter { !it.paused }.mapNotNull { start(sources.getValue(it.sourceId), clean = it.clean) }.toMutableList()
        val busyIds = states.map { it.sourceId }.toSet()
        saveLastAuto(System.currentTimeMillis())
        started += sources.values.filter { it.id !in busyIds }.mapNotNull { start(it, clean = false) }
        started.joinAll()
        awaitIdle()
    }

    /** Espera a que no quede nada trabajando (dos miradas seguidas, por si TMDb arranca justo). */
    suspend fun awaitIdle() {
        var quiet = 0
        while (quiet < 2) {
            delay(3_000)
            quiet = if (busy) 0 else quiet + 1
        }
    }

    fun chooseEvery(v: Int) {
        every = v
        app.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putInt("reindexEvery", v).apply()
        Background.schedule(app)
    }

    fun chooseUsb(v: Boolean) {
        usbScan = v
        app.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putBoolean("reindexUsb", v).apply()
    }

    /**
     * Antes de decir "desconectada" al reproducir: prueba la fuente en el momento y, si responde, la marca conectada.
     * (La PC pudo prenderse después del último escaneo.)
     */
    suspend fun probe(s: SourceRow): Boolean = withContext(Dispatchers.IO) {
        val ok = runCatching { open(s).use { it.rootExists() } }.getOrDefault(false)
        if (ok) dao.update(s.copy(connected = true, lastError = ""))
        ok
    }

    /**
     * Beta 107: al abrir la app, prueba las fuentes marcadas desconectadas (sin escanear nada). Si un escaneo falló
     * con la PC dormida, quedaban desconectadas hasta el próximo escaneo aunque la PC ya respondiera.
     */
    suspend fun recheck() = withContext(Dispatchers.IO) {
        if (!ready) return@withContext
        dao.sourcesNow().filter { !it.connected }.map { s -> async { probe(s) } }.forEach { it.await() }
    }

    /** Abre la fuente. Tira IOException con un mensaje entendible si no se puede ver. */
    /** [stream]: para reproducir (beta 130): por SMB espera menos antes de dar la red por caída y reconectar. */
    fun open(s: SourceRow, stream: Boolean = false): SourceFs = try {
        when (s.kind) {
            "smb" -> SmbFs(s.host, s.share, s.root, s.user, s.password, if (stream) 6L else 20L)
            else -> {
                val dir = Volumes.dirOf(app, s.volume)
                    ?: throw IOException(if (s.kind == "usb") t(R.string.usb_unplugged) else t(R.string.storage_not_found))
                if (!Volumes.canRead(app)) throw IOException(t(R.string.no_read_permission))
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
            all.any { it is UnknownHostException } -> t(R.string.pc_not_found)
            all.any { it is ConnectException || it is SocketTimeoutException } || "TransportException" in text ->
                t(R.string.pc_no_response)
            "STATUS_LOGON_FAILURE" in text -> t(R.string.bad_login)
            "STATUS_BAD_NETWORK_NAME" in text -> t(R.string.no_such_share)
            "STATUS_ACCESS_DENIED" in text || "STATUS_USER_SESSION_DELETED" in text ->
                t(R.string.windows_denied)
            "STATUS_ACCOUNT_RESTRICTION" in text -> t(R.string.windows_no_pass)
            e is IOException && e.message != null && all.size == 1 -> e.message!!
            else -> e.message ?: e.javaClass.simpleName
        }
    }

    private val num get() = NumberFormat.getIntegerInstance(Lang.locale())
    private fun n(x: Int) = num.format(x)

    private fun describe(s: ScanStateRow): String =
        t(R.string.dirs_videos, n(s.dirsDone), n(s.videos)) + (s.queue.split('\n').count { it.isNotEmpty() }.takeIf { it > 0 }?.let { t(R.string.dirs_left, it) } ?: "")

    /**
     * Al abrir la app: sigue sola las indexaciones que se cortaron (sin pausar), pregunta por las pausadas y,
     * en modo automático, busca cambios en todas las fuentes (como mucho cada 10 minutos). TMDb arranca enseguida.
     */
    suspend fun autoScan() = withContext(Dispatchers.IO) {
        kickIdentify()
        launch { runCatching { Backup.autoCopy(app) } } // beta 61: copia del día en la PC
        val sources = dao.sourcesNow().associateBy { it.id }
        val states = dao.scanStates().filter { it.sourceId in sources }
        states.filter { it.paused }.forEach { st ->
            runs[st.sourceId] = SourceRun(sources.getValue(st.sourceId).name, t(R.string.paused_colon) + describe(st), running = false, paused = true)
        }
        if (!askedPaused) { askedPaused = true; pausedAsk = states.filter { it.paused } }
        val started = states.filter { !it.paused }.mapNotNull { start(sources.getValue(it.sourceId), clean = it.clean) }.toMutableList()
        val now = System.currentTimeMillis()
        val wait = if (every == EVERY_OPEN) 10 * 60_000L else every * 60_000L
        if (auto && now - lastAuto >= wait) {
            saveLastAuto(now)
            val busy = states.map { it.sourceId }.toSet()
            started += sources.values.filter { it.id !in busy }.mapNotNull { start(it, clean = false) }
        }
        started.joinAll()
    }

    /** "Escanear ahora" (o una fuente recién agregada). Las pausadas siguen donde quedaron. [clean] = "Reindexar y limpiar". */
    suspend fun scanAll(clean: Boolean, only: Long? = null) = withContext(Dispatchers.IO) {
        val sources = dao.sourcesNow().filter { only == null || it.id == only }
        if (sources.isEmpty()) { tmdbLine = t(R.string.no_sources_scan); return@withContext }
        if (clean) {
            if (backupIndex() == null) { tmdbLine = t(R.string.backup_failed_clean); return@withContext }
            sources.forEach { if (!isRunning(it.id)) dao.deleteScanState(it.id) }
        } else {
            sources.forEach { s -> dao.scanState(s.id)?.takeIf { it.paused }?.let { dao.saveScanState(it.copy(paused = false)) } }
        }
        sources.mapNotNull { start(it, clean) }.joinAll()
    }

    private fun isRunning(id: Long) = synchronized(jobs) { jobs[id]?.isActive == true }

    /** Arranca (o sigue) el escaneo de una fuente en paralelo con las demás. Null si ya estaba corriendo. */
    private fun start(s: SourceRow, clean: Boolean): Job? = synchronized(jobs) {
        if (jobs[s.id]?.isActive == true) return null
        val ctl = ScanControl()
        controls[s.id] = ctl
        runs[s.id] = SourceRun(s.name, t(R.string.connecting), running = true, paused = false)
        keepAlive()
        scope.launch {
            try {
                lines[s.id] = scanSource(s, clean, ctl)
            } catch (e: Exception) {
                lines[s.id] = t(R.string.name_colon, s.name, friendly(e))
            } finally {
                synchronized(jobs) { jobs.remove(s.id); controls.remove(s.id) }
                val st = runCatching { dao.scanState(s.id) }.getOrNull()
                if (st?.paused == true) runs[s.id] = SourceRun(s.name, t(R.string.paused_colon) + describe(st), running = false, paused = true)
                else runs.remove(s.id)
                kickIdentify()
            }
        }.also { jobs[s.id] = it }
    }

    private val store = object : ScanStore {
        override suspend fun filesOf(sourceId: Long) = dao.filesOf(sourceId)
        override suspend fun firstAdded(fingerprint: String) = dao.firstAdded(fingerprint)
        override suspend fun insertFiles(f: List<FileRow>) { dao.insertFiles(f); kickIdentify() }
        override suspend fun updateFiles(f: List<FileRow>) = dao.updateFiles(f)
        override suspend fun saveState(s: ScanStateRow) = dao.saveScanState(s)
    }

    private suspend fun scanSource(s: SourceRow, clean: Boolean, ctl: ScanControl): String {
        val saved = dao.scanState(s.id)?.takeIf { !clean || it.clean }
        val fs = try { open(s) } catch (e: Exception) {
            dao.update(s.copy(connected = false, lastError = e.message ?: t(R.string.no_response)))
            return t(R.string.src_offline_msg, s.name, e.message) +
                (if (saved != null) t(R.string.continues_later) else if (clean) t(R.string.not_cleaned_either) else ".")
        }
        // Se pudo abrir: está conectada desde ya (si no, una fuente nueva pausada quedaba "desconectada").
        if (!s.connected) dao.update(s.copy(connected = true, lastError = ""))
        fs.use {
            val now = System.currentTimeMillis()
            if (saved == null && !fs.rootExists()) {
                dao.update(s.copy(connected = true, lastScan = now, lastError = t(R.string.folder_missing)))
                val known = dao.filesOf(s.id)
                if (known.isNotEmpty()) ask(s, known, wholeFolder = true)
                return t(R.string.src_folder_missing, s.name)
            }
            // Beta 40: las subcarpetas que son fuente propia las escanea esa fuente (cada archivo, una sola vez).
            val skip = skipDirs(s, dao.sourcesNow())
            if (skip.isNotEmpty()) dropNested(s, skip)
            val st = (saved?.copy(paused = false) ?: newPass(s.id, now, clean)).also { dao.saveScanState(it) }
            TimedHasher(fs).use { hasher ->
                val out = runPass(if (skip.isEmpty()) fs else SkipFs(fs, s, skip), st, storeSkipping(s, skip), ctl, hasher) { p ->
                    runs[s.id] = SourceRun(
                        s.name,
                        (if (p.reading != null) t(R.string.reading_x, p.reading.substringAfterLast('/')) else t(R.string.walking_dirs)) +
                            t(R.string.dirs_videos_suffix, n(p.dirsDone), n(p.videos)) + if (p.skipped > 0) t(R.string.skipped_suffix, p.skipped) else "",
                        running = true, paused = false,
                    )
                }
                return when (out) {
                    is ScanOutcome.Done -> finish(s, clean, out)
                    is ScanOutcome.Paused -> t(R.string.src_paused, s.name, describe(out.state))
                    ScanOutcome.Cancelled -> { dao.deleteScanState(s.id); t(R.string.src_cancelled, s.name) }
                    is ScanOutcome.Failed -> {
                        dao.update(s.copy(connected = false, lastError = friendly(out.error)))
                        t(R.string.src_cut, s.name, friendly(out.error))
                    }
                }
            }
        }
    }

    /** Beta 57: cuántos escaneos de carpeta terminaron (Explorar se pone al día) y qué dijo el último, por fuente. */
    var folderScansDone by mutableIntStateOf(0); private set
    val folderLines = mutableStateMapOf<Long, String>()

    /**
     * Beta 57: «Volver a escanear esta carpeta» (Explorar): solo [dir] y lo de adentro. Agrega lo nuevo, reconoce lo
     * movido por la huella y marca como faltante solo lo de esa carpeta (con la misma regla: si no responde, nada).
     * No toca el escaneo pausado de la fuente entera. Devuelve false si esa fuente ya se está escaneando.
     */
    fun scanFolder(sourceId: Long, name: String, dir: String): Boolean = synchronized(jobs) {
        if (jobs[sourceId]?.isActive == true) return false
        val ctl = ScanControl()
        controls[sourceId] = ctl
        runs[sourceId] = SourceRun(name, t(R.string.connecting), running = true, paused = false)
        folderLines.remove(sourceId)
        keepAlive()
        scope.launch {
            val label = name + if (dir.isEmpty()) "" else " / " + dir.substringAfterLast('/')
            val line = try {
                val s = dao.source(sourceId) ?: throw IOException(t(R.string.source_gone))
                scanDir(s, dir, label, ctl)
            } catch (e: Exception) {
                t(R.string.label_err_untouched, label, friendly(e))
            }
            lines[sourceId] = line
            folderLines[sourceId] = line
            synchronized(jobs) { jobs.remove(sourceId); controls.remove(sourceId) }
            runs.remove(sourceId)
            folderScansDone++
            kickIdentify()
        }.also { jobs[sourceId] = it }
        true
    }

    private suspend fun scanDir(s: SourceRow, dir: String, label: String, ctl: ScanControl): String {
        val fs = try { open(s) } catch (e: Exception) { return t(R.string.label_noresp, label, friendly(e)) }
        fs.use {
            val skip = skipDirs(s, dao.sourcesNow())
            val base = storeSkipping(s, skip)
            // Para esta pasada, el índice es solo lo de esta carpeta; y no se guarda estado (no pisa el de la fuente entera).
            val sub = object : ScanStore by base {
                override suspend fun filesOf(sourceId: Long) = base.filesOf(sourceId).filter { insideDir(dir, it.path) }
                override suspend fun saveState(s: ScanStateRow) {}
            }
            val st = newPass(s.id, System.currentTimeMillis(), clean = false).copy(queue = dir)
            TimedHasher(fs).use { hasher ->
                val out = runPass(if (skip.isEmpty()) fs else SkipFs(fs, s, skip), st, sub, ctl, hasher) { p ->
                    runs[s.id] = SourceRun(
                        label,
                        (if (p.reading != null) t(R.string.reading_x, p.reading.substringAfterLast('/')) else t(R.string.walking_dirs)) +
                            t(R.string.dirs_videos_suffix, n(p.dirsDone), n(p.videos)),
                        running = true, paused = false,
                    )
                }
                return when (out) {
                    is ScanOutcome.Done -> {
                        if (out.moved.isNotEmpty()) dao.deleteFiles(out.moved.map { it.id })
                        if (out.missing.isNotEmpty()) dao.updateFiles(out.missing.map { it.copy(missing = true) })
                        ExtSubsRepo.refresh(dao.filesOf(s.id).filter { insideDir(dir, it.path) }.map { it.fingerprint })
                        out.missing.filter { !it.keepMissing }.takeIf { it.isNotEmpty() }?.let { ask(s, it, wholeFolder = false) }
                        val parts = buildList {
                            if (out.added > 0) add(t(R.string.new_n, n(out.added)))
                            if (out.moved.isNotEmpty()) add(t(R.string.moved_n, out.moved.size))
                            if (out.changed > 0) add(t(R.string.replaced_n, out.changed))
                            if (out.missing.isNotEmpty()) add(t(R.string.missing_n, out.missing.size))
                            if (out.skipped.isNotEmpty()) add(t(R.string.slow_skipped_n, out.skipped.size))
                        }
                        t(R.string.name_videos, label, n(out.videos)) + if (parts.isEmpty()) t(R.string.no_changes) else " (${parts.joinToString("; ")})."
                    }
                    is ScanOutcome.Paused, ScanOutcome.Cancelled -> t(R.string.label_cut, label)
                    is ScanOutcome.Failed -> t(R.string.label_cut_err, label, friendly(out.error))
                }
            }
        }
    }

    /** El índice sin lo que está en las subcarpetas [skip] (para el escaneo de [s], eso no existe: ni falta ni se mueve). */
    private fun storeSkipping(s: SourceRow, skip: Set<String>): ScanStore = if (skip.isEmpty()) store else object : ScanStore by store {
        override suspend fun filesOf(sourceId: Long) = store.filesOf(sourceId).filter { !underSkip(s, it.path, skip) }
    }

    /**
     * Carpetas anidadas (beta 40): saca de [s] las filas repetidas que la fuente de adentro ya tiene (mismo archivo del disco).
     * Las que la de adentro todavía no tiene se dejan: se limpian en el próximo escaneo, cuando ya estén.
     */
    private suspend fun dropNested(s: SourceRow, skip: Set<String>) {
        val mine = dao.filesOf(s.id).filter { underSkip(s, it.path, skip) }
        if (mine.isEmpty()) return
        val inner = dao.sourcesNow().filter { (insideOf(it, s) ?: "").isNotEmpty() }
        val there = inner.flatMap { o -> dao.filesOf(o.id).map { pathKey(o, joinPath(o.root, it.path)) } }.toHashSet()
        val dup = mine.filter { pathKey(s, joinPath(s.root, it.path)) in there }
        if (dup.isNotEmpty()) dao.deleteFiles(dup.map { it.id })
    }

    /**
     * Explorar: ruta (relativa a [s]) → huella de lo indexado, contando lo que indexan las carpetas anidadas
     * (la subcarpeta con fuente propia se ve indexada aunque la de afuera la saltee).
     */
    private suspend fun indexedPaths(s: SourceRow, files: List<FileRow>): Map<String, String> {
        val out = HashMap<String, String>()
        files.forEach { out[it.path] = it.fingerprint }
        for (o in dao.sourcesNow()) {
            val rel = insideOf(o, s)?.takeIf { it.isNotEmpty() } ?: continue
            // [rel] viene de pathKey (en la PC, en minúsculas): se arma con la ruta real de la fuente de adentro.
            val real = o.root.trim('/').takeLast(rel.length).takeIf { it.equals(rel, ignoreCase = true) } ?: rel
            dao.filesOf(o.id).filter { !it.missing }.forEach { out[joinPath(real, it.path)] = it.fingerprint }
        }
        return out
    }

    /** Pasada completa: recién ahora se puede decir que algo falta. */
    private suspend fun finish(s: SourceRow, clean: Boolean, d: ScanOutcome.Done): String {
        if (d.moved.isNotEmpty()) dao.deleteFiles(d.moved.map { it.id })
        if (clean) {
            if (d.missing.isNotEmpty()) dao.deleteFiles(d.missing.map { it.id })
        } else {
            if (d.missing.isNotEmpty()) dao.updateFiles(d.missing.map { it.copy(missing = true) })
            d.missing.filter { !it.keepMissing }.takeIf { it.isNotEmpty() }?.let { ask(s, it, wholeFolder = false) }
        }
        dao.update(s.copy(connected = true, lastScan = System.currentTimeMillis(), lastError = ""))
        dao.deleteScanState(s.id)
        // Beta 59: los .srt pueden haber cambiado sin que cambie el video: se releen (una vez por día por fuente).
        ExtSubsRepo.refresh(dao.filesOf(s.id).map { it.fingerprint }, s.id)
        val parts = buildList {
            if (d.added > 0) add(t(R.string.new_n, n(d.added)))
            if (d.moved.isNotEmpty()) add(t(R.string.moved_n, d.moved.size))
            if (d.changed > 0) add(t(R.string.replaced_n, d.changed))
            if (d.missing.isNotEmpty()) add(if (clean) t(R.string.removed_index_n, d.missing.size) else t(R.string.missing_n, d.missing.size))
            if (d.skipped.isNotEmpty()) add(t(R.string.slow_retry_n, d.skipped.size) + d.skipped.take(3).joinToString(", ") { it.substringAfterLast('/') })
        }
        return t(R.string.name_videos, s.name, n(d.videos)) + if (parts.isEmpty()) t(R.string.no_changes) else " (${parts.joinToString("; ")})."
    }

    /** Pausar: frena después del archivo que está leyendo y guarda qué falta. Queda pausada hasta "Seguir". */
    fun pause(id: Long) { synchronized(jobs) { controls[id]?.pause = true } }

    /** Seguir donde quedó. */
    fun resume(id: Long) = scope.launch {
        pausedAsk = pausedAsk.filter { it.sourceId != id }
        val st = dao.scanState(id) ?: return@launch
        val s = dao.source(id) ?: return@launch
        dao.saveScanState(st.copy(paused = false))
        start(s, st.clean)
    }

    /** Cancelar esta pasada: lo encontrado queda; la próxima empieza de cero (sin volver a leer huellas conocidas). */
    fun cancel(id: Long) = scope.launch {
        pausedAsk = pausedAsk.filter { it.sourceId != id }
        val running = synchronized(jobs) { controls[id]?.let { it.cancel = true; true } ?: false }
        if (!running) { dao.deleteScanState(id); runs.remove(id) }
    }

    fun pauseAll() { synchronized(jobs) { controls.values.forEach { it.pause = true } }; pauseAnalysis() }
    fun resumeAll() { runs.filterValues { it.paused }.keys.toList().forEach { resume(it) }; resumeAnalysis() }

    /**
     * Lee la huella con un límite de tiempo: un archivo que tarda (por ejemplo, uno de OneDrive que Windows tiene
     * que bajar de internet) se saltea y se reintenta en la próxima pasada. Así nada traba el escaneo.
     */
    private class TimedHasher(private val fs: SourceFs, private val seconds: Long = 30) : (Listed) -> String?, Closeable {
        private var ex: ExecutorService = Executors.newSingleThreadExecutor()
        override fun invoke(l: Listed): String? {
            val f = ex.submit(Callable { Fingerprint.of(l.size) { o, len -> fs.read(l.path, o, len) } })
            return try {
                f.get(seconds, TimeUnit.SECONDS)
            } catch (e: TimeoutException) {
                f.cancel(true); ex.shutdownNow(); ex = Executors.newSingleThreadExecutor(); null
            } catch (e: Exception) {
                null
            }
        }
        override fun close() { ex.shutdownNow() }
    }

    // ---------------- Corrección a mano (como NOVA) ----------------

    /**
     * El usuario eligió en TMDb qué es: [fps] pasan a ser esa peli o esa serie y quedan marcados como corregidos
     * (ningún escaneo los pisa; sobreviven a renombres porque van por huella). En series, [episodes] dice
     * temporada y capítulo de cada huella (si falta, sale del nombre del archivo). Devuelve la clave ("m…" / "t…").
     */
    suspend fun correct(fps: List<String>, movie: Boolean, tmdbId: Long, episodes: Map<String, Pair<Int, Int>> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val files = fps.flatMap { dao.filesWith(it) }
            val added = files.minOfOrNull { it.addedAt } ?: System.currentTimeMillis()
            val key = (if (movie) "m" else "t") + tmdbId
            saveTitle(key, if (movie) "movie" else "tv", tmdbId, added)
            val now = System.currentTimeMillis()
            fps.forEach { SuggestRepo.done(it) }
            dao.putMatches(fps.mapIndexed { i, fp ->
                if (movie) MatchRow(fp, "movie", tmdbId, manual = true, triedAt = now)
                else {
                    val se = episodes[fp] ?: dao.match(fp)?.takeIf { it.kind == "episode" }?.let { it.season to it.episode }
                        ?: (dao.filesWith(fp).firstOrNull()?.let { NameParser.parse(it.path) as? Guess.Episode }?.let { it.season to it.episode })
                        ?: (1 to i + 1)
                    MatchRow(fp, "episode", tmdbId, se.first, se.second, manual = true, triedAt = now)
                }
            })
            followed = if (movie) 0 else learnShow(fps, tmdbId)
            key
        }

    /** Beta 110: cuántos capítulos más se arreglaron solos con la última corrección (para el aviso). */
    @Volatile var followed = 0
        private set

    // ---------------- Nombres aprendidos (beta 110) ----------------
    // Al corregir un capítulo a mano, el nombre de serie del archivo («La Teoria del Big Bang») queda asociado a
    // la serie elegida: pasan en el momento todos los capítulos con ese nombre que estaban en Otros videos, y los
    // que lleguen después se identifican solos. «Volver a lo automático» lo olvida.

    private fun aliases() = app.getSharedPreferences("alias_series", Context.MODE_PRIVATE)

    private fun showName(path: String): String? = (NameParser.parse(path) as? Guess.Episode)?.let { NameParser.normalize(it.show) }?.ifEmpty { null }

    private suspend fun learnShow(fps: List<String>, tmdbId: Long): Int {
        if (!::app.isInitialized) return 0
        val names = fps.flatMap { dao.filesWith(it) }.mapNotNull { showName(it.path) }.toSet()
        if (names.isEmpty()) return 0
        aliases().edit().apply { names.forEach { putLong(it, tmdbId) } }.apply()
        val mine = fps.toSet()
        val others = dao.matchesNow().filter { it.kind == "other" && !it.manual && it.fingerprint !in mine }.map { it.fingerprint }.toSet()
        val now = System.currentTimeMillis()
        val rows = dao.filesNow().filter { it.fingerprint in others }.distinctBy { it.fingerprint }.mapNotNull { f ->
            val g = NameParser.parse(f.path) as? Guess.Episode ?: return@mapNotNull null
            if (NameParser.normalize(g.show) !in names) return@mapNotNull null
            MatchRow(f.fingerprint, "episode", tmdbId, g.season, g.episode, triedAt = now)
        }
        if (rows.isNotEmpty()) {
            dao.putMatches(rows)
            rows.forEach { SuggestRepo.done(it.fingerprint); WhyRepo.clear(it.fingerprint) }
            kickIdentify() // nombres y fechas de los capítulos nuevos
        }
        return rows.size
    }

    private fun aliasOf(name: String): Long? =
        if (::app.isInitialized) aliases().getLong(name, 0L).takeIf { it > 0 } else null

    /** Explorar (beta 38): una carpeta de la fuente. [offline]: no respondió y se muestra lo que sabe el índice (no se borra nada). */
    data class Explored(val entries: List<Entry>, val offline: Boolean, val error: String = "")

    suspend fun explore(sourceId: Long, dir: String): Explored = withContext(Dispatchers.IO) {
        val files = dao.filesOf(sourceId).filter { !it.missing }
        val s = dao.source(sourceId) ?: return@withContext Explored(emptyList(), true, t(R.string.source_gone_dot))
        val indexed = indexedPaths(s, files)
        try {
            val (dirs, list) = open(s).use { it.listAll(dir) }
            Explored(exploreEntries(dirs, list, indexed), offline = false)
        } catch (e: Exception) {
            val (dirs, list) = fromIndex(dir, files.associate { it.path to it.size })
            Explored(exploreEntries(dirs, list, indexed), offline = true, error = friendly(e))
        }
    }

    /**
     * Explorar → un video que no está en el índice: se lee su huella y entra como Otro video (sin que el identificador
     * lo pise mientras lo buscás en TMDb). Devuelve la huella. Si ya estaba (por ruta), la de siempre.
     */
    suspend fun addOne(sourceId: Long, path: String, size: Long): String = withContext(Dispatchers.IO) {
        val s = dao.source(sourceId) ?: throw IOException(t(R.string.source_gone))
        indexedPaths(s, dao.filesOf(sourceId).filter { !it.missing })[path]?.let { return@withContext it }
        val fp = open(s).use { fs -> Fingerprint.of(size) { o, len -> fs.read(path, o, len) } }
        val now = System.currentTimeMillis()
        if (dao.match(fp) == null) dao.putMatches(listOf(MatchRow(fp, "other", triedAt = now)))
        dao.insertFiles(listOf(FileRow(sourceId = sourceId, path = path, size = size, fingerprint = fp, addedAt = dao.firstAdded(fp) ?: now, lastSeen = now)))
        fp
    }

    /** Carpeta → serie (beta 48): un archivo de la carpeta con su huella y lo que se leyó. */
    data class Planned(val item: FolderItem, val fingerprint: String)

    /** Qué pasaría con cada video indexado de la carpeta de la regla (vista previa; no cambia nada). */
    suspend fun folderPlan(rule: FolderRule): List<Planned> = withContext(Dispatchers.IO) {
        val s = dao.source(rule.sourceId) ?: return@withContext emptyList()
        indexedPaths(s, dao.filesOf(s.id).filter { !it.missing })
            .filterKeys { insideDir(rule.dir, it) }
            .map { (path, fp) -> Planned(folderItem(rule, path), fp) }
            .distinctBy { it.fingerprint }
            .sortedWith(compareBy({ it.item.season ?: 999 }, { it.item.episode ?: 999 }, { it.item.path }))
    }

    /** Guarda la regla y pasa a la serie todo lo que tiene temporada y capítulo. Lo visto no se toca (va por serie y capítulo). */
    suspend fun assignFolder(rule: FolderRule): Int = withContext(Dispatchers.IO) {
        val plan = folderPlan(rule).filter { it.item.season != null && it.item.episode != null }
        FolderRepo.put(rule)
        if (plan.isEmpty()) return@withContext 0
        val added = plan.flatMap { dao.filesWith(it.fingerprint) }.minOfOrNull { it.addedAt } ?: System.currentTimeMillis()
        saveTitle("t${rule.tmdbId}", "tv", rule.tmdbId, added)
        val now = System.currentTimeMillis()
        dao.putMatches(plan.map { MatchRow(it.fingerprint, "episode", rule.tmdbId, it.item.season!!, it.item.episode!!, manual = true, triedAt = now) })
        plan.forEach { SuggestRepo.done(it.fingerprint) }
        kickIdentify() // trae los nombres de los capítulos
        plan.size
    }

    /** «Quitar asignación»: la carpeta vuelve a lo automático (lo que la regla puso en la serie se busca de nuevo). */
    suspend fun unassignFolder(rule: FolderRule) = withContext(Dispatchers.IO) {
        val fps = folderPlan(rule).map { it.fingerprint }
        FolderRepo.remove(rule)
        val mine = fps.filter { fp -> dao.match(fp)?.let { it.kind == "episode" && it.tmdbId == rule.tmdbId } == true }
        if (mine.isNotEmpty()) dao.deleteMatches(mine)
        showIds.clear()
        kickIdentify()
    }

    /** "No es peli ni serie": a Otros videos, y que TMDb no lo vuelva a buscar. */
    suspend fun markOther(fps: List<String>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        dao.putMatches(fps.map { MatchRow(it, "other", manual = true, triedAt = now) })
        fps.forEach { SuggestRepo.done(it) }
    }

    /** Corregir temporada y capítulo de un archivo de serie. */
    suspend fun setEpisode(fp: String, season: Int, episode: Int) = withContext(Dispatchers.IO) {
        val m = dao.match(fp) ?: return@withContext
        dao.putMatches(listOf(m.copy(season = season, episode = episode, manual = true)))
    }

    /** "Volver a lo automático": olvida la corrección y TMDb lo vuelve a buscar solo. */
    suspend fun automatic(fps: List<String>) = withContext(Dispatchers.IO) {
        if (::app.isInitialized) {
            val names = fps.flatMap { dao.filesWith(it) }.mapNotNull { showName(it.path) }
            if (names.isNotEmpty()) aliases().edit().apply { names.forEach { remove(it) } }.apply()
        }
        dao.deleteMatches(fps)
        showIds.clear()
        kickIdentify()
    }

    /** Búsqueda para corregir (pantalla "Buscar en TMDb"). */
    suspend fun search(query: String, year: Int?, movie: Boolean): Result<List<Tmdb.Hit>> = withContext(Dispatchers.IO) {
        runCatching { if (movie) Tmdb.searchMovie(query, year) else Tmdb.searchTv(query, year) }
    }

    // ---------------- TMDb, a la par del escaneo ----------------

    private val kick = Channel<Unit>(Channel.CONFLATED)
    private var identifier: Job? = null
    private val showLock = Mutex()
    private val titleLock = Mutex()
    private val showIds = HashMap<String, Long?>()
    private val showWhy = HashMap<String, String>()

    /** Beta 53: cómo se buscó y qué contestó TMDb, para la ficha del Otro video. */
    private fun missWhy(kind: String, title: String, year: Int?, top: Tmdb.Hit?): String {
        val asked = t(R.string.searched_as, kind, title) + (year?.let { " ($it)" } ?: "") + ". "
        return asked + if (top == null) t(R.string.tmdb_nothing)
        else t(R.string.closest_was, top.title) + (top.date.take(4).ifBlank { null }?.let { " ($it)" } ?: "") +
            t(R.string.not_close_enough)
    }

    /** Avisa que puede haber videos nuevos para identificar (arranca el identificador si hace falta). */
    fun kickIdentify() {
        synchronized(kick) {
            if (identifier == null) identifier = scope.launch { for (k in kick) identifyPending() }
        }
        kick.trySend(Unit)
        kickAnalyze()
    }

    // ---------------- Análisis técnico (beta 18, docs/REQUISITOS.md §5) ----------------

    private val analyzeKick = Channel<Unit>(Channel.CONFLATED)
    private var analyzer: Job? = null

    /** Avisa que puede haber archivos sin analizar. */
    fun kickAnalyze() {
        synchronized(analyzeKick) {
            if (analyzer == null) analyzer = scope.launch { for (k in analyzeKick) { analyzePending(); runCatching { scanExternalSubs() } } }
        }
        analyzeKick.trySend(Unit)
    }

    /** "Volver a analizar todo" (Ajustes). */
    suspend fun reanalyze() = withContext(Dispatchers.IO) { dao.forgetTech(); kickAnalyze() }

    /**
     * Lee los encabezados de lo que falta analizar, de a una fuente por vez en paralelo con las otras
     * (dentro de una fuente, de a un archivo: así la PC no se satura). Cada archivo tiene 60 s;
     * si la fuente está desconectada queda para la próxima.
     */
    private suspend fun analyzePending() {
        if (analysisPaused) return
        val fps = dao.unanalyzed(TECH_PARSER)
        if (fps.isEmpty()) return
        val sources = dao.sourcesNow().filter { it.connected }.associateBy { it.id }
        // Para cada huella, la copia a leer: la local primero.
        val plan = fps.mapNotNull { fp ->
            dao.filesWith(fp).filter { !it.missing && it.sourceId in sources }
                .minByOrNull { if (sources[it.sourceId]?.kind == "smb") 1 else 0 }
        }.groupBy { it.sourceId }
        if (plan.isEmpty()) return
        val total = plan.values.sumOf { it.size }
        val done = AtomicInteger()
        analyzing = t(R.string.analyzing_zero, n(total))
        keepAlive()
        try {
            coroutineScope {
                plan.forEach { (sid, files) ->
                    launch {
                        val fs = runCatching { open(sources.getValue(sid)) }.getOrNull() ?: return@launch
                        var ex = Executors.newSingleThreadExecutor()
                        try {
                            for (f in files) {
                                if (analysisPaused) break
                                val job = ex.submit(Callable {
                                    analyze({ off, len -> fs.read(f.path, off, len) }, f.size, f.path)
                                })
                                val row = try {
                                    job.get(60, TimeUnit.SECONDS).toRow(f.fingerprint, System.currentTimeMillis())
                                } catch (e: TimeoutException) {
                                    // Tardó demasiado (archivo de OneDrive, PC lenta): se reintenta la próxima.
                                    job.cancel(true); ex.shutdownNow(); ex = Executors.newSingleThreadExecutor()
                                    null
                                } catch (e: Exception) {
                                    TechRow(f.fingerprint, ok = false, error = (e.cause ?: e).message ?: e.javaClass.simpleName,
                                        analyzedAt = System.currentTimeMillis(), parser = TECH_PARSER)
                                }
                                if (row != null) dao.putTech(row)
                                analyzing = t(R.string.analyzing_of, n(done.incrementAndGet()), n(total))
                            }
                        } finally {
                            ex.shutdownNow()
                            runCatching { fs.close() }
                        }
                    }
                }
            }
        } finally {
            analyzing = null
        }
    }

    /** "Volver a buscar en TMDb": olvida lo no reconocido (nunca lo corregido a mano) y lo busca de nuevo. */
    suspend fun reidentify() = withContext(Dispatchers.IO) {
        forgetOthers()
        kickIdentify()
    }

    /**
     * Beta 59: versión de las reglas de reconocimiento (NameParser, Match, findMovie/findShow). Subirla cada vez que
     * cambian: la primera vez que se abre la beta nueva se vuelve a buscar lo no reconocido.
     */
    private const val RECOGNIZER = 110
    private const val RETRY_EVERY = 7 * 24 * 3600_000L

    /** Cuándo se buscó de nuevo lo no reconocido por última vez (a mano o sola). */
    var lastRetry by mutableLongStateOf(0L); private set

    private suspend fun forgetOthers() {
        dao.forgetOthers()
        showIds.clear(); showWhy.clear()
        lastRetry = System.currentTimeMillis()
        if (::app.isInitialized) app.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit()
            .putLong("tmdbRetry", lastRetry).putInt("tmdbRules", RECOGNIZER).apply()
    }

    /**
     * Beta 59: una vez por semana, y al estrenar reglas nuevas, vuelve a buscar solo lo no reconocido (nunca lo
     * corregido a mano ni lo marcado «No es peli ni serie»). Antes prueba que TMDb conteste: sin red no se olvida nada.
     */
    private suspend fun autoRetry() {
        if (!::app.isInitialized) return
        val rules = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getInt("tmdbRules", 0)
        if (rules == RECOGNIZER && System.currentTimeMillis() - lastRetry < RETRY_EVERY) return
        if (dao.matchesNow().none { it.kind == "other" && !it.manual }) {
            lastRetry = System.currentTimeMillis()
            app.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putLong("tmdbRetry", lastRetry).putInt("tmdbRules", RECOGNIZER).apply()
            return
        }
        if (runCatching { Tmdb.searchMovie("Matrix", 1999) }.isFailure) return
        forgetOthers()
    }

    val tmdbBusy: Boolean get() = tmdb != null

    /**
     * Busca en TMDb lo que todavía no se identificó (docs/REQUISITOS.md §2b y §4), varios a la vez.
     * Peli → por título y año. Capítulo → la serie (una sola búsqueda por serie). Lo demás → "Otros videos".
     * Si TMDb no responde se corta y queda pendiente para la próxima.
     */
    private suspend fun identifyPending() {
        if (!Tmdb.hasKey) { tmdbLine = t(R.string.tmdb_no_key_scan); return }
        val movies = AtomicInteger(); val episodes = AtomicInteger(); val others = AtomicInteger(); val done = AtomicInteger()
        val sem = Semaphore(4)
        try {
            autoRetry()
            while (true) {
                val fps = dao.unmatched()
                if (fps.isEmpty()) break
                if (tmdb == null) { tmdb = t(R.string.matching_tmdb); keepAlive() }
                val total = done.get() + fps.size
                coroutineScope {
                    fps.take(40).map { fp ->
                        async {
                            sem.withPermit {
                                when (identifyOne(fp)) { "movie" -> movies.incrementAndGet(); "episode" -> episodes.incrementAndGet(); else -> others.incrementAndGet() }
                                tmdb = t(R.string.matching_tmdb_of, n(done.incrementAndGet()), n(total))
                            }
                        }
                    }.awaitAll()
                }
            }
            if (done.get() > 0) tmdbLine = t(R.string.tmdb_matched_summary, movies.get(), episodes.get(), others.get())
            fetchSeasons()
            suggestPending()
        } catch (e: Tmdb.BadKey) {
            tmdbLine = t(R.string.tmdb_key_rejected_scan)
        } catch (e: Exception) {
            tmdbLine = t(R.string.tmdb_noresp_next, friendly(e))
        } finally {
            tmdb = null
        }
    }

    /**
     * Nombre, estreno e imagen de cada capítulo (beta 21): una consulta por temporada que hay en el disco.
     * Se vuelve a pedir si apareció un capítulo que TMDb no tenía (como mucho una vez por día) y, una vez por
     * semana, las temporadas que se están emitiendo (TMDb corrige fechas).
     */
    private suspend fun fetchSeasons() {
        val now = System.currentTimeMillis()
        val day = 24 * 3600_000L
        val recent = java.time.LocalDate.now().minusDays(60).toString()
        val onDisk = dao.matchesNow().filter { it.kind == "episode" && it.tmdbId > 0 }
            .groupBy { it.tmdbId to it.season }.mapValues { (_, l) -> l.map { it.episode }.toSet() }
        val fetched = dao.seasonFetches().associate { (it.tmdbId to it.season) to it.fetchedAt }
        val todo = onDisk.filter { (k, eps) ->
            val at = fetched[k] ?: return@filter true
            val infos = dao.episodeInfosOf(k.first, k.second)
            val missing = eps.any { e -> infos.none { it.episode == e } }
            val airing = infos.isEmpty() || infos.any { it.airDate.isBlank() || it.airDate >= recent }
            (missing && now - at > day) || (airing && now - at > 7 * day)
        }.keys.toList()
        if (todo.isEmpty()) return
        val done = AtomicInteger()
        val sem = Semaphore(4)
        coroutineScope {
            todo.map { (id, season) ->
                async {
                    sem.withPermit {
                        val eps = Tmdb.season(id, season)
                        dao.putEpisodeInfos(eps.map { EpisodeInfoRow(id, season, it.number, it.name, it.airDate, it.still, it.overview) })
                        dao.putSeasonFetch(SeasonFetchRow(id, season, System.currentTimeMillis()))
                        tmdb = t(R.string.ep_dates_of, n(done.incrementAndGet()), n(todo.size))
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * Marcar en bloque (beta 26): capítulos del disco más los ya emitidos según TMDb, de las temporadas que
     * cumplen [want]. Trae de TMDb las temporadas que falten (como mucho una vez por día); sin internet, lo que ya se sabe.
     */
    suspend fun episodesFor(s: Show, want: (Int) -> Boolean): List<Pair<Int, Int>> = withContext(Dispatchers.IO) {
        val disk = s.episodes.map { it.season to it.number }.filter { want(it.first) }
        if (s.tmdbId <= 0) return@withContext knownEpisodes(disk, emptyList(), java.time.LocalDate.now().toString())
        val nums = (runCatching { Tmdb.seasonNumbers(s.tmdbId) }.getOrDefault(emptyList()) + s.seasons).distinct().filter(want)
        val fetched = dao.seasonFetches().filter { it.tmdbId == s.tmdbId }.associate { it.season to it.fetchedAt }
        val now = System.currentTimeMillis()
        for (n in nums) {
            val at = fetched[n]
            if (at != null && now - at < 24 * 3600_000L) continue
            runCatching {
                val eps = Tmdb.season(s.tmdbId, n)
                if (eps.isNotEmpty()) dao.putEpisodeInfos(eps.map { EpisodeInfoRow(s.tmdbId, n, it.number, it.name, it.airDate, it.still, it.overview) })
                dao.putSeasonFetch(SeasonFetchRow(s.tmdbId, n, now))
            }
        }
        knownEpisodes(disk, nums.flatMap { dao.episodeInfosOf(s.tmdbId, it) }, java.time.LocalDate.now().toString())
    }

    /**
     * Próximamente en la ficha (beta 41): los capítulos que todavía no salieron, de la última temporada del disco
     * en adelante. Pide a TMDb esas temporadas como mucho una vez por día; sin internet, lo que ya se sabe.
     */
    suspend fun upcomingFor(s: Show): List<EpisodeInfoRow> = withContext(Dispatchers.IO) {
        if (s.tmdbId <= 0) return@withContext emptyList()
        val from = s.seasons.filter { it > 0 }.maxOrNull() ?: 1
        val nums = (runCatching { Tmdb.seasonNumbers(s.tmdbId) }.getOrDefault(emptyList()) + from).distinct().filter { it >= from }
        val fetched = dao.seasonFetches().filter { it.tmdbId == s.tmdbId }.associate { it.season to it.fetchedAt }
        val now = System.currentTimeMillis()
        for (n in nums) {
            val at = fetched[n]
            if (at != null && now - at < 24 * 3600_000L) continue
            runCatching {
                val eps = Tmdb.season(s.tmdbId, n)
                if (eps.isNotEmpty()) dao.putEpisodeInfos(eps.map { EpisodeInfoRow(s.tmdbId, n, it.number, it.name, it.airDate, it.still, it.overview) })
                dao.putSeasonFetch(SeasonFetchRow(s.tmdbId, n, now))
            }
        }
        upcomingEpisodes(nums.flatMap { dao.episodeInfosOf(s.tmdbId, it) }, s.episodes.map { it.season to it.number }.toSet(), java.time.LocalDate.now().toString())
    }

    private val subsCache = java.util.concurrent.ConcurrentHashMap<String, List<ExternalSub>>()

    /**
     * Beta 43: subtítulos en archivos aparte, al lado del video (se mira la carpeta en el momento, la copia local primero).
     * Si ninguna fuente responde, lista vacía (no se guarda: se vuelve a mirar la próxima vez).
     */
    /** Beta 68: los bajados de OpenSubtitles que quedaron en Documentos (la carpeta del video no dejaba escribir). */
    private fun docSubs(fp: String) = OpenSubs.inDocuments(fp).map { (f, lang) -> ExternalSub(f.name, lang, false, f.extension.lowercase()) }

    /** Beta 68: se guardó un subtítulo nuevo al lado del video: la ficha y el filtro lo vuelven a mirar. */
    fun forgetSubs(fp: String) { subsCache.remove(fp); ExtSubsRepo.refresh(listOf(fp)) }

    suspend fun externalSubsOf(fp: String): List<ExternalSub> = withContext(Dispatchers.IO) {
        subsCache[fp]?.takeIf { !ExtSubsRepo.isStale(fp) }?.let { return@withContext it }
        val sources = dao.sourcesNow().associateBy { it.id }
        for (f in dao.filesWith(fp).filter { !it.missing }.sortedBy { if (sources[it.sourceId]?.kind == "smb") 1 else 0 }) {
            val s = sources[f.sourceId] ?: continue
            val list = runCatching { open(s).use { it.listAll(f.path.substringBeforeLast('/', "")) } }.getOrNull() ?: continue
            val out = externalSubs(f.path.substringAfterLast('/'), list.second.map { it.path.substringAfterLast('/') }) + docSubs(fp)
            subsCache[fp] = out
            ExtSubsRepo.putAll(mapOf(fp to out.map { it.lang }.filter { it.isNotBlank() }.toSet()))
            return@withContext out
        }
        emptyList()
    }

    /**
     * Beta 55: subtítulos externos de lo que todavía no se miró, para el filtro. Una lectura por carpeta; las fuentes
     * desconectadas quedan para la próxima (no se guarda nada de ellas).
     */
    private suspend fun scanExternalSubs() {
        val sources = dao.sourcesNow().filter { it.connected }.associateBy { it.id }
        val todo = dao.filesNow().filter { !it.missing && it.sourceId in sources && (ExtSubsRepo.langs(it.fingerprint) == null || ExtSubsRepo.isStale(it.fingerprint)) }
            .distinctBy { it.fingerprint }
        if (todo.isEmpty()) return
        for ((sid, files) in todo.groupBy { it.sourceId }) {
            val fs = runCatching { open(sources.getValue(sid)) }.getOrNull() ?: continue
            try {
                for ((dir, inDir) in files.groupBy { it.path.substringBeforeLast('/', "") }) {
                    if (analysisPaused) return
                    val names = runCatching { fs.listAll(dir).second.map { it.path.substringAfterLast('/') } }.getOrNull() ?: continue
                    inDir.forEach { subsCache.remove(it.fingerprint) }
                    ExtSubsRepo.putAll(inDir.associate { f ->
                        f.fingerprint to (externalSubs(f.path.substringAfterLast('/'), names) + docSubs(f.fingerprint)).map { it.lang }.filter { it.isNotBlank() }.toSet()
                    })
                }
            } finally { runCatching { fs.close() } }
        }
    }

    /** Identifica una huella y lo guarda. Devuelve el tipo ("movie", "episode" u "other"). */
    private suspend fun identifyOne(fp: String): String {
        val copies = dao.filesWith(fp)
        val file = copies.firstOrNull() ?: return "other"
        val now = System.currentTimeMillis()
        val added = copies.minOf { it.addedAt }
        // Carpeta asignada a una serie (beta 48): manda sobre el nombre del archivo.
        for (c in copies) {
            val r = FolderRepo.ruleFor(c.sourceId, c.path) ?: continue
            val it = folderItem(r, c.path)
            if (it.season == null || it.episode == null) continue
            touchTitle("t${r.tmdbId}", added)
            dao.putMatches(listOf(MatchRow(fp, "episode", r.tmdbId, it.season, it.episode, triedAt = now)))
            return "episode"
        }
        val why = StringBuilder()
        val row = when (val g = NameParser.parse(file.path)) {
            is Guess.Movie -> findMovie(g, added, why)?.let { MatchRow(fp, "movie", it, triedAt = now) }
            is Guess.Episode -> {
                val key = NameParser.normalize(g.show) + "|" + (g.year ?: "")
                val id = aliasOf(NameParser.normalize(g.show)) ?: showLock.withLock {
                    if (key in showIds) showIds[key].also { if (it == null) why.append(showWhy[key].orEmpty()) }
                    else findShow(g, added, why).also { showIds[key] = it; showWhy[key] = why.toString() }
                }
                id?.let { touchTitle("t$it", added); MatchRow(fp, "episode", it, g.season, g.episode, triedAt = now) }
            }
            Guess.Personal -> { why.append(NameParser.personalWhy(file.path)); null }
        } ?: MatchRow(fp, "other", triedAt = now)
        dao.putMatches(listOf(row))
        if (row.kind == "other") WhyRepo.put(fp, why.toString().ifBlank { t(R.string.no_title_from_name) }) else WhyRepo.clear(fp)
        return row.kind
    }

    /**
     * «¿Es esta?» (beta 37): para lo que quedó en Otros videos sin que nadie lo marque, busca con tolerancia
     * (variantes del nombre, parecido por ortografía) y guarda la mejor sugerencia. Nunca asigna nada sola.
     */
    private suspend fun suggestPending() {
        val todo = dao.matchesNow().filter { it.kind == "other" && !it.manual && SuggestRepo.needs(it.fingerprint) }
        if (todo.isEmpty()) return
        val done = AtomicInteger()
        val sem = Semaphore(3)
        coroutineScope {
            todo.map { m ->
                async {
                    sem.withPermit {
                        val file = dao.filesWith(m.fingerprint).firstOrNull()
                        val s = when (val g = file?.let { NameParser.parse(it.path) }) {
                            is Guess.Movie -> suggest(g.title, g.year, true)
                            is Guess.Episode -> suggest(g.show, g.year, false)
                            else -> null
                        }
                        SuggestRepo.put(m.fingerprint, s)
                        if (s == null) WhyRepo.append(m.fingerprint, t(R.string.nothing_similar))
                        tmdb = t(R.string.similar_of, n(done.incrementAndGet()), n(todo.size))
                    }
                }
            }.awaitAll()
        }
    }

    private fun suggest(query: String, year: Int?, movie: Boolean): Suggestion? {
        val hits = LinkedHashMap<Long, Tmdb.Hit>()
        for (q in queryVariants(query)) (if (movie) Tmdb.searchMovie(q, null) else Tmdb.searchTv(q, null)).forEach { hits.putIfAbsent(it.id, it) }
        val list = hits.values.toList()
        val i = pickSuggestion(query, year, list.map { Candidate(it.title, it.original, it.date) }) ?: return null
        val h = list[i]
        return Suggestion(movie, h.id, h.title, h.original, h.date, h.poster)
    }

    private fun cands(hits: List<Tmdb.Hit>) = hits.map { Candidate(it.title, it.original, it.date) }

    /** Beta 110: los 3 primeros resultados, comparados también con sus otros nombres de TMDb. */
    private fun byAltTitles(query: String, year: Int?, hits: List<Tmdb.Hit>, tv: Boolean): Int? {
        val top = hits.take(3)
        if (top.isEmpty()) return null
        val alts = top.map { h -> runCatching { Tmdb.altTitles(h.id, tv) }.getOrDefault(emptyList()) }
        return pickByAltTitles(query, year, cands(top), alts, show = tv)
    }

    private suspend fun findMovie(g: Guess.Movie, added: Long, why: StringBuilder = StringBuilder()): Long? {
        val first = Tmdb.searchMovie(g.title, g.year)
        var hits = if (first.isEmpty() && g.year != null) Tmdb.searchMovie(g.title, null) else first
        var i = pickCandidate(g.title, g.year, cands(hits))
        val shown = hits
        fun take(more: List<Tmdb.Hit>, j: Int?) { if (i == null && j != null) { hits = more; i = j } }
        // Beta 53: reestreno o edición especial («Avengers Endgame Encore IMAX 2026» = «Avengers: Endgame» 2019).
        if (i == null) stripEdition(g.title)?.let { plain ->
            val more = Tmdb.searchMovie(plain, null)
            take(more, pickRerelease(plain, g.year, cands(more)))
        }
        // Beta 58: con el año salió otra cosa, pero sin año está con el título casi igual («The Godfather Coda» 1990 → 2020).
        if (i == null && g.year != null && first.isNotEmpty()) {
            val more = Tmdb.searchMovie(g.title, null)
            take(more, pickCandidate(g.title, g.year, cands(more)))
        }
        // Beta 58: el nombre está en castellano de España o en inglés («Guerra fantasma», «F1 The Movie»).
        for (lang in listOf("es-ES", "en-US")) {
            if (i != null) break
            val y = Tmdb.searchMovie(g.title, g.year, lang)
            val more = if (y.isEmpty() && g.year != null) Tmdb.searchMovie(g.title, null, lang) else y
            take(more, pickCandidate(g.title, g.year, cands(more)))
        }
        // Beta 110: con los títulos alternativos de TMDb (latino, argentino…).
        if (i == null) take(shown, byAltTitles(g.title, g.year, shown, tv = false))
        val k = i ?: run { why.append(missWhy("peli", g.title, g.year, shown.firstOrNull())); return null }
        val id = hits[k].id
        saveTitle("m$id", "movie", id, added)
        return id
    }

    private suspend fun findShow(g: Guess.Episode, added: Long, why: StringBuilder = StringBuilder()): Long? {
        val first = Tmdb.searchTv(g.show, g.year)
        var hits = if (first.isEmpty() && g.year != null) Tmdb.searchTv(g.show, null) else first
        var i = pickCandidate(g.show, g.year, cands(hits), show = true)
        val shown = hits
        fun take(more: List<Tmdb.Hit>, j: Int?) { if (i == null && j != null) { hits = more; i = j } }
        if (i == null && g.year != null && first.isNotEmpty()) {
            val more = Tmdb.searchTv(g.show, null)
            take(more, pickCandidate(g.show, g.year, cands(more), show = true))
        }
        for (lang in listOf("es-ES", "en-US")) {
            if (i != null) break
            val y = Tmdb.searchTv(g.show, g.year, lang)
            val more = if (y.isEmpty() && g.year != null) Tmdb.searchTv(g.show, null, lang) else y
            take(more, pickCandidate(g.show, g.year, cands(more), show = true))
        }
        if (i == null) take(shown, byAltTitles(g.show, g.year, shown, tv = true))
        val k = i ?: run { why.append(missWhy("serie", g.show, g.year, shown.firstOrNull())); return null }
        val id = hits[k].id
        saveTitle("t$id", "tv", id, added)
        return id
    }

    /** Guarda los datos de la peli o serie (una vez). La fecha de agregada queda en la más vieja de sus versiones. */
    private suspend fun saveTitle(key: String, type: String, id: Long, added: Long) = titleLock.withLock {
        val old = dao.title(key)
        if (old != null) {
            if (added < old.addedAt) dao.putTitle(old.copy(addedAt = added))
            return@withLock
        }
        val d = if (type == "movie") Tmdb.movie(id) else Tmdb.tv(id)
        dao.putTitle(
            TitleRow(
                key = key, tmdbId = id, type = type, title = d.title, originalTitle = d.original, overview = d.overview,
                releaseDate = d.date, poster = d.poster, backdrop = d.backdrop, rating = d.rating, imdbId = d.imdbId,
                addedAt = added, fetchedAt = System.currentTimeMillis(),
                collectionId = if (type == "movie") d.collectionId else 0, collection = d.collection,
            ),
        )
    }

    private var collectionsDone = false

    /**
     * Beta 35: las pelis que ya estaban antes de las sagas no saben a cuál pertenecen (-1). Se completan una vez,
     * en segundo plano y de a pocas a la vez. Si falla alguna, queda para la próxima vez que se abra la app.
     */
    suspend fun fillCollections() = withContext(Dispatchers.IO) {
        if (collectionsDone || !Tmdb.hasKey) return@withContext
        collectionsDone = true
        val todo = dao.titlesNow().filter { it.type == "movie" && it.collectionId < 0 }
        val gate = kotlinx.coroutines.sync.Semaphore(3)
        kotlinx.coroutines.coroutineScope {
            todo.forEach { t ->
                launch {
                    gate.acquire()
                    try {
                        val d = runCatching { Tmdb.movie(t.tmdbId) }.getOrNull() ?: return@launch
                        titleLock.withLock {
                            val now = dao.title(t.key) ?: return@withLock
                            dao.putTitle(now.copy(collectionId = d.collectionId, collection = d.collection))
                        }
                    } finally { gate.release() }
                }
            }
        }
    }

    private val relangRunning = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * 2026-12-10: si cambió el idioma de la app, vuelve a pedir a TMDb, en segundo plano, los títulos, resúmenes,
     * nombres de sagas y capítulos en el idioma nuevo. Lo visto, el progreso, las imágenes y las correcciones
     * no se tocan: solo se reemplazan los textos. Si algo falla, se reintenta la próxima vez que se abra la app.
     */
    fun relang() {
        if (!Tmdb.hasKey || !relangRunning.compareAndSet(false, true)) return
        scope.launch {
            try {
                val prefs = app.getSharedPreferences("tmdb", Context.MODE_PRIVATE)
                val want = Tmdb.lang()
                // Antes de esto todo se pedía en es-AR.
                if ((prefs.getString("lang", null) ?: "es-AR") == want) return@launch
                val failed = java.util.concurrent.atomic.AtomicBoolean(false)
                val gate = kotlinx.coroutines.sync.Semaphore(3)
                kotlinx.coroutines.coroutineScope {
                    dao.titlesNow().forEach { t ->
                        launch {
                            gate.withPermit {
                                val d = runCatching { if (t.type == "movie") Tmdb.movie(t.tmdbId) else Tmdb.tv(t.tmdbId) }.getOrNull()
                                if (d == null) failed.set(true)
                                else titleLock.withLock {
                                    val now = dao.title(t.key) ?: return@withLock
                                    dao.putTitle(now.copy(
                                        title = d.title.ifBlank { now.title }, overview = d.overview.ifBlank { now.overview }, poster = d.poster.ifBlank { now.poster },
                                        collection = if (now.collectionId > 0 && d.collectionId == now.collectionId) d.collection.ifBlank { now.collection } else now.collection,
                                    ))
                                }
                            }
                        }
                    }
                }
                dao.clearSeasonFetches()
                runCatching { fetchSeasons() }.onFailure { failed.set(true) }
                SagaRepo.forgetNames()
                SoonRepo.stale()
                if (Tmdb.lang() == want && !failed.get()) prefs.edit().putString("lang", want).apply()
            } finally {
                relangRunning.set(false)
            }
        }
    }

    private suspend fun touchTitle(key: String, added: Long) = titleLock.withLock {
        val old = dao.title(key) ?: return@withLock
        if (added < old.addedAt) dao.putTitle(old.copy(addedAt = added))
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
        synchronized(jobs) { controls[s.id]?.cancel = true }
        synchronized(jobs) { jobs[s.id] }?.join()
        dao.deleteScanState(s.id)
        runs.remove(s.id); lines.remove(s.id)
        pausedAsk = pausedAsk.filter { it.sourceId != s.id }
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
