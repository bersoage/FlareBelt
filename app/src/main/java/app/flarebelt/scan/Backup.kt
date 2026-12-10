package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.data.LibDb
import app.flarebelt.data.SourceRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup y restauración (beta 61, docs/REQUISITOS.md §11). Un .zip con TODO: el índice (fuentes, PCs con IP, usuario
 * y contraseña, correcciones, lo visto, excluidos) y los ajustes (Simkl con su sesión, carpetas asignadas, imágenes
 * elegidas, Próximamente…). Ber pidió que vaya con las contraseñas: quien tenga el archivo puede entrar a la PC.
 *
 * - Exportar: a Documentos/FlareBelt de la tele y a la carpeta «FlareBelt backup» de una fuente de la PC.
 * - Copia automática: una vez por día a esa carpeta de la PC; quedan las últimas 7.
 * - Restaurar: se deja todo listo en una carpeta y la app se reinicia; al arrancar, antes de abrir el índice o los
 *   ajustes, se pone en su lugar ([applyPending]).
 * - Tele reseteada: al agregar la primera carpeta de la PC, si tiene backups, se ofrece restaurar.
 */
object Backup {
    private val PREFS = listOf("ajustes", "carpetas", "porque", "proximamente", "sagas", "simkl", "subs_externos", "sugerencias", "imagenes", "opensubtitles", "subs_online")
    const val DIR = "FlareBelt backup"
    private const val PREFIX = "FlareBelt-backup-"
    private const val KEEP = 7
    private const val DAY = 24 * 3600_000L

    /** Un backup encontrado: dónde está, de cuándo y cómo leerlo. */
    class Found(val where: String, val name: String, val date: Long, val read: () -> ByteArray)

