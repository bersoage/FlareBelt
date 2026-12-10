import app.flarebelt.play.StreamServer
import app.flarebelt.scan.LocalFs
import kotlin.test.*
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class ServerTest {
    @Test fun rangos() {
        assertEquals(0L to 99L, StreamServer.parseRange(null, 100))
        assertEquals(10L to 99L, StreamServer.parseRange("bytes=10-", 100))
        assertEquals(10L to 19L, StreamServer.parseRange("bytes=10-19", 100))
        assertEquals(90L to 99L, StreamServer.parseRange("bytes=-10", 100))
        assertNull(StreamServer.parseRange("bytes=200-", 100))
    }

    @Test fun sirveConSaltos() {
        val dir = createTempDir(); val data = ByteArray(2_000_000) { (it % 247).toByte() }; File(dir, "Peli á.mkv").writeBytes(data)
        val srv = StreamServer { id -> if (id == 7L) StreamServer.Target({ LocalFs(dir) }, "Peli á.mkv", data.size.toLong()) else null }
        val url = srv.url(7, "Peli á.mkv")
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("Range", "bytes=1000000-")
        assertEquals(206, c.responseCode)
        assertEquals("video/x-matroska", c.contentType)
        assertContentEquals(data.copyOfRange(1_000_000, data.size), c.inputStream.readBytes())
        val all = URL(url).openConnection() as HttpURLConnection
        assertEquals(200, all.responseCode); assertEquals(data.size.toLong(), all.contentLengthLong)
        assertContentEquals(data, all.inputStream.readBytes())
        assertEquals(404, (URL(url.replace("/7/", "/8/")).openConnection() as HttpURLConnection).responseCode)
        srv.stop()
    }

    /** Beta 130: una fuente que se corta a mitad de camino (como el wifi): el video llega entero igual. */
    @Test fun reconectaSiSeCorta() {
        val dir = createTempDir(); val data = ByteArray(5_000_000) { (it * 31 % 251).toByte() }; File(dir, "a.mkv").writeBytes(data)
        val opened = java.util.concurrent.atomic.AtomicInteger()
        val fails = java.util.concurrent.atomic.AtomicInteger(3)
        class Flaky(val inner: app.flarebelt.scan.SourceFs) : app.flarebelt.scan.SourceFs by inner {
            override fun open(path: String, offset: Long, size: Long): java.io.InputStream {
                val s = inner.open(path, offset, size)
                return object : java.io.InputStream() {
                    var given = 0L
                    override fun read(): Int = throw UnsupportedOperationException()
                    override fun read(b: ByteArray, off: Int, len: Int): Int {
                        if (given > 700_000 && fails.getAndDecrement() > 0) throw java.io.IOException("se cortó")
                        val n = s.read(b, off, len); if (n > 0) given += n; return n
                    }
                    override fun close() = s.close()
                }
            }
        }
        val srv = StreamServer { StreamServer.Target({ opened.incrementAndGet(); Flaky(LocalFs(dir)) }, "a.mkv", data.size.toLong(), "pc") }
        val url = srv.url(1, "a.mkv")
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("Range", "bytes=100-")
        assertContentEquals(data.copyOfRange(100, data.size), c.inputStream.readBytes())
        assertEquals(4, opened.get()) // la primera + 3 reconexiones
        srv.stop()
    }

    /** Beta 130: adelantar varias veces sobre la misma fuente no vuelve a conectarse. */
    @Test fun reusaLaConexion() {
        val dir = createTempDir(); val data = ByteArray(3_000_000) { (it % 199).toByte() }; File(dir, "b.mkv").writeBytes(data)
        val opened = java.util.concurrent.atomic.AtomicInteger()
        val srv = StreamServer { StreamServer.Target({ opened.incrementAndGet(); LocalFs(dir) }, "b.mkv", data.size.toLong(), "pc") }
        val url = srv.url(1, "b.mkv")
        for (from in listOf(0, 2_500_000, 1_000_000, 10)) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.setRequestProperty("Range", "bytes=$from-")
            assertContentEquals(data.copyOfRange(from, data.size), c.inputStream.readBytes())
        }
        // y uno que el reproductor corta a la mitad (como al adelantar)
        val cut = URL(url).openConnection() as HttpURLConnection
        cut.inputStream.read(ByteArray(1000)); cut.disconnect()
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("Range", "bytes=2999990-")
        assertContentEquals(data.copyOfRange(2_999_990, data.size), c.inputStream.readBytes())
        assertEquals(1, opened.get())
        assertEquals(1, srv.openConnections())
        srv.stop()
    }

    /** Beta 132: un pedido chico que el reproductor corta enseguida no trae megas de la fuente. */
    @Test fun pedidoChicoLeePoco() {
        val dir = createTempDir(); val data = ByteArray(20_000_000) { (it % 233).toByte() }; File(dir, "c.mkv").writeBytes(data)
        val read = java.util.concurrent.atomic.AtomicLong()
        class Counting(val inner: app.flarebelt.scan.SourceFs) : app.flarebelt.scan.SourceFs by inner {
            override fun open(path: String, offset: Long, size: Long): java.io.InputStream {
                val s = inner.open(path, offset, size)
                return object : java.io.InputStream() {
                    override fun read(): Int = throw UnsupportedOperationException()
                    override fun read(b: ByteArray, off: Int, len: Int): Int = s.read(b, off, len).also { if (it > 0) read.addAndGet(it.toLong()) }
                    override fun close() = s.close()
                }
            }
        }
        val srv = StreamServer { StreamServer.Target({ Counting(LocalFs(dir)) }, "c.mkv", data.size.toLong(), "pc") }
        val url = srv.url(1, "c.mkv")
        val c = URL(url).openConnection() as HttpURLConnection
        c.setRequestProperty("Range", "bytes=15000000-")
        val got = ByteArray(32 * 1024); var n = 0
        c.inputStream.let { while (n < got.size) { val r = it.read(got, n, got.size - n); if (r <= 0) break; n += r } }
        c.disconnect()
        Thread.sleep(1500)
        assertContentEquals(data.copyOfRange(15_000_000, 15_000_000 + got.size), got)
        assertTrue(read.get() < 2_000_000, "leyó ${read.get()}")
        srv.stop()
    }
}
