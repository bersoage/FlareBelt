import app.flarebelt.data.SourceRow
import app.flarebelt.scan.Listed
import app.flarebelt.scan.SkipFs
import app.flarebelt.scan.SourceFs
import app.flarebelt.scan.insideOf
import app.flarebelt.scan.overlapping
import app.flarebelt.scan.samePlace
import app.flarebelt.scan.skipDirs
import app.flarebelt.scan.underSkip
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NestTest {
    private val pelis = SourceRow(id = 1, kind = "local", name = "Pelis", volume = "v1", root = "Movies")
    private val sagas = SourceRow(id = 2, kind = "local", name = "Sagas", volume = "v1", root = "Movies/Sagas/")
    private val todo = SourceRow(id = 3, kind = "local", name = "Todo", volume = "v1", root = "")
    private val usb = SourceRow(id = 4, kind = "usb", name = "USB", volume = "v2", root = "Movies/Sagas")
    private val pc = SourceRow(id = 5, kind = "smb", name = "D", host = "pc", share = "D", root = "Videos", pcId = 9)
    private val pc2 = SourceRow(id = 6, kind = "smb", name = "D series", host = "PC", share = "d", root = "videos/Series", pcId = 9)

    @Test fun adentro() {
        assertEquals("Sagas", insideOf(sagas, pelis))
        assertEquals("Movies/Sagas", insideOf(sagas, todo))
        assertNull(insideOf(pelis, sagas))
        assertNull(insideOf(usb, pelis)) // otro volumen
        assertEquals("series", insideOf(pc2, pc)) // Windows: sin mayúsculas
        assertNull(insideOf(SourceRow(id = 7, kind = "local", name = "x", volume = "v1", root = "MoviesViejas"), pelis))
    }

    @Test fun saltea() {
        val all = listOf(pelis, sagas, todo, usb)
        assertEquals(setOf("Sagas"), skipDirs(pelis, all))
        assertEquals(setOf("Movies", "Movies/Sagas"), skipDirs(todo, all))
        assertTrue(underSkip(pelis, "Sagas/John Wick/jw.mkv", setOf("Sagas")))
        assertFalse(underSkip(pelis, "SagasViejas/a.mkv", setOf("Sagas")))
    }

    @Test fun mismoArchivo() {
        assertTrue(samePlace(pelis, "Sagas/jw.mkv", sagas, "jw.mkv"))
        assertTrue(samePlace(todo, "Movies/Sagas/jw.mkv", sagas, "jw.mkv"))
        assertFalse(samePlace(pelis, "jw.mkv", sagas, "jw.mkv"))
        assertTrue(samePlace(pc, "Series/Loki/1.mkv", pc2, "loki/1.mkv"))
    }

    @Test fun alAgregar() {
        assertEquals(pelis to true, overlapping(sagas.copy(id = 0), listOf(pelis)))
        assertEquals(sagas to false, overlapping(pelis.copy(id = 0), listOf(sagas)))
        assertNull(overlapping(usb.copy(id = 0), listOf(pelis, sagas)))
    }

    @Test fun recorridoSinSubcarpeta() {
        val fake = object : SourceFs {
            override fun rootExists() = true
            override fun list(dir: String) = when (dir) {
                "" -> listOf("Sagas", "Comedias") to listOf(Listed("a.mkv", 1))
                "Sagas" -> emptyList<String>() to listOf(Listed("Sagas/jw.mkv", 2))
                else -> emptyList<String>() to listOf(Listed("Comedias/b.mkv", 3))
            }
            override fun read(path: String, offset: Long, len: Int) = ByteArray(len)
            override fun listDirs(path: String) = emptyList<String>()
            override fun close() {}
        }
        val fs = SkipFs(fake, pelis, setOf("Sagas"))
        assertEquals(listOf("Comedias"), fs.list("").first)
        assertEquals(0, fs.list("Sagas").second.size)
        assertEquals(listOf("a.mkv", "Comedias/b.mkv"), fs.walk().map { it.path })
    }
}
