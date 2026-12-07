import app.flarebelt.scan.Episode
import app.flarebelt.scan.Movie
import app.flarebelt.scan.Show
import app.flarebelt.scan.SubFilter
import app.flarebelt.scan.SubTrack
import app.flarebelt.scan.Tech
import app.flarebelt.scan.Version
import app.flarebelt.scan.keeps
import app.flarebelt.scan.subsIn
import kotlin.test.Test
import kotlin.test.assertEquals

class SubFilterTest {
    private fun sub(lang: String, forced: Boolean = false) = SubTrack("srt", lang, "", forced, false)
    private fun v(fp: String, subs: List<SubTrack>?) = Version(fp, "a.mkv", "a.mkv", 1, 0, listOf("Tele"), true, "1080p",
        tech = subs?.let { Tech(null, emptyList(), it, 0) })
    private fun movie(vararg vs: Version) = Movie("m", 0, "M", "M", "", "", "", 0.0, 0, vs.toList())

    @Test fun versions() {
        val none: (String) -> Set<String>? = { emptySet() }
        assertEquals(true, movie(v("a", listOf(sub("spa")))).subsIn("es", none))
        assertEquals(true, movie(v("a", listOf(sub("es-419")))).subsIn("es", none))
        assertEquals(false, movie(v("a", listOf(sub("eng")))).subsIn("es", none))
        // Forzados no cuentan.
        assertEquals(false, movie(v("a", listOf(sub("spa", forced = true)))).subsIn("es", none))
        // Externo en español.
        assertEquals(true, movie(v("a", listOf(sub("eng")))).subsIn("es") { setOf("es") })
        // Sin analizar ni mirar la carpeta: no se sabe.
        assertEquals(null, movie(v("a", null)).subsIn("es") { null })
        // Sin analizar pero con .srt en español: sí.
        assertEquals(true, movie(v("a", null)).subsIn("es") { setOf("spa") })
    }

    @Test fun shows() {
        val ext: (String) -> Set<String>? = { emptySet() }
        fun ep(n: Int, subs: List<SubTrack>) = Episode(1, n, listOf(v("e$n", subs)))
        fun show(vararg e: Episode) = Show("t", 1, "S", "S", "", "", "", 0.0, 0, e.toList())
        assertEquals(true, show(ep(1, listOf(sub("spa"))), ep(2, listOf(sub("spa")))).subsIn("es", ext))
        assertEquals(false, show(ep(1, listOf(sub("spa"))), ep(2, listOf(sub("eng")))).subsIn("es", ext))
        assertEquals(true, SubFilter.CON.keeps(true))
        assertEquals(false, SubFilter.SIN.keeps(null))
        assertEquals(true, SubFilter.TODAS.keeps(null))
    }
}
