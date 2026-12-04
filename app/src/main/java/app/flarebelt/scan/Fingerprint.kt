package app.flarebelt.scan

import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Huella de un archivo (docs/ARQUITECTURA.md):
 * sha1( tamaño_en_bytes || primeros_64KB || últimos_64KB ).
 * Lee unos 128 KB por archivo, así que es rápida aunque esté en la red.
 * Sirve para reconocer un archivo renombrado o movido y no duplicarlo.
 */
object Fingerprint {
    const val CHUNK = 64 * 1024

    /** [read] devuelve exactamente `len` bytes desde `offset`. */
    fun of(size: Long, read: (offset: Long, len: Int) -> ByteArray): String {
        val md = MessageDigest.getInstance("SHA-1")
        md.update(ByteBuffer.allocate(8).putLong(size).array())
        if (size <= 2L * CHUNK) {
            if (size > 0) md.update(read(0, size.toInt()))
        } else {
            md.update(read(0, CHUNK))
            md.update(read(size - CHUNK, CHUNK))
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
