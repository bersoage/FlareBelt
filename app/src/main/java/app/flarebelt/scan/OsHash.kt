package app.flarebelt.scan

/*
 * Beta 68: la «huella» que usa OpenSubtitles para encontrar subtítulos hechos para ese archivo exacto (moviehash).
 * Es el tamaño más la suma de los primeros y los últimos 64 KB leídos como números de 64 bits (little endian).
 * Sin nada de Android: se prueba en JVM.
 */

private const val CHUNK = 64 * 1024

/** Moviehash de OpenSubtitles en 16 dígitos hexadecimales. Null si el archivo es más chico que 64 KB. */
fun osHash(size: Long, read: ReadAt): String? {
    if (size < CHUNK) return null
    var h = size
    fun add(b: ByteArray) {
        var i = 0
        while (i + 8 <= b.size) {
            var w = 0L
            for (k in 7 downTo 0) w = (w shl 8) or (b[i + k].toLong() and 0xFF)
            h += w
            i += 8
        }
    }
    add(read(0, CHUNK))
    add(read(size - CHUNK, CHUNK))
    return "%016x".format(h)
}

/** Nombre del subtítulo al lado del video: «Peli.mkv» + "es" → «Peli.es.srt». */
fun sidecarName(video: String, lang: String, ext: String = "srt"): String =
    video.substringBeforeLast('.', video) + (if (lang.isBlank()) "" else ".$lang") + ".$ext"
