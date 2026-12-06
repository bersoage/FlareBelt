import app.flarebelt.scan.*
import kotlin.test.*
import java.io.File

class StreamTest {
    @Test fun desdeOffset() {
        val dir = createTempDir(); val f = File(dir, "a.mkv"); val data = ByteArray(3_000_000) { (it % 251).toByte() }; f.writeBytes(data)
        val fs = LocalFs(dir)
        assertContentEquals(data.copyOfRange(2_500_000, 3_000_000), fs.open("a.mkv", 2_500_000, data.size.toLong()).readBytes())
        // El de por defecto (de a pedazos con read), como el que usaría cualquier fuente.
        val generic = object : SourceFs by fs {}
        val viaDefault = object : SourceFs {
            override fun rootExists() = true
            override fun list(dir: String) = generic.list(dir)
            override fun read(path: String, offset: Long, len: Int) = fs.read(path, offset, len)
            override fun listDirs(path: String) = emptyList<String>()
            override fun close() {}
        }
        assertContentEquals(data.copyOfRange(1_000_001, 3_000_000), viaDefault.open("a.mkv", 1_000_001, data.size.toLong()).readBytes())
    }
}
