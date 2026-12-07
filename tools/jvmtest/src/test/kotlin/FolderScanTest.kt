import app.flarebelt.data.*
import app.flarebelt.scan.*
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.*

/** Beta 57: escanear solo una carpeta (como hace Library.scanDir). */
class FolderScanTest {
    private var t = 1000L
    private val clock = { t++ }
    private fun mk(d: File, p: String) { File(d, p).apply { parentFile.mkdirs(); writeText("x") } }
    private val hash = { l: Listed -> "fp:" + l.path.substringAfterLast('/').substringBefore('.') }

    @Test fun soloEsaCarpeta() = runBlocking {
        val d = Files.createTempDirectory("fbf").toFile()
        mk(d, "Series/A/1.mkv"); mk(d, "Pelis/P.mkv")
        val st = MemStore(); val fs = LocalFs(d)
        runPass(fs, newPass(1, clock(), false), st, ScanControl(), hash, clock)
        assertEquals(2, st.files.size)
        // Cambia algo en Series y se borra algo afuera: el escaneo de Series no tiene que decir que falta lo de afuera.
        mk(d, "Series/A/2.mkv"); File(d, "Series/A/1.mkv").delete(); File(d, "Pelis/P.mkv").delete()
        val dir = "Series"
        val sub = object : ScanStore by st {
            override suspend fun filesOf(sourceId: Long) = st.filesOf(sourceId).filter { insideDir(dir, it.path) }
            override suspend fun saveState(s: ScanStateRow) {}
        }
        val r = runPass(fs, newPass(1, clock(), false).copy(queue = dir), sub, ScanControl(), hash, clock) as ScanOutcome.Done
        assertEquals(1, r.added)
        assertEquals(listOf("Series/A/1.mkv"), r.missing.map { it.path })
        assertNull(st.state) // no pisó el estado guardado de la fuente
    }
}
