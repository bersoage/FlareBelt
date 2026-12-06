import app.flarebelt.data.*
import app.flarebelt.scan.*
import kotlin.test.*

class LibTest {
    private val tv = SourceRow(id = 1, kind = "local", name = "Tele", connected = true)
    private val pc = SourceRow(id = 2, kind = "smb", name = "PC-BER", connected = true)
    private fun f(id: Long, src: Long, path: String, fp: String, added: Long = 100) =
        FileRow(id = id, sourceId = src, path = path, size = if ("2160" in path) 50 else 20, fingerprint = fp, addedAt = added, lastSeen = 0)

    @Test fun versionesYCopias() {
        val files = listOf(
            f(1, 2, "Pelis/The.Rip.2026.2160p.mkv", "A", 300),
            f(2, 1, "Movies/The.Rip.2026.1080p.mkv", "B", 100),
            f(3, 2, "Pelis/The.Rip.2026.1080p.mkv", "B", 200), // misma huella en la PC
            f(4, 1, "DCIM/VID_20230101_101010.mp4", "C"),
            f(5, 1, "Series/Dark.S01E02.mkv", "D"),
            f(6, 1, "Series/Dark.S01E01.mkv", "E"),
            f(7, 1, "Nuevo.mkv", "F"),
        )
        val matches = listOf(
            MatchRow("A", "movie", 10), MatchRow("B", "movie", 10), MatchRow("C", "other"),
            MatchRow("D", "episode", 20, 1, 2), MatchRow("E", "episode", 20, 1, 1),
        )
        val titles = listOf(
            TitleRow("m10", 10, "movie", "El botín", releaseDate = "2026-01-16", addedAt = 100),
            TitleRow("t20", 20, "tv", "Dark", releaseDate = "2017-12-01", addedAt = 100),
        )
        val lib = buildLib(listOf(tv, pc), files, matches, titles)
        assertEquals(1, lib.movies.size)
        val m = lib.movies[0]
        assertEquals(listOf("4K", "1080p"), m.versions.map { it.quality })
        assertEquals(listOf("Tele", "PC-BER"), m.versions[1].sources) // una sola tarjeta, local primero
        assertEquals("Movies/The.Rip.2026.1080p.mkv", m.versions[1].path)
        assertEquals(100, m.addedAt)
        assertEquals(listOf(1 to 1, 1 to 2), lib.shows[0].episodes.map { it.season to it.number })
        assertEquals(2, lib.others.size)
        assertEquals(1, lib.pending)
    }

    @Test fun rutaCompleta() {
        val files = listOf(f(1, 2, "Pelis/The.Rip.2026.1080p.mkv", "B"), f(2, 1, "Movies/The.Rip.2026.1080p.mkv", "B"))
        val bases = mapOf(1L to "/storage/emulated/0/Movies/", 2L to "//BER-PC/C/torrents")
        val lib = buildLib(listOf(tv, pc), files, emptyList(), emptyList()) { bases[it.id].orEmpty() }
        assertEquals(
            listOf("/storage/emulated/0/Movies/Movies/The.Rip.2026.1080p.mkv", "//BER-PC/C/torrents/Pelis/The.Rip.2026.1080p.mkv"),
            lib.others[0].version.locations,
        )
        // Sin raíz conocida: el nombre de la fuente.
        assertEquals("Tele/Movies/The.Rip.2026.1080p.mkv", buildLib(listOf(tv, pc), files, emptyList(), emptyList()).others[0].version.locations[0])
    }

    @Test fun reemplazoConservaFecha() {
        // Se bajó la 4K hoy y se borró la 1080p: la peli sigue con la fecha de su fila de TMDb.
        val lib = buildLib(listOf(tv), listOf(f(1, 1, "The.Rip.2026.2160p.mkv", "A", 999)),
            listOf(MatchRow("A", "movie", 10)), listOf(TitleRow("m10", 10, "movie", "El botín", addedAt = 100)))
        assertEquals(100, lib.movies[0].addedAt)
    }

    @Test fun ordenPorEstreno() {
        val lib = buildLib(listOf(tv), listOf(f(1, 1, "a.mkv", "A"), f(2, 1, "b.mkv", "B")),
            listOf(MatchRow("A", "movie", 1), MatchRow("B", "movie", 2)),
            listOf(TitleRow("m1", 1, "movie", "Vieja", releaseDate = "2024-03-01"), TitleRow("m2", 2, "movie", "Nueva", releaseDate = "2024-11-20")))
        assertEquals(listOf("Nueva", "Vieja"), lib.movies.map { it.title })
    }

    @Test fun elegirResultado() {
        val rip = listOf(Candidate("El botín", "The Rip", "2026-01-16"), Candidate("Rip Tide", "Rip Tide", "2017-01-01"))
        assertEquals(0, pickCandidate("The Rip", 2026, rip))
        assertNull(pickCandidate("perro jugando en el patio", null, listOf(Candidate("El perro", "Le chien", "2010-01-01"))))
        assertEquals(0, pickCandidate("Dark", null, listOf(Candidate("Dark", "Dark", "2017-12-01")), show = true))
        assertNull(pickCandidate("Alien", 1979, listOf(Candidate("Alien: Romulus", "Alien: Romulus", "2024-08-15"))))
        assertEquals(0, pickCandidate("Alien", 1979, listOf(Candidate("Alien, el octavo pasajero", "Alien", "1979-05-25"))))
    }
}

class ExcludedTest {
    @Test fun quitadoNoAparece() {
        val src = app.flarebelt.data.SourceRow(id = 1, name = "Tele", kind = "local", connected = true)
        val f = app.flarebelt.data.FileRow(id = 1, sourceId = 1, path = "Videos/cumple.mkv", size = 10, fingerprint = "abc", addedAt = 1, lastSeen = 1)
        kotlin.test.assertEquals(1, app.flarebelt.scan.buildLib(listOf(src), listOf(f), emptyList(), emptyList()).others.size)
        kotlin.test.assertEquals(0, app.flarebelt.scan.buildLib(listOf(src), listOf(f), emptyList(), emptyList(), excluded = setOf("abc")).others.size)
    }
}
