import app.flarebelt.scan.Candidate
import app.flarebelt.scan.Guess
import app.flarebelt.scan.NameParser
import app.flarebelt.scan.pickRerelease
import app.flarebelt.scan.stripEdition
import kotlin.test.Test
import kotlin.test.assertEquals

class EditionTest {
    @Test fun edition() {
        assertEquals("Avengers Endgame", stripEdition("Avengers Endgame Encore"))
        assertEquals("Blade Runner", stripEdition("Blade Runner Final Cut"))
        assertEquals("Aliens", stripEdition("Aliens Directors Cut"))
        assertEquals(null, stripEdition("Avengers Endgame"))
        assertEquals(null, stripEdition("Encore"))
    }

    @Test fun rerelease() {
        val c = listOf(Candidate("Avengers: Endgame", "Avengers: Endgame", "2019-04-24"), Candidate("Avengers: Infinity War", "", "2018-04-25"))
        assertEquals(0, pickRerelease("Avengers Endgame", 2026, c))
        // TMDb posterior al archivo: no es un reestreno.
        assertEquals(null, pickRerelease("Avengers Endgame", 2015, c))
        assertEquals(null, pickRerelease("Avengers", 2026, c))
    }

    @Test fun hyphens() {
        assertEquals(1.0, NameParser.similarity("SpiderMan 3", "Spider-Man 3"))
        assertEquals(0, app.flarebelt.scan.pickCandidate("SpiderMan 3", 2007, listOf(Candidate("Spider-Man 3", "Spider-Man 3", "2007-05-01"))))
        assertEquals(1.0, NameParser.similarity("Spiderman Far From Home", "Spider-Man: Far From Home"))
        assertEquals(1.0, NameParser.similarity("X Men", "X-Men"))
        // Que no se pegue cualquier cosa: «Spider-Man 2» no es «Spider-Man 3».
        assertEquals(null, app.flarebelt.scan.pickCandidate("SpiderMan 3", 2007, listOf(Candidate("Spider-Man 2", "Spider-Man 2", "2004-06-25"))))
    }

    @Test fun dashEpisode() {
        assertEquals(
            Guess.Episode("The Three Body Problem", 1, 7, 2022),
            NameParser.parse("03 - Series/Three Body Problem (San Ti)/The Three Body Problem (三体无水印版) - 07 [2022.4K.HEVC.8bit.AAC].mkv"),
        )
        assertEquals(Guess.Episode("Frieren", 1, 12, null), NameParser.parse("Anime/Frieren - 12.mkv"))
        // Pelis con guion y año no cambian.
        assertEquals(Guess.Movie("Avengers Endgame Encore", 2026), NameParser.parse("Avengers.Endgame.Encore.2026.IMAX.1080p.10bit.WEBRip.6CH.x265.HEVC-PSA.mkv"))
    }
}
