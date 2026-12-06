import app.flarebelt.data.*
import app.flarebelt.scan.*
import kotlin.test.*

class WatchTest {
    @Test fun umbral() {
        val w = afterPlay("m1", null, "user", 89_000, 100_000, 90, 5)
        assertFalse(w.watched); assertEquals(89_000, w.position); assertTrue(w.started); assertEquals(89, w.percent)
        val v = afterPlay("m1", w, "user", 90_000, 100_000, 90, 6)
        assertTrue(v.watched); assertEquals(0, v.position); assertEquals(6, v.watchedAt)
        // Terminó solo: Just no manda posición.
        assertTrue(afterPlay("m1", w, "playback_completion", null, null, 90, 7).watched)
        // Sin respuesta: queda como estaba, con la fecha.
        val n = afterPlay("m1", w, null, null, null, 90, 8)
        assertEquals(89_000, n.position); assertEquals(8, n.lastPlayed)
        assertFalse(answered(null, null)); assertEquals("1:02:05", clock(3_725_000)); assertEquals("12:05", clock(725_000))
    }

    @Test fun libYFiltro() {
        val tv = SourceRow(id = 1, kind = "local", name = "Tele", connected = true)
        val f = listOf(
            FileRow(1, 1, "A.2020.mkv", 1, "A", 1, 0), FileRow(2, 1, "B.2021.mkv", 1, "B", 2, 0),
            FileRow(3, 1, "Dark.S01E01.mkv", 1, "C", 3, 0), FileRow(4, 1, "Dark.S01E02.mkv", 1, "D", 4, 0),
        )
        val m = listOf(MatchRow("A", "movie", 1), MatchRow("B", "movie", 2), MatchRow("C", "episode", 9, 1, 1), MatchRow("D", "episode", 9, 1, 2))
        val t = listOf(TitleRow("m1", 1, "movie", "Uno", releaseDate = "2020-01-01"), TitleRow("m2", 2, "movie", "Dos", releaseDate = "2021-01-01"), TitleRow("t9", 9, "tv", "Dark"))
        val w = listOf(WatchRow("m1", watched = true), WatchRow("m2", position = 10, duration = 100), WatchRow("t9:1:1", watched = true))
        val lib = buildLib(listOf(tv), f, m, t, watches = w)
        assertEquals(listOf("Dos"), sortMovies(lib.movies, MovieSort.NOMBRE, true, filter = WatchFilter.NO_VISTAS).map { it.title })
        assertEquals(listOf("Dos"), sortMovies(lib.movies, MovieSort.NOMBRE, true, filter = WatchFilter.EMPEZADAS).map { it.title })
        val dark = lib.shows[0]
        assertEquals(1, dark.watchedCount); assertTrue(dark.started); assertFalse(dark.watched)
        assertEquals("t9:1:2", dark.episodes[1].key)
    }
}
