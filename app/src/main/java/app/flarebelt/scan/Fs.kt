package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t

import java.io.Closeable
import java.io.InputStream

/**
 * Un archivo de video encontrado en una fuente. [path] es relativo a la raíz de la fuente, con "/".
 * [modified] (beta 87): cuándo se bajó, según el disco (0 = no se sabe). Ver [downloadDate].
 */
data class Listed(val path: String, val size: Long, val modified: Long = 0)

/**
 * Beta 87: la fecha de "agregada" es la de la descarga, no la del escaneo. La más vieja entre lo que ya
 * sabíamos y lo que dice el disco; fechas absurdas (antes del 2000 o en el futuro) no cuentan.
 */
fun downloadDate(known: Long, modified: Long, now: Long = System.currentTimeMillis()): Long =
    if (modified in 946_684_800_000L..now && modified < known) modified else known

/** Formatos que indexa FlareBelt (docs/REQUISITOS.md). */
val VIDEO_EXT = setOf("mkv", "mp4")

fun isVideo(name: String) = name.substringAfterLast('.', "").lowercase() in VIDEO_EXT

/**
 * Acceso a una fuente (memoria de la tele, USB o carpeta de Windows).
 * Abrirla tira excepción si no responde: eso es "no lo puedo ver", nunca "no está".
 */
interface SourceFs : Closeable {
    /** ¿Está la carpeta raíz? (la fuente responde, pero la carpeta puede faltar) */
    fun rootExists(): Boolean

    /** Todos los videos debajo de la raíz, sin carpetas ocultas. */
    fun walk(): List<Listed> {
        val out = ArrayList<Listed>()
        val queue = ArrayDeque(listOf(""))
        while (queue.isNotEmpty()) {
            val (dirs, files) = list(queue.removeFirst())
            out += files
            queue.addAll(dirs)
        }
        return out
    }

    /**
     * Una sola carpeta ([dir] relativo a la raíz, "" = la raíz): sus subcarpetas (rutas relativas, sin ocultas)
     * y sus videos. Así el escaneo avanza de a una carpeta y se puede pausar y seguir donde quedó.
     */
    fun list(dir: String): Pair<List<String>, List<Listed>>

    /** Como [list] pero con todos los archivos, no solo videos (Explorar, beta 38). */
    fun listAll(dir: String): Pair<List<String>, List<Listed>> = list(dir)

    /** ¿Se puede borrar este archivo? (beta 23) Por defecto no: solo SMB lo sabe por sí mismo. */
    fun canDelete(path: String): Boolean = false

    /** Borra el archivo del disco (beta 23). */
    fun delete(path: String): Unit = throw UnsupportedOperationException(t(R.string.cant_delete_here))

    /** Beta 61: escribe un archivo (lo pisa si existe) creando las carpetas que falten. Para el backup en la PC. */
    fun write(path: String, data: ByteArray): Unit = throw UnsupportedOperationException(t(R.string.cant_write_here))

    /** Lee exactamente [len] bytes desde [offset]. */
    fun read(path: String, offset: Long, len: Int): ByteArray

    /**
     * El archivo desde [offset] como flujo, para pasárselo al reproductor (beta 16).
     * Por defecto lee de a pedazos con [read]; [size] hace falta para no pasarse del final.
     */
    fun open(path: String, offset: Long, size: Long): InputStream = object : InputStream() {
        private var pos = offset
        private var buf = ByteArray(0)
        private var i = 0
        private fun fill(): Boolean {
            if (i < buf.size) return true
            if (pos >= size) return false
            buf = read(path, pos, minOf(1L shl 20, size - pos).toInt()); i = 0; pos += buf.size
            return buf.isNotEmpty()
        }
        override fun read(): Int = if (fill()) buf[i++].toInt() and 0xFF else -1
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (!fill()) return -1
            val n = minOf(len, buf.size - i)
            System.arraycopy(buf, i, b, off, n); i += n
            return n
        }
    }

    /** Subcarpetas de [path] (relativo a la raíz), ordenadas, para elegir carpeta desde la app. */
    fun listDirs(path: String): List<String>
}

/** Une rutas relativas con "/" sin barras de más. */
fun joinPath(a: String, b: String): String = listOf(a, b).map { it.trim('/') }.filter { it.isNotEmpty() }.joinToString("/")
