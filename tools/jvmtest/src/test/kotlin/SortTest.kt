import app.flarebelt.scan.*
import kotlin.test.*

class SortTest {
    private fun v(q: String, size: Long = 10) = Version("f$q$size", "a.mkv", "a.mkv", size, 0, listOf("Tele"), true, q)
    private fun m(t: String, d: String, added: Long, r: Double, q: String = "1080p", size: Long = 10) =
        Movie(t, 0, t, t, "", d, "", r, added, listOf(v(q, size)))

    private val list = listOf(
        m("Zodiaco", "2007-03-02", 3, 7.5),
        m("Ánimas", "2023-11-01", 1, 0.0, "4K", 50),
        m("Batman", "", 2, 8.0),
        m("Amor", "2023-11-20", 4, 6.0),
    )

    @Test fun estrenoDescSinFechaAlFinal() {
        assertEquals(listOf("Amor", "Ánimas", "Zodiaco", "Batman"), sortMovies(list, MovieSort.ESTRENO, false).map { it.title })
        assertEquals(listOf("Zodiaco", "Ánimas", "Amor", "Batman"), sortMovies(list, MovieSort.ESTRENO, true).map { it.title })
    }

    @Test fun nombreConAcentos() {
        assertEquals(listOf("Ánimas", "Amor", "Batman", "Zodiaco").sorted().size, 4)
        val asc = sortMovies(list, MovieSort.NOMBRE, true).map { it.title }
        assertEquals(listOf("Amor", "Ánimas", "Batman", "Zodiaco"), asc)
        assertEquals(asc.reversed(), sortMovies(list, MovieSort.NOMBRE, false).map { it.title })
    }

    @Test fun puntajeTamanoY4K() {
        assertEquals(listOf("Batman", "Zodiaco", "Amor", "Ánimas"), sortMovies(list, MovieSort.PUNTAJE, false).map { it.title })
        assertEquals("Ánimas", sortMovies(list, MovieSort.TAMANO, false).first().title)
        assertEquals(listOf("Ánimas"), sortMovies(list, MovieSort.AGREGADA, false, only4K = true).map { it.title })
        assertEquals(listOf("Amor", "Zodiaco", "Batman", "Ánimas"), sortMovies(list, MovieSort.AGREGADA, false).map { it.title })
    }
}

class ShowEstrenoTest {
    @Test fun ultimoCapitulo() {
        fun ep(n: Int, d: String) = app.flarebelt.scan.Episode(1, n, emptyList(), airDate = d)
        fun show(t: String, first: String, vararg eps: app.flarebelt.scan.Episode) =
            app.flarebelt.scan.Show("t$t", 1, t, t, "", first, "", 0.0, 0, eps.toList())
        val vieja = show("Vieja", "2024-01-10", ep(1, "2024-01-10"), ep(5, "2026-12-05"))
        val nueva = show("Nueva", "2026-06-01", ep(1, "2026-06-01"))
        val sinFechas = show("Sin", "2025-03-01", app.flarebelt.scan.Episode(1, 1, emptyList()))
        kotlin.test.assertEquals("2026-12-05", vieja.lastAired)
        kotlin.test.assertEquals("2025-03-01", sinFechas.lastAired)
        val l = app.flarebelt.scan.sortShows(listOf(nueva, sinFechas, vieja), app.flarebelt.scan.ShowSort.ESTRENO, false, false, app.flarebelt.scan.WatchFilter.TODAS)
        kotlin.test.assertEquals(listOf("Vieja", "Nueva", "Sin"), l.map { it.title })
    }
}