    var status by mutableStateOf<String?>(null)
    /** Tele recién reseteada: backups encontrados en la carpeta que se acaba de agregar (MainActivity pregunta). */
    var offer by mutableStateOf<List<Found>?>(null)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    fun localDir(): File = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "FlareBelt")

    /** La fuente de la PC donde va la copia automática: la elegida o, si nunca se eligió, la primera de la PC. 0 = ninguna. */
    fun target(ctx: Context, sources: List<SourceRow>): SourceRow? {
        val smb = sources.filter { it.kind == "smb" }
        val p = prefs(ctx)
        if (!p.contains("backupSource")) return smb.firstOrNull()
        val id = p.getLong("backupSource", 0)
        return smb.firstOrNull { it.id == id }
    }

    fun choose(ctx: Context, id: Long) { prefs(ctx).edit().putLong("backupSource", id).apply(); targetChanged++ }
    var targetChanged by mutableStateOf(0); private set

    val lastCopy get() = lastCopyState
    private var lastCopyState by mutableStateOf(0L)
    fun load(ctx: Context) { lastCopyState = prefs(ctx).getLong("backupLast", 0) }

    private fun stamp(t: Long) = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(t))
    private fun dateOf(name: String): Long =
        runCatching { SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).parse(name.removePrefix(PREFIX).removeSuffix(".zip"))!!.time }.getOrDefault(0)

    /** El .zip con todo. */
    fun build(ctx: Context): ByteArray {
        val db = LibDb.get(ctx)
        db.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("indice.db")); z.write(ctx.getDatabasePath(LibDb.NAME).readBytes()); z.closeEntry()
            val dir = File(ctx.applicationInfo.dataDir, "shared_prefs")
            for (n in PREFS) {
                val f = File(dir, "$n.xml")
                if (!f.exists()) continue
                z.putNextEntry(ZipEntry("prefs/$n.xml")); z.write(f.readBytes()); z.closeEntry()
            }
            z.putNextEntry(ZipEntry("leeme.txt"))
            z.write(("Backup de FlareBelt (${app.flarebelt.BuildConfig.VERSION_NAME}) del ${Date()}.\n" +
                "Tiene las contraseñas de las PCs y la sesión de Simkl: guardalo en un lugar tuyo.\n").toByteArray())
            z.closeEntry()
        }
        return out.toByteArray()
    }

    /** Exporta a la tele (Documentos/FlareBelt) y a la PC elegida. Devuelve qué pasó, para mostrarlo. */
    suspend fun exportNow(ctx: Context): String = withContext(Dispatchers.IO) {
        val data = runCatching { build(ctx) }.getOrElse { return@withContext t(R.string.backup_build_failed, it.message) }
        val name = PREFIX + stamp(System.currentTimeMillis()) + ".zip"
        val done = ArrayList<String>()
        val failed = ArrayList<String>()
        runCatching {
            val d = localDir().apply { mkdirs() }
            File(d, name).writeBytes(data)
            d.listFiles()?.filter { it.name.startsWith(PREFIX) }?.sortedByDescending { it.name }?.drop(KEEP)?.forEach { it.delete() }
        }.onSuccess { done += t(R.string.tv_documents) }.onFailure { failed += t(R.string.tv_err, it.message) }
        val t = target(ctx, Library.dao.sourcesNow())
        if (t != null) toPc(t, name, data).onSuccess { done += "«${t.name}» / $DIR" }.onFailure { failed += "«${t.name}»: ${Library.friendly(it)}" }
        if (done.isNotEmpty()) markCopied(ctx)
        val msg = (if (done.isNotEmpty()) t(R.string.backup_saved_in) + done.joinToString(t(R.string.and_join)) + "." else t(R.string.backup_not_saved)) +
            (if (failed.isNotEmpty()) t(R.string.failed_in) + failed.joinToString("; ") + "." else "")
        status = msg
        msg
    }

    private fun markCopied(ctx: Context) {
        lastCopyState = System.currentTimeMillis()
        prefs(ctx).edit().putLong("backupLast", lastCopyState).apply()
    }

    private fun toPc(s: SourceRow, name: String, data: ByteArray) = runCatching {
        Library.open(s).use { fs ->
            fs.write("$DIR/$name", data)
            val old = fs.listAll(DIR).second.filter { it.path.substringAfterLast('/').startsWith(PREFIX) }
                .sortedByDescending { it.path }.drop(KEEP)
            old.forEach { runCatching { fs.delete(it.path) } }
        }
    }

    /** Copia automática: como mucho una vez por día, a la PC elegida. Si no responde, se intenta la próxima. */
    suspend fun autoCopy(ctx: Context) = withContext(Dispatchers.IO) {
        if (System.currentTimeMillis() - prefs(ctx).getLong("backupLast", 0) < DAY) return@withContext
        val t = target(ctx, Library.dao.sourcesNow()) ?: return@withContext
        if (Library.dao.sourcesNow().size <= 1 && Library.dao.matchesNow().isEmpty()) return@withContext // nada que guardar todavía
        val data = runCatching { build(ctx) }.getOrNull() ?: return@withContext
        toPc(t, PREFIX + stamp(System.currentTimeMillis()) + ".zip", data).onSuccess { markCopied(ctx) }
    }

    /** Los backups que hay en la tele y en todas las fuentes de la PC, el más nuevo primero. */
    suspend fun findAll(): List<Found> = withContext(Dispatchers.IO) {
        val out = ArrayList<Found>()
        runCatching {
            localDir().listFiles()?.filter { it.name.startsWith(PREFIX) && it.name.endsWith(".zip") }?.forEach { f ->
                out += Found(t(R.string.tv_documents), f.name, dateOf(f.name)) { f.readBytes() }
            }
        }
        for (s in Library.dao.sourcesNow().filter { it.kind == "smb" }) out += inSource(s)
        out.sortedByDescending { it.date }
    }

    private fun inSource(s: SourceRow): List<Found> = runCatching {
        Library.open(s).use { fs ->
            fs.listAll(DIR).second.filter { it.path.substringAfterLast('/').let { n -> n.startsWith(PREFIX) && n.endsWith(".zip") } }.map { l ->
                val n = l.path.substringAfterLast('/')
                Found("«${s.name}» / $DIR", n, dateOf(n)) { Library.open(s).use { it.read(l.path, 0, l.size.toInt()) } }
            }
        }
    }.getOrDefault(emptyList())

    /** Tele recién reseteada (primera carpeta, nada visto): si la carpeta tiene backups, se ofrece restaurar. Una sola vez. */
    suspend fun checkNewSource(ctx: Context, id: Long) = withContext(Dispatchers.IO) {
        val p = prefs(ctx)
        if (p.getBoolean("backupOffered", false)) return@withContext
        val sources = Library.dao.sourcesNow()
        if (sources.size != 1) { p.edit().putBoolean("backupOffered", true).apply(); return@withContext }
        val s = sources.firstOrNull { it.id == id && it.kind == "smb" } ?: return@withContext
        val found = inSource(s).sortedByDescending { it.date }
        p.edit().putBoolean("backupOffered", true).apply()
        if (found.isNotEmpty()) offer = found
    }

    /** Deja el backup listo para ponerse en su lugar y reinicia la app. */
    suspend fun restore(ctx: Context, f: Found): String? = withContext(Dispatchers.IO) {
        val data = runCatching { f.read() }.getOrElse { return@withContext t(R.string.backup_read_failed, Library.friendly(it)) }
        val dir = File(ctx.filesDir, "restaurar")
        dir.deleteRecursively(); dir.mkdirs()
        var hasDb = false
        runCatching {
            ZipInputStream(ByteArrayInputStream(data)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val n = e.name
                    if (n == "indice.db" || (n.startsWith("prefs/") && n.endsWith(".xml") && !n.contains(".."))) {
                        val out = File(dir, n).apply { parentFile?.mkdirs() }
                        out.outputStream().use { z.copyTo(it) }
                        if (n == "indice.db") hasDb = true
                    }
                }
            }
        }.onFailure { dir.deleteRecursively(); return@withContext t(R.string.not_fb_backup) }
        if (!hasDb) { dir.deleteRecursively(); return@withContext t(R.string.not_fb_backup) }
        File(dir, "listo").writeText("1")
        withContext(Dispatchers.Main) {
            ctx.startActivity(Intent(ctx, app.flarebelt.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            Runtime.getRuntime().exit(0)
        }
        null
    }

    /** Al arrancar (antes de abrir el índice y los ajustes): si hay un backup listo, lo pone en su lugar. */
    fun applyPending(ctx: Context) {
        val dir = File(ctx.filesDir, "restaurar")
        if (!File(dir, "listo").exists()) return
        runCatching {
            val db = ctx.getDatabasePath(LibDb.NAME)
            db.parentFile?.mkdirs()
            File(dir, "indice.db").copyTo(db, overwrite = true)
            File(db.path + "-wal").delete(); File(db.path + "-shm").delete()
            val prefsDir = File(ctx.applicationInfo.dataDir, "shared_prefs").apply { mkdirs() }
            File(dir, "prefs").listFiles()?.forEach { it.copyTo(File(prefsDir, it.name), overwrite = true) }
            // Es la misma tele con todo restaurado: no volver a ofrecer.
        }
        dir.deleteRecursively()
    }
}
