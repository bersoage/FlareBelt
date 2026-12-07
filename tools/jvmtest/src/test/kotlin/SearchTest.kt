import app.flarebelt.scan.Episode
import app.flarebelt.scan.Found
import app.flarebelt.scan.Lib
import app.flarebelt.scan.Movie
import app.flarebelt.scan.Show
import app.flarebelt.scan.matchScore
import app.flarebelt.scan.searchLib
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SearchTest {
    private fun movie(t: String, o: String = t) = Movie("m$t", 1, t, o, "", "2020-01-01", "", 0.0, 0, emptyList())

    @Test fun score() {
        assertEquals(3, matchScore("spiderman", "Spider-Man: Sin camino a casa"))
        assertEquals(3, matchScore("el padrino", "El Padrino"))
        assertEquals(2, matchScore("padrino", "El Padrino"))
        assertEquals(2, matchScore("camino casa", "Spider-Man: Sin camino a casa"))
        assertEquals(0, matchScore("batman", "Spider-Man"))
        assertEquals(3, matchScore("accion", "Acción mutante"))
    }

    @Test fun lib() {
        val sh = Show("t1", 1, "Los Simpson", "The Simpsons", "", "1989", "", 0.0, 0,
            listOf(Episode(1, 1, emptyList(), "t1:1:1", name = "Sin blanca Navidad")))
        val l = Lib(movies = listOf(movie("Spider-Man 3"), movie("La guerra de las galaxias", "Star Wars")), shows = listOf(sh))
        assertEquals("Spider-Man 3", (searchLib(l, "spiderman").single() as Found.AMovie).movie.title)
        assertEquals("La guerra de las galaxias", (searchLib(l, "star wars").single() as Found.AMovie).movie.title)
        assertTrue(searchLib(l, "simpsons").first() is Found.AShow)
        assertTrue(searchLib(l, "navidad").single() is Found.AnEpisode)
        assertEquals(0, searchLib(l, "x").size)
    }
}

class SubsOrderTest {
    @Test fun preferred() {
        val (a, b) = app.flarebelt.scan.splitPreferred(listOf("fre", "eng", "spa", "es-419", "ger"), listOf("es", "en"))
        assertEquals(listOf(2, 3, 1), a)
        assertEquals(listOf(0, 4), b)
    }
}

class LetterTest {
    @Test fun letters() {
        assertEquals("P", app.flarebelt.scan.letterOf("El Padrino"))
        assertEquals("M", app.flarebelt.scan.letterOf("The Matrix"))
        assertEquals("A", app.flarebelt.scan.letterOf("Ágil"))
        assertEquals("Ñ", app.flarebelt.scan.letterOf("Ñandú"))
        assertEquals("0-9", app.flarebelt.scan.letterOf("300"))
        assertEquals("A", app.flarebelt.scan.letterOf("A"))
        assertEquals("S", app.flarebelt.scan.letterOf("¡Shazam!"))
    }
}
