package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.text.Collator
import java.util.Locale

/** Memoria de la tele o USB: carpeta [root] dentro de un volumen ya montado. */
class LocalFs(private val root: File) : SourceFs {
    private val collator get() = app.flarebelt.Lang.collator()

    /**
     * Beta 118 (Ber): Android/data y Android/obb no se pueden leer desde Android 11 y nunca tienen videos tuyos.
     * Al indexar la raíz del teléfono o de un USB, chocar con ellas hacía fallar todo el escaneo. Se saltean.
     */
    private fun skip(dir: String, f: File) = f.isDirectory && (f.name.equals("data", true) || f.name.equals("obb", true)) &&
        dir.trimEnd('/').substringAfterLast('/').equals("Android", true)

    override fun rootExists() = root.isDirectory

    override fun list(dir: String): Pair<List<String>, List<Listed>> {
        val d = if (dir.isEmpty()) root else File(root, dir)
        val all = d.listFiles() ?: throw IOException(t(R.string.cant_read_x, d.path))
        val dirs = all.filter { it.isDirectory && !it.name.startsWith(".") && !skip(dir, it) }.map { joinPath(dir, it.name) }.sortedWith(collator)
        val files = all.filter { it.isFile && !it.name.startsWith(".") && isVideo(it.name) }.map { Listed(joinPath(dir, it.name), it.length(), it.lastModified()) }
        return dirs to files
    }

    override fun listAll(dir: String): Pair<List<String>, List<Listed>> {
        val d = if (dir.isEmpty()) root else File(root, dir)
        val all = d.listFiles() ?: throw IOException(t(R.string.cant_read_x, d.path))
        val dirs = all.filter { it.isDirectory && !it.name.startsWith(".") && !skip(dir, it) }.map { joinPath(dir, it.name) }.sortedWith(collator)
        val files = all.filter { it.isFile && !it.name.startsWith(".") }.map { Listed(joinPath(dir, it.name), it.length(), it.lastModified()) }
        return dirs to files
    }

    override fun read(path: String, offset: Long, len: Int): ByteArray =
        RandomAccessFile(File(root, path), "r").use { f ->
            val b = ByteArray(len)
            f.seek(offset)
            f.readFully(b)
            b
        }

    override fun open(path: String, offset: Long, size: Long): java.io.InputStream =
        java.io.FileInputStream(File(root, path)).also { it.channel.position(offset) }

    /** Beta 68: para guardar subtítulos al lado del video (si Android deja escribir ahí). */
    override fun write(path: String, data: ByteArray) {
        val f = File(root, path)
        f.parentFile?.mkdirs()
        f.writeBytes(data)
    }

    override fun listDirs(path: String): List<String> =
        (File(root, path).listFiles() ?: throw IOException(t(R.string.cant_read_x, File(root, path).path)))
            .filter { it.isDirectory && !it.name.startsWith(".") && !skip(path, it) }
            .map { it.name }
            .sortedWith(collator)

    override fun close() {}
}
