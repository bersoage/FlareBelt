import app.flarebelt.scan.*
import kotlin.test.*
import java.io.File
import java.io.RandomAccessFile

class TechTest {
    private fun file(n: String) = File(javaClass.getResource("/$n")!!.toURI())
    private var reads = 0
    private fun tech(n: String): Tech {
        val f = file(n)
        RandomAccessFile(f, "r").use { r ->
            return analyze({ off, len -> reads++; val b = ByteArray(minOf(len.toLong(), f.length() - off).toInt()); r.seek(off); r.readFully(b); b }, f.length(), n)
        }
    }

    @Test fun mkvHdr10() {
        val t = tech("a.mkv")
        val v = t.video!!
        assertEquals("HEVC", v.codec); assertEquals(3840, v.width); assertEquals(1600, v.height)
        assertEquals(10, v.bits); assertEquals("HDR10", v.hdr); assertEquals(23.976, v.fps, 0.01)
        assertEquals("4K", resolutionLabel(v.width, v.height))
        assertEquals(2, t.audio.size)
        val a = t.audio[0]
        assertEquals("E-AC3", a.codec); assertEquals(6, a.channels); assertEquals("Español", langName(a.lang)); assertTrue(a.default); assertTrue(a.atmos)
        assertEquals("AC3", t.audio[1].codec); assertEquals("2.0", channelsLabel(t.audio[1].channels)); assertFalse(t.audio[1].default)
        assertEquals(listOf("SRT", "ASS"), t.subs.map { it.format })
        assertEquals(listOf("ESP", "ING"), t.subs.map { langShort(it.lang) })
        assertTrue(t.subs[1].forced)
        assertTrue(t.durationMs in 900..1100, "duración ${t.durationMs}")
        assertTrue(t.hasSpanishAudio())
        assertTrue(reads <= 3, "lecturas: $reads")
    }

    @Test fun mp4HlgYEac3() {
        val t = tech("b.mp4")
        val v = t.video!!
        assertEquals("HEVC", v.codec); assertEquals("1080p", resolutionLabel(v.width, v.height)); assertEquals(10, v.bits)
        assertEquals("HLG", v.hdr); assertEquals(25.0, v.fps, 0.01)
        assertEquals("E-AC3", t.audio[0].codec); assertEquals("5.1", channelsLabel(t.audio[0].channels)); assertFalse(t.audio[0].atmos)
        assertEquals("Español", langName(t.audio[0].lang)); assertEquals("AAC", t.audio[1].codec); assertEquals("Inglés", langName(t.audio[1].lang))
        assertEquals(1, t.subs.size); assertEquals("ESP", langShort(t.subs[0].lang))
    }

    @Test fun idiomaPorNombre() {
        // Pistas sin idioma marcado: no se supone inglés; se usa el nombre.
        val t = tech("d.mkv")
        assertEquals("Español", langName(t.audio[0].lang))
        assertEquals(listOf("Español", "Inglés", ""), t.subs.map { langName(it.lang) })
        assertEquals(listOf(false, false, true), t.subs.map { it.forced })
        assertEquals("Español Latino", t.subs[0].name)
    }

    @Test fun mp4Sdr() {
        val v = tech("c.mp4").video!!
        assertEquals("AVC", v.codec); assertEquals("720p", resolutionLabel(v.width, v.height)); assertEquals("", hdrLabel(v)); assertEquals(30.0, v.fps, 0.01)
    }

    @Test fun dolbyVision() {
        // dvcC de un perfil 8.1: versión 1.0, perfil 8 nivel 6, rpu+bl, compatibilidad 1 (HDR10).
        val rec = byteArrayOf(1, 0, (8 shl 1).toByte(), ((6 shl 3) or 0b101).toByte(), (1 shl 4).toByte())
        val (p, c) = dvRecordForTest(rec)
        assertEquals(8, p); assertEquals(1, c)
        assertEquals("Dolby Vision 8.1", hdrLabel(VideoInfo("HEVC", 3840, 2160, 10, 24.0, "HDR10", p, c)))
        assertEquals("Dolby Vision 5", hdrLabel(VideoInfo("HEVC", 3840, 2160, 10, 24.0, "", 5, 0)))
    }

    @Test fun dolbyVisionEnMkv() {
        // MKV mínimo hecho a mano: una pista de video con BlockAdditionMapping dvcC (perfil 7, compatibilidad 6).
        fun vint(n: Long): ByteArray { var l = 1; while (n >= (1L shl (7 * l)) - 1) l++; return ByteArray(l) { i -> ((n shr (8 * (l - 1 - i))) and 0xFF).toByte() }.also { it[0] = (it[0].toInt() or (0x80 shr (l - 1))).toByte() } }
        fun id(x: Long): ByteArray { val l = (64 - java.lang.Long.numberOfLeadingZeros(x) + 7) / 8; return ByteArray(l) { i -> (x shr (8 * (l - 1 - i))).toByte() } }
        fun e(x: Long, vararg body: ByteArray): ByteArray { val b = body.fold(ByteArray(0)) { a, c -> a + c }; return id(x) + vint(b.size.toLong()) + b }
        fun u(x: Long, v: Int) = e(x, byteArrayOf(v.toByte()))
        val dv = byteArrayOf(1, 0, (7 shl 1).toByte(), (6 shl 3).toByte(), (6 shl 4).toByte())
        val track = e(0xAE, u(0x83, 1), e(0x86, "V_MPEGH/ISO/HEVC".toByteArray()),
            e(0xE0, e(0xB0, byteArrayOf(0x0F, 0x00)), e(0xBA, byteArrayOf(0x08, 0x70)), e(0x55B0, u(0x55BA, 16))),
            e(0x41E4, e(0x41E7, byteArrayOf(0x64, 0x76, 0x63, 0x43)), e(0x41ED, dv)))
        val file = e(0x1A45DFA3, e(0x4282, "matroska".toByteArray())) + e(0x18538067, e(0x1654AE6B, track))
        val t = analyze({ off, len -> file.copyOfRange(off.toInt(), minOf(file.size, off.toInt() + len)) }, file.size.toLong(), "x.mkv")
        val v = t.video!!
        assertEquals(3840, v.width); assertEquals(2160, v.height); assertEquals(7, v.dvProfile); assertEquals("Dolby Vision 7.6", hdrLabel(v))
    }
}

class TechRowTest {
    @Test fun idaYVuelta() {
        val t = Tech(VideoInfo("HEVC", 3840, 1600, 10, 23.976, "HDR10", 8, 1),
            listOf(AudioTrack("E-AC3", 6, "spa", "Lat|ino", true, true), AudioTrack("AC3", 2, "eng", "", false, false)),
            listOf(SubTrack("SRT", "spa", "", false, true), SubTrack("ASS", "eng", "", true, false)), 5000)
        val back = t.toRow("X", 1).toTech()!!
        assertEquals(t.copy(audio = t.audio.mapIndexed { i, a -> if (i == 0) a.copy(name = "Lat/ino") else a }), back)
        assertEquals(listOf("4K", "DV", "5.1", "Atmos"), back.badges())
        assertEquals("HEVC 10 bits · Dolby Vision 8.1 · 23,976 fps · 3840×1600", back.videoLine())
        assertEquals("Español E-AC3 5.1 Atmos (por defecto) · Inglés AC3 2.0", back.audioLine())
        assertEquals("Español (SRT) · Inglés (ASS, forzados)", back.subsLine())
    }
}
