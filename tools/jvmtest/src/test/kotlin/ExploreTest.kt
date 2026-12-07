import app.flarebelt.scan.Listed
import app.flarebelt.scan.exploreEntries
import app.flarebelt.scan.fromIndex
import kotlin.test.Test
import kotlin.test.assertEquals

class ExploreTest {
    @Test fun cruza() {
        val e = exploreEntries(
            listOf("Pelis/zeta", "Pelis/Alfa"),
            listOf(Listed("Pelis/b.mkv", 10), Listed("Pelis/A.srt", 1), Listed("Pelis/c.MP4", 5)),
            mapOf("Pelis/b.mkv" to "fp1"),
        )
        assertEquals(listOf("Alfa", "zeta", "A.srt", "b.mkv", "c.MP4"), e.map { it.name })
        assertEquals(listOf(true, true, false, false, false), e.map { it.dir })
        assertEquals(listOf(false, false, false, true, true), e.map { it.video })
        assertEquals("fp1", e[3].fingerprint)
        assertEquals(null, e[4].fingerprint)
    }

    @Test fun sinConexion() {
        val known = mapOf("a.mkv" to 1L, "Series/Loki/s1e1.mkv" to 2L, "Series/x.mp4" to 3L, "Pelis/b.mkv" to 4L)
        val (d, f) = fromIndex("", known)
        assertEquals(setOf("Series", "Pelis"), d.toSet()); assertEquals(listOf("a.mkv"), f.map { it.path })
        val (d2, f2) = fromIndex("Series", known)
        assertEquals(listOf("Series/Loki"), d2); assertEquals(listOf("Series/x.mp4"), f2.map { it.path })
    }
}
