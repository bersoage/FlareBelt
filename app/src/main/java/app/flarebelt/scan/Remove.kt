package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t

import android.content.ContentUris
import android.content.IntentSender
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import app.flarebelt.data.ExcludedRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume

/**
 * Quitar de la biblioteca y eliminar archivo (beta 23, docs/REQUISITOS.md §13).
 * - Quitar: la huella va a "excluidos"; el archivo queda en el disco y FlareBelt no lo muestra más.
 * - Eliminar: borra una copia del disco. En la PC (SMB) se borra directo si la carpeta lo permite; en la tele
 *   o un USB, Android pide confirmar con su propio cartel (salvo que FlareBelt tenga "acceso a todos los archivos").
 * Lo visto (y lo de Simkl) no se toca.
 */
object Remover {
    /** Una copia en el disco: dónde está y si se puede borrar (y si no, por qué). */
    data class Copy(val fileId: Long, val where: String, val canDelete: Boolean, val why: String = "")

    /** Lo pone MainActivity: muestra el cartel de Android para borrar y avisa si el usuario aceptó. */
    var systemAsk: ((IntentSender, (Boolean) -> Unit) -> Unit)? = null

    suspend fun exclude(fps: List<String>, name: String) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        Library.dao.putExcluded(fps.map { ExcludedRow(it, name, now) })
    }

    suspend fun include(fp: String) = withContext(Dispatchers.IO) { Library.dao.deleteExcluded(fp) }

    /** Beta 60: «Volver a mostrar» de un grupo (una serie entera). */
    suspend fun includeAll(fps: List<String>) = withContext(Dispatchers.IO) { fps.forEach { Library.dao.deleteExcluded(it) } }

    private val bg = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /**
     * Beta 60: quitar una serie entera. Se quita un instante después de volver a la lista: así el foco ya está en su
     * carátula cuando desaparece y pasa a la de al lado (si se quitara antes, el foco no tendría a dónde volver).
     */
    fun excludeShow(fps: List<String>, title: String, done: () -> Unit) {
        bg.launch {
            kotlinx.coroutines.delay(400)
            exclude(fps, t(R.string.show_x, title))
            withContext(Dispatchers.Main) { done() }
        }
    }

    /** Las copias de esta versión y si cada una se puede borrar (se pregunta a la fuente en el momento). */
    suspend fun copies(fp: String): List<Copy> = withContext(Dispatchers.IO) {
        val sources = Library.dao.sourcesNow().associateBy { it.id }
        // Beta 40: el mismo archivo visto desde dos carpetas anidadas es una sola copia.
        val seen = ArrayList<app.flarebelt.data.FileRow>()
        Library.dao.filesWith(fp).filter { !it.missing }.filter { f ->
            val s = sources[f.sourceId] ?: return@filter false
            val dup = seen.any { o -> sources[o.sourceId]?.let { samePlace(it, o.path, s, f.path) } == true }
            if (!dup) seen += f
            !dup
        }.mapNotNull { f ->
            val s = sources[f.sourceId] ?: return@mapNotNull null
            val where = "${s.name}: ${f.path}"
            if (s.kind == "smb") {
                val ok = runCatching { Library.open(s).use { it.canDelete(f.path) } }
                when {
                    ok.isFailure -> Copy(f.id, where, false, t(R.string.pc_noresp_short))
                    ok.getOrNull() == true -> Copy(f.id, where, true)
                    else -> Copy(f.id, where, false, t(R.string.read_only_folder))
                }
            } else {
                val file = localFile(s, f.path)
                when {
                    file == null || !file.exists() -> Copy(f.id, where, false, if (s.kind == "usb") t(R.string.usb_unplugged) else t(R.string.file_not_found))
                    Environment.isExternalStorageManager() -> if (file.parentFile?.canWrite() == true) Copy(f.id, where, true) else Copy(f.id, where, false, t(R.string.read_only_folder))
                    mediaUri(file) != null -> Copy(f.id, where, true)
                    else -> Copy(f.id, where, false, t(R.string.android_no_delete))
                }
            }
        }
    }

    /** Borra la copia. Devuelve null si salió bien, o por qué no. */
    suspend fun delete(c: Copy): String? {
        val (f, s) = withContext(Dispatchers.IO) {
            val f = Library.dao.file(c.fileId) ?: return@withContext null to null
            f to Library.dao.source(f.sourceId)
        }
        if (f == null || s == null) return t(R.string.not_in_library)
        val err: String? = if (s.kind == "smb") withContext(Dispatchers.IO) {
            runCatching {
                Library.open(s).use { fs ->
                    // Otra vez justo antes de borrar (docs/REQUISITOS.md §13).
                    if (!fs.canDelete(f.path)) return@runCatching t(R.string.read_only_nothing)
                    fs.delete(f.path)
                    null
                }
            }.getOrElse { t(R.string.delete_failed, it.message) }
        } else {
            val file = withContext(Dispatchers.IO) { localFile(s, f.path) } ?: return t(R.string.file_not_found_dot)
            if (Environment.isExternalStorageManager()) withContext(Dispatchers.IO) { if (file.delete()) null else t(R.string.android_denied_delete) }
            else {
                val uri = withContext(Dispatchers.IO) { mediaUri(file) } ?: return t(R.string.android_no_delete_dot)
                val ask = systemAsk ?: return t(R.string.delete_perm_failed)
                val sender = MediaStore.createDeleteRequest(Library.app.contentResolver, listOf(uri)).intentSender
                val ok = suspendCancellableCoroutine { k -> ask(sender) { k.resume(it) } }
                if (!ok) t(R.string.nothing_deleted) else null
            }
        }
        if (err == null) withContext(Dispatchers.IO) {
            // Beta 40: también las otras filas del mismo archivo (carpetas anidadas); si no, sigue visible sin estar en el disco.
            val sources = Library.dao.sourcesNow().associateBy { it.id }
            val same = Library.dao.filesWith(f.fingerprint).filter { o ->
                o.id == f.id || sources[o.sourceId]?.let { samePlace(s, f.path, it, o.path) } == true
            }
            Library.dao.deleteFiles(same.map { it.id }.ifEmpty { listOf(f.id) })
        }
        // Beta 67 (pedido de Ber): después de borrar se vuelve a escanear esa carpeta sola, así lo que falte
        // o haya cambiado ahí se ve enseguida, sin reindexar todo. Si la fuente ya se está escaneando, no hace falta.
        if (err == null) Library.scanFolder(s.id, s.name, f.path.trim('/').substringBeforeLast('/', ""))
        return err
    }

    private fun localFile(s: app.flarebelt.data.SourceRow, path: String): File? {
        val dir = Volumes.dirOf(Library.app, s.volume) ?: return null
        return File(File(dir, s.root), path)
    }

    /** El archivo en la lista de videos de Android (hace falta para pedir permiso de borrarlo). */
    private fun mediaUri(file: File): Uri? {
        val r = Library.app.contentResolver
        for (vol in MediaStore.getExternalVolumeNames(Library.app)) {
            val base = MediaStore.Video.Media.getContentUri(vol)
            runCatching {
                r.query(base, arrayOf(MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.DATA} = ?", arrayOf(file.absolutePath), null)?.use { c ->
                    if (c.moveToFirst()) return ContentUris.withAppendedId(base, c.getLong(0))
                }
            }
        }
        return null
    }
}
