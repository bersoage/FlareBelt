package app.flarebelt.play

import app.flarebelt.scan.SourceFs
import java.io.BufferedOutputStream
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder
import java.util.UUID
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Le pasa los videos al reproductor por `http://127.0.0.1` (como hace NOVA), así JustAnotherPlayer o cualquier otro
 * abre igual un archivo de la tele, de un USB o de la PC por SMB. Soporta saltos (Range), solo escucha en el aparato
 * y pide una clave al azar en la dirección.
 *
 * Beta 130 (adelantar por SMB se colgaba):
 * - Una conexión por fuente ([Target.key]) que se reusa entre pedidos: adelantar ya no vuelve a entrar a la PC.
 * - Lee por adelantado en otro hilo y, si la red falla a mitad de camino, reconecta y sigue desde el mismo byte.
 * - Beta 132: el adelanto empieza chico y crece con lo que se lleva el reproductor.
 */
class StreamServer(private val resolve: (Long) -> Target?) {
    /**
     * Qué archivo servir: cómo abrir su fuente, la ruta dentro de ella y el tamaño.
     * [key]: los Target con la misma clave comparten conexión ("" = una conexión por pedido, como antes).
     */
    class Target(val fs: () -> SourceFs, val path: String, val size: Long, val key: String = "")

    private val token = UUID.randomUUID().toString().replace("-", "")
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "flarebelt-http").apply { isDaemon = true } }
    private val timer = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "flarebelt-http-idle").apply { isDaemon = true } }
    private var socket: ServerSocket? = null

    /** Beta 68: archivos sueltos (subtítulos) que no están en el índice: van con números negativos. */
    private val extras = java.util.concurrent.ConcurrentHashMap<Long, Target>()
    private val nextExtra = java.util.concurrent.atomic.AtomicLong(-1)

    private class Conn(val fs: SourceFs) {
        var users = 0
        var idleSince = 0L
        var broken = false
    }

    /** Conexiones abiertas por clave de fuente. */
    private val conns = HashMap<String, Conn>()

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
    fun stop() {
        runCatching { socket?.close() }; socket = null
        val all = synchronized(conns) { conns.values.toList().also { conns.clear() } }
        all.forEach { closeLater(it) }
    }

    /** Cuántas conexiones a fuentes quedan abiertas (para los tests). */
    fun openConnections(): Int = synchronized(conns) { conns.size }

    private fun acquire(t: Target): Conn {
        if (t.key.isEmpty()) return Conn(t.fs()).also { it.users = 1 }
        synchronized(conns) {
            conns[t.key]?.takeIf { !it.broken }?.let { it.users++; return it }
            return Conn(t.fs()).also { it.users = 1; conns[t.key] = it }
        }
    }

    /** Suelta la conexión. Si falló se descarta; si queda sin uso se cierra a los [IDLE_MS]. */
    private fun release(t: Target, c: Conn, failed: Boolean) {
        if (t.key.isEmpty()) { closeLater(c); return }
        synchronized(conns) {
            c.users--
            if (failed && !c.broken) {
                c.broken = true
                if (conns[t.key] === c) conns.remove(t.key)
            }
            if (c.broken) { if (c.users <= 0) closeLater(c); return }
            if (c.users > 0) return
            val since = System.nanoTime().also { c.idleSince = it }
            timer.schedule({
                val drop = synchronized(conns) {
                    (c.users <= 0 && c.idleSince == since && conns[t.key] === c).also { if (it) conns.remove(t.key) }
                }
                if (drop) closeLater(c)
            }, IDLE_MS, TimeUnit.MILLISECONDS)
        }
    }

    /** Cerrar una conexión caída puede tardar: que no frene al que está mirando. */
    private fun closeLater(c: Conn) = pool.execute { runCatching { c.fs.close() } }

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

        val q = ArrayBlockingQueue<Any>(QUEUE)
        val stop = AtomicBoolean(false)
        val sent = AtomicLong(0)
        pool.execute { produce(target, start, end + 1, q, stop, sent) }
        try {
            var left = len
            while (left > 0) {
                val x = q.poll(30, TimeUnit.SECONDS) ?: break
                if (x !is ByteArray) break
                out.write(x)
                left -= x.size
                sent.addAndGet(x.size.toLong())
                if (q.isEmpty()) out.flush()
            }
            out.flush()
        } finally {
            stop.set(true)
            q.clear()
        }
    }

    /**
     * Lee [from, until) en pedazos y los deja en [q]. Si la fuente falla, descarta la conexión, espera un poco,
     * reconecta y sigue desde el mismo byte. Termina con [END] o con el error si no hubo caso.
     */
    private fun produce(t: Target, from: Long, until: Long, q: ArrayBlockingQueue<Any>, stop: AtomicBoolean, sent: AtomicLong) {
        fun put(x: Any): Boolean {
            while (!stop.get()) if (q.offer(x, 200, TimeUnit.MILLISECONDS)) return true
            return false
        }
        // Beta 132: el adelanto crece con lo que el reproductor ya se llevó. Al abrir, Just hace varios pedidos chicos
        // (principio, índice del final, vuelta al principio): con 8 MB fijos por pedido se tiraban megas por el wifi.
        fun ahead() = (sent.get()).coerceIn(MIN_AHEAD, MAX_AHEAD)
        fun chunk() = (sent.get() / 4).coerceIn(MIN_CHUNK.toLong(), MAX_CHUNK.toLong())
        fun waitRoom(pos: Long): Boolean {
            while (!stop.get() && pos - from - sent.get() >= ahead()) Thread.sleep(20)
            return !stop.get()
        }
        var pos = from
        var fails = 0
        while (pos < until && !stop.get()) {
            var c: Conn? = null
            var failed = false
            try {
                c = acquire(t)
                c.fs.open(t.path, pos, until).use { src ->
                    while (pos < until && waitRoom(pos)) {
                        val buf = ByteArray(minOf(chunk(), until - pos).toInt())
                        val n = src.read(buf, 0, buf.size)
                        if (n <= 0) throw EOFException("${t.path} @ $pos")
                        if (!put(if (n == buf.size) buf else buf.copyOf(n))) return
                        pos += n
                        fails = 0
                    }
                }
            } catch (e: Exception) {
                if (stop.get()) return
                failed = true
                if (++fails > RETRIES) { put(e); return }
                Thread.sleep(minOf(500L * fails, 3000L))
            } finally {
                c?.let { release(t, it, failed) }
            }
        }
        put(END)
    }

    companion object {
        private val END = Any()
        /** Pedazos de 64 KB al empezar, hasta 512 KB cuando el reproductor ya viene llevándose video. */
        private const val MIN_CHUNK = 64 * 1024
        private const val MAX_CHUNK = 512 * 1024
        /** Cuánto leer por adelantado: 256 KB al empezar, crece con lo enviado hasta 8 MB. */
        private const val MIN_AHEAD = 256 * 1024L
        private const val MAX_AHEAD = 8 * 1024 * 1024L
        private const val QUEUE = 64
        private const val RETRIES = 6
        private const val IDLE_MS = 60_000L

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
