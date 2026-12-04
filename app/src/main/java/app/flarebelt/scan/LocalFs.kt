package app.flarebelt.scan

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.text.Collator
import java.util.Locale

/** Memoria de la tele o USB: carpeta [root] dentro de un volumen ya montado. */
class LocalFs(private val root: File) : SourceFs {
    private val collator = Collator.getInstance(Locale("es")).apply { strength = Collator.PRIMARY }

    override fun rootExists() = root.isDirectory

    override fun walk(): List<Listed> {
        if (!root.isDirectory) throw IOException("No está la carpeta ${root.path}")
        val base = root.absoluteFile.toPath()
        return root.walkTopDown()
            .onEnter { it == root || !it.name.startsWith(".") }
            .filter { it.isFile && !it.name.startsWith(".") && isVideo(it.name) }
            .map { Listed(base.relativize(it.absoluteFile.toPath()).toString().replace(File.separatorChar, '/'), it.length()) }
            .toList()
    }

    override fun read(path: String, offset: Long, len: Int): ByteArray =
        RandomAccessFile(File(root, path), "r").use { f ->
            val b = ByteArray(len)
            f.seek(offset)
            f.readFully(b)
            b
        }

    override fun listDirs(path: String): List<String> =
        (File(root, path).listFiles() ?: throw IOException("No se puede leer ${File(root, path).path}"))
            .filter { it.isDirectory && !it.name.startsWith(".") }
            .map { it.name }
            .sortedWith(collator)

    override fun close() {}
}
