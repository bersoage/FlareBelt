import app.flarebelt.scan.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FormatFilterTest {
    private fun v(name: String, q: String, hdr: String = "", dv: Int = 0) = Version(
        "f$name", name, name, 1, 0, listOf("Tele"), true, q,
        tech = Tech(VideoInfo("HEVC", 3840, 2160, hdr = hdr, dvProfile = dv), emptyList(), emptyList()),
    )

    @Test fun calidadHdrFormato() {
        val all = Triple(QualityFilter.TODAS, HdrFilter.TODOS, FormatFilter.TODOS)
        val beast = v("beast.mkv", "4K", "HDR10+")
        assertTrue(beast.keeps(all.first, all.second, all.third))
        assertTrue(beast.keeps(QualityFilter.K4, HdrFilter.HDR10P, FormatFilter.MKV))
        assertTrue(beast.keeps(QualityFilter.TODAS, HdrFilter.HDR, FormatFilter.TODOS))
        assertFalse(beast.keeps(QualityFilter.TODAS, HdrFilter.HDR10, FormatFilter.TODOS))
        assertFalse(beast.keeps(QualityFilter.FHD, HdrFilter.TODOS, FormatFilter.TODOS))
        assertFalse(beast.keeps(QualityFilter.TODAS, HdrFilter.TODOS, FormatFilter.MP4))
        val dv = v("clay.mp4", "4K", "HDR10", dv = 8)
        assertTrue(dv.keeps(QualityFilter.TODAS, HdrFilter.DV, FormatFilter.MP4))
        assertTrue(dv.keeps(QualityFilter.TODAS, HdrFilter.HDR10, FormatFilter.TODOS))
        val sdr = v("x.mkv", "720p")
        assertFalse(sdr.keeps(QualityFilter.TODAS, HdrFilter.HDR, FormatFilter.TODOS))
        assertTrue(sdr.keeps(QualityFilter.HD, HdrFilter.TODOS, FormatFilter.MKV))
    }

    @Test fun pegadoSoloConCuatroLetras() {
        assertEquals(0, matchScore("asa", "Bellas artes"))
        assertEquals(1, matchScore("lasar", "Bellas artes"))
    }
}
