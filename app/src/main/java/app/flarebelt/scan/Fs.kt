package app.flarebelt.scan

import java.io.Closeable

/** Un archivo de video encontrado en una fuente. [path] es relativo a la raíz de la fuente, con "/". */
data class Listed(val path: String, val size: Long)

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

    /** Lee exactamente [len] bytes desde [offset]. */
    fun read(path: String, offset: Long, len: Int): ByteArray

    /** Subcarpetas de [path] (relativo a la raíz), ordenadas, para elegir carpeta desde la app. */
    fun listDirs(path: String): List<String>
}

/** Une rutas relativas con "/" sin barras de más. */
fun joinPath(a: String, b: String): String = listOf(a, b).map { it.trim('/') }.filter { it.isNotEmpty() }.joinToString("/")
