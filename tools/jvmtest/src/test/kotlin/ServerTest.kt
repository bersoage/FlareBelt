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
}
