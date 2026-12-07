import app.flarebelt.data.EpisodeInfoRow
import app.flarebelt.scan.upcomingEpisodes
import app.flarebelt.scan.upcomingLine
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class UpcomingTest {
    private fun ep(s: Int, e: Int, d: String, n: String = "") = EpisodeInfoRow(1, s, e, n, d, "", "")

    @Test fun cuales() {
        val infos = listOf(ep(3, 9, "2026-12-01"), ep(3, 10, "2026-12-11", "La tormenta"), ep(3, 12, ""), ep(3, 11, "2026-12-18"), ep(0, 1, ""), ep(3, 13, "2026-12-25"))
        val l = upcomingEpisodes(infos, setOf(3 to 13), "2026-12-04")
        assertEquals(listOf(10, 11, 12), l.map { it.episode })
    }

    @Test fun renglon() {
        val today = LocalDate.parse("2026-12-04")
        assertEquals("T3 E10 · La tormenta · 11 dic 2026 · en 7 días", upcomingLine(ep(3, 10, "2026-12-11", "La tormenta"), today))
        assertEquals("T3 E11 · 5 dic 2026 · mañana", upcomingLine(ep(3, 11, "2026-12-05"), today))
        assertEquals("T3 E12 · Fecha a confirmar", upcomingLine(ep(3, 12, ""), today))
    }
}
