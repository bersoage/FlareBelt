import app.flarebelt.data.*
import app.flarebelt.scan.*
import kotlinx.coroutines.runBlocking
import java.io.File
import java.nio.file.Files
import kotlin.test.*

class MemStore : ScanStore {
    val files = ArrayList<FileRow>(); var nextId = 1L; var state: ScanStateRow? = null
    override suspend fun filesOf(sourceId: Long) = files.filter { it.sourceId == sourceId }
    override suspend fun firstAdded(fingerprint: String) = files.filter { it.fingerprint == fingerprint }.minOfOrNull { it.addedAt }
    override suspend fun insertFiles(f: List<FileRow>) { f.forEach { files += it.copy(id = nextId++) } }
    override suspend fun updateFiles(f: List<FileRow>) { f.forEach { u -> val i = files.indexOfFirst { it.id == u.id }; files[i] = u } }
    override suspend fun saveState(s: ScanStateRow) { state = s }
}

class EngineTest {
    private var t = 1000L
    private val clock = { t++ }
    private fun tmp() = Files.createTempDirectory("fbe").toFile()
    private fun mk(d: File, p: String, content: String) { File(d, p).apply { parentFile.mkdirs(); writeText(content) } }
    private val hash = { l: Listed -> "fp:" + l.path.substringAfterLast('/').substringBefore('.') } // la "huella" es el nombre

    @Test fun pasadaCompletaNuevosMovidosFaltantes() = runBlocking {
        val d = tmp()
        mk(d, "a/Peli.mkv", "x"); mk(d, "b/Otra.mp4", "yy"); mk(d, ".oculta/z.mkv", "z")
        val st = MemStore(); val fs = LocalFs(d)
        val r1 = runPass(fs, newPass(1, clock(), false), st, ScanControl(), hash, clock) as ScanOutcome.Done
        assertEquals(2, r1.added); assertEquals(2, st.files.size)
        val added = st.files.first { it.path == "a/Peli.mkv" }.addedAt
        // Se mueve Peli y se borra Otra
        File(d, "a/Peli.mkv").renameTo(File(d, "b/Peli.mkv")); File(d, "b/Otra.mp4").delete()
        val r2 = runPass(fs, newPass(1, clock(), false), st, ScanControl(), hash, clock) as ScanOutcome.Done
        assertEquals(listOf("a/Peli.mkv"), r2.moved.map { it.path })
        assertEquals(listOf("b/Otra.mp4"), r2.missing.map { it.path })
        assertEquals(added, st.files.first { it.path == "b/Peli.mkv" }.addedAt) // conserva la fecha
    }

    /** Beta 87: "agregada" = fecha de descarga (la del archivo), también para lo que ya estaba indexado. */
    @Test fun fechaDeDescarga() = runBlocking {
        val d = tmp()
        mk(d, "Vieja.mkv", "x"); mk(d, "Nueva.mkv", "y")
        val jan2024 = 1_704_067_200_000L
        val now0 = 1_780_000_000_000L
        var now = now0
        val clk = { now++ }
        val st = MemStore(); val fs = LocalFs(d)
        // Primer escaneo antes de saber la fecha: queda la del escaneo.
        File(d, "Vieja.mkv").setLastModified(now0 + 5_000_000)
        runPass(fs, newPass(1, clk(), false), st, ScanControl(), hash, clk)
        assertTrue(st.files.first { it.path == "Vieja.mkv" }.addedAt >= now0)
        // El archivo dice que se bajó en enero 2024: el próximo escaneo lo corrige.
        File(d, "Vieja.mkv").setLastModified(jan2024)
        now += 10_000_000
        runPass(fs, newPass(1, clk(), false), st, ScanControl(), hash, clk)
        assertEquals(jan2024, st.files.first { it.path == "Vieja.mkv" }.addedAt)
        // Una fecha absurda (1970) o en el futuro no cuenta.
        assertEquals(5L * 86400_000 + now0, downloadDate(5L * 86400_000 + now0, 0, now))
        assertEquals(now0, downloadDate(now0, 1000, now))
        assertEquals(now0, downloadDate(now0, now + 1, now))
    }

    @Test fun pausarYSeguirDondeQuedo() = runBlocking {
        val d = tmp()
        for (i in 1..5) mk(d, "c$i/v$i.mkv", "x")
        val st = MemStore(); val fs = LocalFs(d); val ctl = ScanControl()
        var hashed = 0
        val h = { l: Listed -> hashed++; if (hashed == 3) ctl.pause = true; hash(l) }
        val p = runPass(fs, newPass(1, clock(), false), st, ctl, h, clock)
        assertTrue(p is ScanOutcome.Paused); p as ScanOutcome.Paused
        assertTrue(p.state.paused)
        val before = hashed
        ctl.pause = false
        val r = runPass(fs, p.state.copy(paused = false), st, ctl, h, clock) as ScanOutcome.Done
        assertEquals(5, st.files.size)
        assertEquals(5, hashed) // no volvió a leer las huellas que ya tenía
        assertTrue(before >= 3)
        assertTrue(r.missing.isEmpty())
    }

    @Test fun cortadaNoDiceQueFalta() = runBlocking {
        val d = tmp(); mk(d, "a/x.mkv", "1"); mk(d, "b/y.mkv", "2")
        val st = MemStore(); val fs = LocalFs(d)
        runPass(fs, newPass(1, clock(), false), st, ScanControl(), hash, clock)
        val ctl = ScanControl(); ctl.cancel = true
        assertEquals(ScanOutcome.Cancelled, runPass(fs, newPass(1, clock(), false), st, ctl, hash, clock))
        assertTrue(st.files.none { it.missing })
    }

    @Test fun archivoLentoSeSaltea() = runBlocking {
        val d = tmp(); mk(d, "a.mkv", "1"); mk(d, "lento.mkv", "2")
        val st = MemStore()
        val r = runPass(LocalFs(d), newPass(1, clock(), false), st, ScanControl(), { l -> if ("lento" in l.path) null else hash(l) }, clock) as ScanOutcome.Done
        assertEquals(listOf("lento.mkv"), r.skipped)
        assertEquals(1, st.files.size)
    }

    @Test fun seCortaLaRedYSigue() = runBlocking {
        val d = tmp(); mk(d, "a/x.mkv", "1"); mk(d, "b/y.mkv", "2")
        val real = LocalFs(d); var fail = true
        val flaky = object : SourceFs by real {
            override fun list(dir: String) = if (dir == "b" && fail) throw java.io.IOException("se cortó") else real.list(dir)
        }
        val st = MemStore()
        val f = runPass(flaky, newPass(1, clock(), false), st, ScanControl(), hash, clock) as ScanOutcome.Failed
        assertEquals(1, st.files.size); fail = false
        val r = runPass(flaky, f.state, st, ScanControl(), hash, clock) as ScanOutcome.Done
        assertEquals(2, st.files.size); assertTrue(r.missing.isEmpty())
    }
}
