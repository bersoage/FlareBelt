import app.flarebelt.scan.externalSubs
import kotlin.test.Test
import kotlin.test.assertEquals

class SubsTest {
    @Test fun alLado() {
        val files = listOf(
            "Dune (2021).mkv", "Dune (2021).es.srt", "Dune (2021).spa.forced.srt", "Dune (2021).English.srt",
            "dune (2021).srt", "Dune (2021) 2.srt", "Otra.srt", "Dune (2021).nfo", "Dune (2021).en.sdh.ass",
        )
        val s = externalSubs("Dune (2021).mkv", files)
        assertEquals(5, s.size)
        assertEquals(setOf("es", "spa", "en", ""), s.map { it.lang }.toSet())
        assertEquals(listOf("Dune (2021).spa.forced.srt"), s.filter { it.forced }.map { it.file })
        assertEquals("ass", s.first { it.file.endsWith(".ass") }.format)
        assertEquals("spa", s.first { it.forced }.lang)
    }

    @Test fun nada() {
        assertEquals(0, externalSubs("Peli.mp4", listOf("Peli.mp4", "Peli.jpg")).size)
    }
}
