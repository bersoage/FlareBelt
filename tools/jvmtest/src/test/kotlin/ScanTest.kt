import app.flarebelt.scan.*
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlin.test.*

class ScanTest {
    private fun tmp(): File = Files.createTempDirectory("fb").toFile()
    private fun fpOf(fs: SourceFs) = { l: Listed -> Fingerprint.of(l.size) { o, n -> fs.read(l.path, o, n) } }

    @Test fun huellaIgualSiSeRenombra() {
        val d = tmp(); val data = Random(1).nextBytes(300_000)
        File(d, "a.mkv").writeBytes(data)
        File(d, "sub").mkdirs(); File(d, "sub/b.mp4").writeBytes(data)
        File(d, "chico.mp4").writeBytes(byteArrayOf(1, 2, 3))
        File(d, ".oculta").mkdirs(); File(d, ".oculta/x.mkv").writeBytes(data)
        File(d, "nota.txt").writeText("x")
        val fs = LocalFs(d)
        val l = fs.walk().sortedBy { it.path }
        assertEquals(listOf("a.mkv", "chico.mp4", "sub/b.mp4"), l.map { it.path })
        val f = fpOf(fs)
        assertEquals(f(l[0]), f(l[2]))
        assertNotEquals(f(l[0]), f(l[1]))
        assertEquals(40, f(l[1]).length)
        assertEquals(listOf("sub"), fs.listDirs(""))
    }
}
