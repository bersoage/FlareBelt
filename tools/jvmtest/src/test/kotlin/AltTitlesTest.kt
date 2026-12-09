import app.flarebelt.scan.Candidate
import app.flarebelt.scan.NameParser
import app.flarebelt.scan.Guess
import app.flarebelt.scan.pickByAltTitles
import app.flarebelt.scan.pickCandidate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Beta 110: títulos latinos de TMDb. */
class AltTitlesTest {
    private val bigBang = Candidate("Big Bang", "The Big Bang Theory", "2007-09-24")

    @Test fun nombreLatino() {
        val g = NameParser.parse("Movies/BigBangTheoryTemp1-2-3-4 (480P)/La Teoria del Big Bang - 04x24.mp4") as Guess.Episode
        assertEquals("La Teoria del Big Bang", g.show)
        assertEquals(4, g.season); assertEquals(24, g.episode)
        // Con los nombres que da la búsqueda no alcanza…
        assertNull(pickCandidate(g.show, null, listOf(bigBang), show = true))
        // …con los títulos alternativos, sí.
        val alts = listOf(listOf("Big Bang", "La teoría del Big Bang", "Теория большого взрыва"))
        assertEquals(0, pickByAltTitles(g.show, null, listOf(bigBang), alts, show = true))
    }

    @Test fun sinParecidoNoAsigna() {
        val alts = listOf(listOf("La teoría del Big Bang"))
        assertNull(pickByAltTitles("Los Simuladores", null, listOf(bigBang), alts, show = true))
        assertNull(pickByAltTitles("La Teoria del Big Bang", null, listOf(bigBang), listOf(emptyList()), show = true))
    }

    @Test fun ganaElPrimeroQueCoincide() {
        val otra = Candidate("Otra", "Other", "2010-01-01")
        val alts = listOf(listOf("Nada que ver"), listOf("La teoría del Big Bang"))
        assertEquals(1, pickByAltTitles("La Teoria del Big Bang", null, listOf(otra, bigBang), alts, show = true))
    }
}
