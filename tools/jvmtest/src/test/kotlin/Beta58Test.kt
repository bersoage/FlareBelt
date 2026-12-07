import app.flarebelt.scan.Candidate
import app.flarebelt.scan.Guess
import app.flarebelt.scan.NameParser
import app.flarebelt.scan.pickCandidate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Beta 58: los no reconocidos de las capturas de Ber. */
class Beta58Test {
    private fun p(s: String) = NameParser.parse(s)

    @Test fun notCamera() {
        assertEquals(Guess.Movie("War Machine", 2026), p("Pelis/War.Machine.2026.1080p.WEB-DL.mkv"))
        assertEquals(Guess.Movie("Wake Up Dead Man A Knives Out Mystery", 2025), p("Pelis/Wake.Up.Dead.Man.A.Knives.Out.Mystery.2025.2160p.NF.WEB-DL.mkv"))
        assertEquals(Guess.Movie("Watchmen Chapter I", 2024), p("Pelis/Watchmen.Chapter.I.2024.1080p.BluRay.x264.mkv"))
        assertEquals(Guess.Movie("Watchmen The Ultimate Cut", 2009), p("Pelis/Watchmen The Ultimate Cut 2009 1080p.mkv"))
        assertEquals(Guess.Movie("Movie 43", 2013), p("Pelis/Movie.43.2013.mkv"))
        assertEquals(Guess.Movie("Rec 2", 2009), p("Pelis/Rec 2 2009.mkv"))
        // Las cámaras de verdad siguen siendo personales.
        for (f in listOf("VID_20230101_123456.mp4", "IMG_1234.mov", "WA0001.mp4", "PXL_20240203_101010.mp4", "WhatsApp Video 2023-01-01 at 10.00.00.mp4", "GOPR0123.mp4", "DSC_0042.mov"))
            assertEquals(Guess.Personal, p("Camara/$f"), f)
    }

    @Test fun groupAkaApostrophe() {
        val d = p("Series/[DKB] Dragon Ball Daima - S01E16 [1080p][HEVC x265 10bit][Multi-Subs].mkv")
        assertEquals(Guess.Episode("Dragon Ball Daima", 1, 16, null), d)
        assertEquals(Guess.Movie("Love and Monsters", 2020), p("Pelis/Love.and.Monsters.A.K.A.Monster.Problems.2020.1080p.mkv"))
        assertEquals(Guess.Movie("Thunderbolts", 2025), p("Pelis/Thunderbolts AKA The New Avengers (2025) 2160p.mkv"))
        assertEquals(Guess.Movie("Thunderbolts", 2025), p("Pelis/Thunderbolts.aka.The.New.Avengers.2025.1080p.mkv"))
        assertEquals(1.0, NameParser.similarity("Georgie and Mandys First Marriage", "Georgie & Mandy's First Marriage"))
        assertEquals(0, pickCandidate("Georgie and Mandys First Marriage", null, listOf(Candidate("El primer matrimonio de Georgie y Mandy", "Georgie & Mandy's First Marriage", "2024-10-17")), show = true))
    }

    @Test fun startsWithTitle() {
        assertEquals(0, pickCandidate("Star Wars Episode IV A New Hope", 1977, listOf(Candidate("La guerra de las galaxias", "Star Wars", "1977-05-25"))))
        assertEquals(0, pickCandidate("F1 The Movie", 2025, listOf(Candidate("F1 la película", "F1", "2025-06-25"))))
        // Sin el mismo año no alcanza.
        assertEquals(null, pickCandidate("Star Wars Episode IV A New Hope", 2015, listOf(Candidate("Star Wars", "Star Wars", "1977-05-25"))))
        // Godfather Coda: sin año, título casi igual aunque el año del archivo sea otro.
        assertEquals(0, pickCandidate("The Godfather Coda The Death of Michael Corleone", 1990, listOf(Candidate("El padrino. Epílogo: La muerte de Michael Corleone", "The Godfather Coda: The Death of Michael Corleone", "2020-12-04"))))
    }

    @Test fun extras() {
        assertEquals(Guess.Personal, p("Pelis/The Rite (2011)/Featurettes/Soldier of God.mkv"))
        assertEquals(Guess.Personal, p("Pelis/Algo.2020.1080p/Sample/sample.mkv"))
        assertTrue(NameParser.personalWhy("Pelis/The Rite (2011)/Featurettes/Soldier of God.mkv").contains("Featurettes"))
        assertTrue(NameParser.personalWhy("Camara/VID_20230101_123456.mp4").contains("cámara"))
    }
}
