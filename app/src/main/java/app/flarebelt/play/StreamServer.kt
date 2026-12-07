package app.flarebelt.play

import app.flarebelt.scan.SourceFs
import java.io.BufferedOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.Executors

/**
 * Le pasa los videos al reproductor por `http://127.0.0.1` (como hace NOVA), así JustAnotherPlayer o cualquier otro
 * abre igual un archivo de la tele, de un USB o de la PC por SMB. Soporta saltos (Range), solo escucha en el aparato
 * y pide una clave al azar en la dirección.
 */
class StreamServer(private val resolve: (Long) -> Target?) {
    /** Qué archivo servir: cómo abrir su fuente, la ruta dentro de ella y el tamaño. */
    class Target(val fs: () -> SourceFs, val path: String, val size: Long)

    private val token = UUID.randomUUID().toString().replace("-", "")
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "flarebelt-http").apply { isDaemon = true } }
    private var socket: ServerSocket? = null

    /** Beta 68: archivos sueltos (subtítulos) que no están en el índice: van con números negativos. */
    private val extras = java.util.concurrent.ConcurrentHashMap<Long, Target>()
    private val nextExtra = java.util.concurrent.atomic.AtomicLong(-1)

    fun extraUrl(t: Target, name: String): String {
        val id = nextExtra.getAndDecrement()
        extras[id] = t
        return url(id, name)
    }

    @Synchronized
    fun url(fileId: Long, name: String): String {
        val s = socket?.takeIf { !it.isClosed } ?: ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also {
            socket = it
            pool.execute { accept(it) }
        }
        return "http://127.0.0.1:${s.localPort}/v/$token/$fileId/" + URLEncoder.encode(name, "UTF-8").replace("+", "%20")
    }

    @Synchronized
    fun stop() { runCatching { socket?.close() }; socket = null }

    private fun accept(s: ServerSocket) {
        while (!s.isClosed) {
            val c = try { s.accept() } catch (e: IOException) { return }
            pool.execute { runCatching { c.use { serve(it) } } }
        }
    }

    private fun serve(c: Socket) {
        c.soTimeout = 30_000
        val input = c.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val request = input.readLine() ?: return
        val headers = generateSequence { input.readLine()?.takeIf { it.isNotEmpty() } }
            .mapNotNull { h -> h.indexOf(':').takeIf { it > 0 }?.let { h.substring(0, it).trim().lowercase() to h.substring(it + 1).trim() } }
            .toMap()
        val out = BufferedOutputStream(c.getOutputStream(), 64 * 1024)
        val parts = request.split(' ')
        val method = parts.getOrNull(0) ?: ""
        val seg = parts.getOrNull(1)?.split('/') ?: emptyList()
        // /v/<clave>/<id>/<nombre>
        val target = if (seg.size >= 4 && seg[1] == "v" && seg[2] == token) seg[3].toLongOrNull()?.let { if (it < 0) extras[it] else resolve(it) } else null
        if (target == null || (method != "GET" && method != "HEAD")) {
            out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray()); out.flush(); return
        }
        val size = target.size
        val range = parseRange(headers["range"], size)
        if (range == null) {
            out.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$size\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
            out.flush(); return
        }
        val (start, end) = range
        val len = end - start + 1
        val partial = headers["range"] != null
        val head = StringBuilder()
            .append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
            .append("Content-Type: ").append(mime(target.path)).append("\r\n")
            .append("Accept-Ranges: bytes\r\n")
            .append("Content-Length: ").append(len).append("\r\n")
            .apply { if (partial) append("Content-Range: bytes $start-$end/$size\r\n") }
            .append("Connection: close\r\n\r\n")
        out.write(head.toString().toByteArray(Charsets.ISO_8859_1))
        if (method == "HEAD" || len <= 0) { out.flush(); return }
        target.fs().use { fs ->
            fs.open(target.path, start, end + 1).use { src ->
                val buf = ByteArray(256 * 1024)
                var left = len
                while (left > 0) {
                    val n = src.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                    if (n <= 0) break
                    out.write(buf, 0, n)
                    left -= n
                }
            }
        }
        out.flush()
    }

    companion object {
        /** "bytes=a-b", "bytes=a-" o "bytes=-n". Sin Range: todo el archivo. Null si no se puede cumplir. */
        fun parseRange(h: String?, size: Long): Pair<Long, Long>? {
            if (h == null || !h.startsWith("bytes=")) return 0L to size - 1
            val r = h.removePrefix("bytes=").substringBefore(',').trim()
            val a = r.substringBefore('-').trim()
            val b = r.substringAfter('-', "").trim()
            val (start, end) = when {
                a.isEmpty() -> (size - (b.toLongOrNull() ?: return null)).coerceAtLeast(0) to size - 1
                else -> (a.toLongOrNull() ?: return null) to (b.toLongOrNull()?.coerceAtMost(size - 1) ?: (size - 1))
            }
            return if (start in 0..end && start < size) start to end else null
        }

        fun mime(path: String) = when (path.substringAfterLast('.').lowercase()) {
            "mkv" -> "video/x-matroska"
            "mp4", "m4v" -> "video/mp4"
            "srt" -> "application/x-subrip"
            "ass", "ssa" -> "text/x-ssa"
            "vtt" -> "text/vtt"
            else -> "video/*"
        }
    }
}
