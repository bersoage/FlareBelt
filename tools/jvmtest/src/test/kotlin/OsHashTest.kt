import app.flarebelt.scan.osHash
import app.flarebelt.scan.sidecarName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OsHashTest {
    @Test fun moviehash() {
        val data = ByteArray(200000) { (it % 251).toByte() }
        // Valor calculado aparte con la receta de OpenSubtitles (Python, struct '<Q').
        assertEquals("e19d5212c9812cd6", osHash(data.size.toLong()) { off, len -> data.copyOfRange(off.toInt(), off.toInt() + len) })
        assertNull(osHash(1000) { _, len -> ByteArray(len) })
    }

    @Test fun nombreAlLado() {
        assertEquals("Peli (2020).es.srt", sidecarName("Peli (2020).mkv", "es"))
        assertEquals("Serie.S01E02.pt-br.srt", sidecarName("Serie.S01E02.mp4", "pt-br"))
    }
}
