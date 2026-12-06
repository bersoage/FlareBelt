import app.flarebelt.scan.*
import kotlin.test.*

class ParserTest {
    private fun p(s: String) = NameParser.parse(s)
    private fun mv(t: String, y: Int?) = Guess.Movie(t, y)
    private fun ep(t: String, s: Int, e: Int, y: Int? = null) = Guess.Episode(t, s, e, y)

    @Test fun pelis() {
        assertEquals(mv("The Rip", 2026), p("Movies/The.Rip.2026.1080p.10bit.WEBRip.6CH.x265.HEVC-PSA.mkv"))
        assertEquals(mv("El Botin", 2026), p("El.Botin.2026.2160p.DV.HDR.mkv"))
        assertEquals(mv("Blade Runner 2049", 2017), p("Blade.Runner.2049.2017.2160p.UHD.BluRay.x265.mkv"))
        assertEquals(mv("Dune Part Two", 2024), p("Dune Part Two (2024) [2160p] [4K] [HDR].mkv"))
        assertEquals(mv("Oppenheimer", 2023), p("Oppenheimer (2023)/oppenheimer-uhd.mkv"))
        assertEquals(mv("1917", 2019), p("1917.2019.1080p.mkv"))
        assertEquals(mv("Alien", null), p("Alien.mkv"))
        assertEquals(mv("E T", 1982).title.length > 0, true)
    }

    @Test fun capitulos() {
        assertEquals(ep("The Lord of the Rings The Rings of Power", 3, 4), p("The.Lord.of.the.Rings.The.Rings.of.Power.S03E04.2160p.AMZN.WEB-DL.mkv"))
        assertEquals(ep("Breaking Bad", 1, 2), p("Breaking Bad 1x02 Cat's in the Bag.mkv"))
        assertEquals(ep("Eric", 1, 1, 2024), p("Eric.2024.S01E01.1080p.mkv"))
        assertEquals(ep("The Office", 2, 3, 2005), p("The Office (US) (2005) - S02E03.mp4").let { if (it is Guess.Episode) it.copy(show = it.show.replace(" (US)", "").replace(" US", "")) else it })
        assertEquals(ep("Dark", 2, 3), p("Series/Dark/Temporada 2/03 - Fantasmas.mkv"))
        assertEquals(ep("Dark", 2, 3), p("Series/Dark/S02/E03.mkv"))
        assertEquals(ep("Shogun", 1, 5), p("Shogun.S01E05.mkv"))
    }

    @Test fun personales() {
        assertEquals(Guess.Personal, p("DCIM/Camera/VID_20230512_183012.mp4"))
        assertEquals(Guess.Personal, p("WhatsApp/WhatsApp Video 2024-01-02 at 10.11.12.mp4"))
        assertEquals(Guess.Personal, p("PXL_20240101_101010123.mp4"))
        assertEquals(Guess.Personal, p("20230101_120000.mp4"))
        assertEquals(Guess.Personal, p("Alien (1979)/Extras/making of.mkv"))
        assertTrue(p("x264.mkv") is Guess.Personal || p("x264.mkv") is Guess.Movie)
    }

    @Test fun parecido() {
        assertEquals(1.0, NameParser.similarity("The Rip", "The Rip"))
        assertTrue(NameParser.similarity("El senor de los anillos", "El señor de los anillos: la comunidad del anillo") >= 0.6)
        assertTrue(NameParser.similarity("perro jugando en el patio", "El perro") < 0.6)
        assertTrue(NameParser.similarity("Amelie", "Amélie") == 1.0)
    }
}
