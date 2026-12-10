package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t

import java.io.IOException

/*
 * Análisis técnico de cada archivo (docs/REQUISITOS.md §5), leyendo solo los encabezados del contenedor:
 * MKV (EBML: Tracks) y MP4 (moov). Sin nada de Android: se prueba en JVM con archivos hechos con ffmpeg.
 *
 * - Video: códec, resolución, bits, fps, HDR10 / HLG (curva de transferencia) y Dolby Vision con su perfil
 *   (registro dvcC/dvvC: en MKV va en BlockAdditionMapping, en MP4 es una caja del sample entry).
 * - Audio por pista: códec, canales, idioma, nombre, por defecto y Atmos (MP4: bandera JOC de la caja dec3;
 *   MKV: si el nombre de la pista lo dice, porque detectarlo de verdad exige leer los cuadros de audio).
 * - Subtítulos internos: formato, idioma, forzados.
 * - HDR10+ (beta 64): en MKV con HEVC, se busca en el primer pedazo del video (va en los cuadros, no en el encabezado).
 */

data class VideoInfo(
    val codec: String,
    val width: Int,
    val height: Int,
    val bits: Int = 0,
    val fps: Double = 0.0,
    /** "HDR10", "HDR10+", "HLG" o "" (SDR). */
    val hdr: String = "",
    /** Perfil de Dolby Vision (5, 7, 8…) o 0 si no tiene. */
    val dvProfile: Int = 0,
    /** Compatibilidad de la capa base de DV: 1 = HDR10, 4 = HLG, 2 = SDR, 0 = ninguna (perfil 5). */
    val dvCompat: Int = 0,
)

data class AudioTrack(val codec: String, val channels: Int, val lang: String, val name: String, val default: Boolean, val atmos: Boolean)

data class SubTrack(val format: String, val lang: String, val name: String, val forced: Boolean, val default: Boolean)

data class Tech(val video: VideoInfo?, val audio: List<AudioTrack>, val subs: List<SubTrack>, val durationMs: Long = 0)

/** Lee [len] bytes desde [offset] (puede devolver menos al final del archivo). */
typealias ReadAt = (offset: Long, len: Int) -> ByteArray

fun analyze(read: ReadAt, size: Long, name: String): Tech {
    val head = read(0, minOf(size, 16L).toInt())
    return when {
        head.size >= 4 && be(head, 0, 4) == 0x1A45DFA3L -> Mkv(read, size).parse()
        head.size >= 8 && String(head, 4, 4, Charsets.ISO_8859_1) in setOf("ftyp", "moov", "mdat", "free", "wide", "skip") -> Mp4(read, size).parse()
        name.endsWith(".mkv", true) -> Mkv(read, size).parse()
        else -> Mp4(read, size).parse()
    }
}

private fun be(b: ByteArray, off: Int, n: Int): Long {
    var v = 0L
    for (i in 0 until n) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
    return v
}

/** Lector con ventana, para no pedirle a la red de a pocos bytes. */
private class Src(private val read: ReadAt, val size: Long) {
    private var start = -1L
    private var buf = ByteArray(0)
    var reads = 0; private set

    fun byte(pos: Long): Int {
        if (pos < 0 || pos >= size) throw IOException(t(R.string.tech_eof))
        if (start < 0 || pos < start || pos >= start + buf.size) {
            start = pos
            buf = read(pos, minOf(256L * 1024, size - pos).toInt())
            reads++
            if (buf.isEmpty()) throw IOException(t(R.string.couldnt_read))
        }
        return buf[(pos - start).toInt()].toInt() and 0xFF
    }

    fun bytes(pos: Long, n: Int): ByteArray = ByteArray(n) { byte(pos + it).toByte() }
}

// ---------------------------------------------------------------------------------------------- MKV

private class Mkv(private val read: ReadAt, size: Long) {
    private val s = Src(read, size)

    private class El(val id: Long, val dataPos: Long, val size: Long) { val end get() = dataPos + size }

    /** Número de largo variable (EBML). [keepMarker] para IDs. Devuelve valor y largo en bytes. */
    private fun vint(pos: Long, keepMarker: Boolean): Pair<Long, Int> {
        val first = s.byte(pos)
        var len = 1
        var mask = 0x80
        while (len <= 8 && first and mask == 0) { len++; mask = mask shr 1 }
        if (len > 8) throw IOException(t(R.string.tech_ebml))
        var v = (if (keepMarker) first else first and (mask - 1)).toLong()
        var allOnes = (first and (mask - 1)) == mask - 1
        for (i in 1 until len) {
            val b = s.byte(pos + i)
            if (b != 0xFF) allOnes = false
            v = (v shl 8) or b.toLong()
        }
        // Tamaño "desconocido" (todo unos): hasta el final.
        return (if (!keepMarker && allOnes) -1L else v) to len
    }

    private fun el(pos: Long, limit: Long): El {
        val (id, a) = vint(pos, true)
        val (sz, b) = vint(pos + a, false)
        val data = pos + a + b
        return El(id, data, if (sz < 0) limit - data else sz)
    }

    private fun children(parent: El): Sequence<El> = sequence {
        var p = parent.dataPos
        while (p < parent.end && p < s.size) {
            val e = el(p, parent.end)
            yield(e)
            if (e.size < 0) break
            p = e.end
        }
    }

    private fun uint(e: El): Long { var v = 0L; for (i in 0 until e.size.toInt()) v = (v shl 8) or s.byte(e.dataPos + i).toLong(); return v }
    private fun str(e: El) = String(s.bytes(e.dataPos, e.size.toInt().coerceAtMost(4096)), Charsets.UTF_8).trimEnd('\u0000')
    private fun float(e: El): Double = when (e.size.toInt()) {
        4 -> java.lang.Float.intBitsToFloat(uint(e).toInt()).toDouble()
        8 -> java.lang.Double.longBitsToDouble(uint(e))
        else -> 0.0
    }

    fun parse(): Tech {
        val header = el(0, s.size)
        val segment = el(header.end, s.size)
        if (segment.id != 0x18538067L) throw IOException(t(R.string.tech_not_mkv))
        var tracks: El? = null
        var info: El? = null
        var tracksAt = -1L
        var clusterAt = -1L
        var scanned = 0
        for (e in children(segment)) {
            when (e.id) {
                0x1654AE6BL -> tracks = e
                0x1549A966L -> info = e
                0x114D9B74L -> tracksAt = seekTo(e, 0x1654AE6BL, segment.dataPos)
                0x1F43B675L -> { clusterAt = e.dataPos; break } // primer Cluster: lo que sigue son los cuadros
            }
            if (++scanned > 64) break
        }
        if (tracks == null && tracksAt >= 0) tracks = el(tracksAt, s.size).takeIf { it.id == 0x1654AE6BL }
        tracks ?: throw IOException(t(R.string.tech_no_tracks))
        var duration = 0L
        info?.let { inf ->
            var scale = 1_000_000L
            var dur = 0.0
            for (c in children(inf)) when (c.id) { 0x2AD7B1L -> scale = uint(c); 0x4489L -> dur = float(c) }
            duration = (dur * scale / 1_000_000).toLong()
        }
        var video: VideoInfo? = null
        val audio = ArrayList<AudioTrack>()
        val subs = ArrayList<SubTrack>()
        for (t in children(tracks)) {
            if (t.id != 0xAEL) continue
            var type = 0L; var codec = ""; var lang = ""; var bcp = ""; var name = ""; var def = true; var forced = false
            var w = 0; var h = 0; var bits = 0; var transfer = 0L; var frameNs = 0L; var channels = 1
            var dv = 0; var dvCompat = 0; var priv: ByteArray? = null
            for (c in children(t)) when (c.id) {
                0x83L -> type = uint(c)
                0x86L -> codec = str(c)
                0x22B59CL -> lang = str(c)
                0x22B59DL -> bcp = str(c)
                0x536EL -> name = str(c)
                0x88L -> def = uint(c) != 0L
                0x55AAL -> forced = uint(c) != 0L
                0x23E383L -> frameNs = uint(c)
                0x63A2L -> if (c.size in 1..65536) priv = s.bytes(c.dataPos, c.size.toInt())
                0xE0L -> for (v in children(c)) when (v.id) {
                    0xB0L -> w = uint(v).toInt()
                    0xBAL -> h = uint(v).toInt()
                    0x55B0L -> for (col in children(v)) when (col.id) {
                        0x55B2L -> bits = uint(col).toInt()
                        0x55BAL -> transfer = uint(col)
                    }
                }
                0xE1L -> for (a in children(c)) if (a.id == 0x9FL) channels = uint(a).toInt()
                0x41E4L -> { // BlockAdditionMapping: Dolby Vision
                    var addType = 0L; var extra: ByteArray? = null
                    for (b in children(c)) when (b.id) {
                        0x41E7L -> addType = uint(b)
                        0x41EDL -> if (b.size in 5..64) extra = s.bytes(b.dataPos, b.size.toInt())
                    }
                    if ((addType == DVCC || addType == DVVC) && extra != null) dvRecord(extra).let { dv = it.first; dvCompat = it.second }
                }
            }
            // Sin idioma marcado, la norma de MKV dice "inglés" (mkvmerge ni lo anota), como lo lee NOVA.
            // Si el nombre de la pista dice otro idioma ("Español Latino"), gana el nombre. "und" marcado = sin idioma.
            val language = trackLang(bcp.ifBlank { lang }, name, untagged = if (lang.isEmpty() && bcp.isEmpty()) "eng" else "")
            when (type) {
                1L -> if (video == null) {
                    // Beta 64: si el MKV no lo anota, lo que dice el video (SPS del HEVC).
                    val sps = if (codec.contains("HEVC")) priv?.let { hvccSps(it) }?.let { hevcSps(it) } else null
                    var hdr = hdrOf(transfer.takeIf { it > 0 } ?: sps?.transfer?.toLong() ?: 0L)
                    // HDR10+ va en los cuadros: se mira el primer pedazo del video (solo si es HEVC con PQ).
                    if (hdr == "HDR10" && clusterAt > 0) runCatching {
                        if (hasHdr10Plus(read(clusterAt, minOf(3L shl 20, s.size - clusterAt).toInt()))) hdr = "HDR10+"
                    }
                    video = VideoInfo(
                        codec = videoCodec(codec), width = w, height = h,
                        bits = bits.takeIf { it > 0 } ?: sps?.bits?.takeIf { it in 8..16 } ?: priv?.let { hvccBits(codec, it) } ?: 0,
                        fps = if (frameNs > 0) 1e9 / frameNs else 0.0,
                        hdr = hdr, dvProfile = dv, dvCompat = dvCompat,
                    )
                }
                2L -> audio += AudioTrack(audioCodec(codec), channels, language, name, def, name.contains("atmos", true))
                17L -> subs += SubTrack(subFormat(codec), language, name, forced || forcedByName(name), def)
            }
        }
        return Tech(video, audio, subs, duration)
    }

    /** Busca en el SeekHead dónde está el elemento [id] (posición absoluta). */
    private fun seekTo(seekHead: El, id: Long, segmentData: Long): Long {
        for (seek in children(seekHead)) {
            if (seek.id != 0x4DBBL) continue
            var sid = 0L; var pos = -1L
            for (c in children(seek)) when (c.id) {
                0x53ABL -> sid = uint(c)
                0x53ACL -> pos = uint(c)
            }
            if (sid == id && pos >= 0) return segmentData + pos
        }
        return -1
    }

    private fun videoCodec(id: String) = when {
        id.startsWith("V_MPEGH/ISO/HEVC") -> "HEVC"
        id.startsWith("V_MPEG4/ISO/AVC") -> "AVC"
        id.startsWith("V_AV1") -> "AV1"
        id.startsWith("V_VP9") -> "VP9"
        id.startsWith("V_MPEG2") -> "MPEG-2"
        else -> id.removePrefix("V_")
    }

    private fun audioCodec(id: String) = when {
        id == "A_EAC3" -> "E-AC3"
        id == "A_AC3" -> "AC3"
        id.startsWith("A_DTS") -> "DTS"
        id == "A_TRUEHD" -> "TrueHD"
        id.startsWith("A_AAC") -> "AAC"
        id == "A_OPUS" -> "Opus"
        id == "A_FLAC" -> "FLAC"
        id == "A_MPEG/L3" -> "MP3"
        id.startsWith("A_PCM") -> "PCM"
        else -> id.removePrefix("A_")
    }

    private fun subFormat(id: String) = when {
        id == "S_TEXT/UTF8" || id == "S_TEXT/ASCII" -> "SRT"
        id == "S_TEXT/ASS" || id == "S_TEXT/SSA" || id == "S_ASS" || id == "S_SSA" -> "ASS"
        id == "S_HDMV/PGS" -> "PGS"
        id == "S_VOBSUB" -> "VobSub"
        id == "S_TEXT/WEBVTT" -> "WebVTT"
        else -> id.removePrefix("S_")
    }
}

private const val DVCC = 0x64766343L // "dvcC"
private const val DVVC = 0x64767643L // "dvvC"

/** Registro de configuración de Dolby Vision: (perfil, compatibilidad de la capa base). */
internal fun dvRecord(b: ByteArray): Pair<Int, Int> {
    if (b.size < 5) return 0 to 0
    val profile = (b[2].toInt() and 0xFF) shr 1
    val compat = (b[4].toInt() and 0xFF) shr 4
    return profile to compat
}

/** Bits del video según la configuración HEVC (hvcC): bitDepthLumaMinus8 en el byte 17. */
private fun hvccBits(codec: String, p: ByteArray): Int? =
    if (codec.contains("HEVC") && p.size > 17) (p[17].toInt() and 0x07) + 8 else null

/** Curva de transferencia (ISO/IEC 23091-2): 16 = PQ (HDR10), 18 = HLG. */
private fun hdrOf(transfer: Long) = when (transfer) { 16L -> "HDR10"; 18L -> "HLG"; else -> "" }

// ---------------------------------------------------------------------------------------------- MP4

private class Mp4(read: ReadAt, size: Long) {
    private val s = Src(read, size)

    private class Box(val type: String, val start: Long, val dataPos: Long, val end: Long)

    private fun box(pos: Long, limit: Long): Box? {
        if (pos + 8 > limit) return null
        var size = be(s.bytes(pos, 4), 0, 4)
        val type = String(s.bytes(pos + 4, 4), Charsets.ISO_8859_1)
        var data = pos + 8
        if (size == 1L) { size = be(s.bytes(pos + 8, 8), 0, 8); data = pos + 16 }
        else if (size == 0L) size = limit - pos
        if (size < 8) return null
        return Box(type, pos, data, minOf(pos + size, limit))
    }

    private fun kids(from: Long, end: Long): List<Box> {
        val out = ArrayList<Box>()
        var p = from
        while (p < end) {
            val b = box(p, end) ?: break
            out += b
            p = b.end
        }
        return out
    }

    private fun Box.find(vararg path: String): Box? {
        var cur: Box? = this
        for (t in path) cur = cur?.let { c -> kids(c.dataPos, c.end).firstOrNull { it.type == t } }
        return cur
    }

    private fun u(pos: Long, n: Int) = be(s.bytes(pos, n), 0, n)

    fun parse(): Tech {
        val moov = kids(0, s.size).firstOrNull { it.type == "moov" } ?: throw IOException(t(R.string.tech_no_moov))
        var duration = 0L
        moov.find("mvhd")?.let { m ->
            val v = s.byte(m.dataPos)
            val (scale, dur) = if (v == 1) u(m.dataPos + 20, 4) to u(m.dataPos + 24, 8) else u(m.dataPos + 12, 4) to u(m.dataPos + 16, 4)
            if (scale > 0) duration = dur * 1000 / scale
        }
        var video: VideoInfo? = null
        val audio = ArrayList<AudioTrack>()
        val subs = ArrayList<SubTrack>()
        for (trak in kids(moov.dataPos, moov.end).filter { it.type == "trak" }) {
            val mdia = trak.find("mdia") ?: continue
            val handler = mdia.find("hdlr")?.let { String(s.bytes(it.dataPos + 8, 4), Charsets.ISO_8859_1) } ?: continue
            val tkhdFlags = trak.find("tkhd")?.let { u(it.dataPos + 1, 3) } ?: 1L
            var lang = "und"; var timescale = 0L
            mdia.find("mdhd")?.let { m ->
                val v = s.byte(m.dataPos)
                val off = if (v == 1) 32 else 20
                timescale = if (v == 1) u(m.dataPos + 20, 4) else u(m.dataPos + 12, 4)
                val packed = u(m.dataPos + off, 2).toInt()
                lang = String(charArrayOf(((packed shr 10 and 31) + 0x60).toChar(), ((packed shr 5 and 31) + 0x60).toChar(), ((packed and 31) + 0x60).toChar()))
            }
            mdia.find("elng")?.let { lang = String(s.bytes(it.dataPos + 4, (it.end - it.dataPos - 4).toInt().coerceIn(0, 32)), Charsets.US_ASCII).trimEnd('\u0000') }
            val name = trak.find("udta", "name")?.let { String(s.bytes(it.dataPos, (it.end - it.dataPos).toInt().coerceIn(0, 256)), Charsets.UTF_8).trimEnd('\u0000') } ?: ""
            val stbl = mdia.find("minf", "stbl") ?: continue
            val stsd = stbl.find("stsd") ?: continue
            val entry = kids(stsd.dataPos + 8, stsd.end).firstOrNull() ?: continue
            val def = tkhdFlags and 1L != 0L
            when (handler) {
                "vide" -> if (video == null) {
                    val w = u(entry.dataPos + 24, 2).toInt(); val h = u(entry.dataPos + 26, 2).toInt()
                    val inner = kids(entry.dataPos + 78, entry.end)
                    var bits = 0; var hdr = ""; var dv = 0; var dvCompat = 0
                    inner.firstOrNull { it.type == "hvcC" }?.let { if (it.end - it.dataPos > 17) bits = (s.byte(it.dataPos + 17) and 0x07) + 8 }
                    inner.firstOrNull { it.type == "colr" }?.let { c ->
                        if (String(s.bytes(c.dataPos, 4), Charsets.ISO_8859_1) == "nclx") hdr = hdrOf(u(c.dataPos + 6, 2))
                    }
                    inner.firstOrNull { it.type == "dvcC" || it.type == "dvvC" || it.type == "dvwC" }?.let { b ->
                        dvRecord(s.bytes(b.dataPos, 5)).let { dv = it.first; dvCompat = it.second }
                    }
                    var fps = 0.0
                    stbl.find("stts")?.let { t -> if (u(t.dataPos + 4, 4) > 0 && timescale > 0) u(t.dataPos + 12, 4).takeIf { it > 0 }?.let { fps = timescale.toDouble() / it } }
                    val codec = when (entry.type) {
                        "hvc1", "hev1" -> "HEVC"
                        "dvh1", "dvhe" -> { if (dv == 0) dv = 5; "HEVC" }
                        "avc1", "avc3" -> "AVC"
                        "dva1", "dvav" -> "AVC"
                        "av01" -> "AV1"
                        "vp09" -> "VP9"
                        else -> entry.type
                    }
                    if (bits == 0 && codec == "AVC") bits = 8
                    video = VideoInfo(codec, w, h, bits, fps, hdr, dv, dvCompat)
                }
                "soun" -> {
                    var channels = u(entry.dataPos + 16, 2).toInt()
                    val inner = kids(entry.dataPos + 28, entry.end)
                    var atmos = false
                    val codec = when (entry.type) {
                        "ec-3" -> {
                            inner.firstOrNull { it.type == "dec3" }?.let { d -> dec3(d).let { channels = it.first; atmos = it.second } }
                            "E-AC3"
                        }
                        "ac-3" -> {
                            inner.firstOrNull { it.type == "dac3" }?.let { d ->
                                val v = u(d.dataPos, 3).toInt()
                                channels = acmodChannels((v shr 11) and 7) + ((v shr 10) and 1)
                            }
                            "AC3"
                        }
                        "mp4a" -> "AAC"
                        "Opus" -> "Opus"
                        "fLaC" -> "FLAC"
                        "dtsc", "dtsh", "dtsl", "dtse" -> "DTS"
                        "mlpa" -> "TrueHD"
                        else -> entry.type
                    }
                    audio += AudioTrack(codec, channels, trackLang(lang, name), name, def, atmos || name.contains("atmos", true))
                }
                "sbtl", "text", "subt" -> subs += SubTrack(
                    when (entry.type) { "tx3g" -> "Texto"; "wvtt" -> "WebVTT"; "stpp" -> "TTML"; else -> entry.type },
                    trackLang(lang, name), name, forcedByName(name), def,
                )
            }
        }
        return Tech(video, audio, subs, duration)
    }

    /** E-AC3 (caja dec3): canales del primer flujo y si trae Atmos (bandera JOC de la extensión tipo A). */
    private fun dec3(d: Box): Pair<Int, Boolean> {
        val len = (d.end - d.dataPos).toInt()
        val b = s.bytes(d.dataPos, len)
        if (len < 5) return 2 to false
        val bits = Bits(b)
        bits.skip(13)
        val numInd = bits.read(3) + 1
        var channels = 2
        for (i in 0 until numInd) {
            bits.skip(2 + 5 + 1 + 1 + 3) // fscod, bsid, reservado, asvc, bsmod
            val acmod = bits.read(3); val lfe = bits.read(1)
            bits.skip(3)
            val numDep = bits.read(4)
            var extra = 0
            if (numDep > 0) {
                val loc = bits.read(9)
                // Ubicaciones de canales extra (Lrs/Rrs, Lc/Rc…): de a pares, salvo las simples.
                for (k in 0 until 9) if (loc shr (8 - k) and 1 == 1) extra += if (k in setOf(2, 3, 7, 8)) 1 else 2
            } else bits.skip(1)
            if (i == 0) channels = acmodChannels(acmod) + lfe + extra
        }
        // Extensión opcional: 7 bits reservados + flag_ec3_extension_type_a (Atmos JOC) + complexity_index.
        val atmos = bits.left() >= 16 && run { bits.skip(7); bits.read(1) == 1 }
        return channels to atmos
    }

    private class Bits(private val b: ByteArray) {
        private var pos = 0
        fun left() = b.size * 8 - pos
        fun read(n: Int): Int {
            var v = 0
            repeat(n) {
                val bit = if (pos / 8 < b.size) (b[pos / 8].toInt() shr (7 - pos % 8)) and 1 else 0
                v = (v shl 1) or bit; pos++
            }
            return v
        }
        fun skip(n: Int) { pos += n }
    }
}

private fun acmodChannels(acmod: Int) = intArrayOf(2, 1, 2, 3, 3, 4, 4, 5)[acmod and 7]

// --------------------------------------------------------------------------------------- Para mostrar

/** "4K", "1080p", "720p" o "SD" según el ancho (o el alto: los cinemascope 1920×800 son 1080p). */
fun resolutionLabel(w: Int, h: Int) = when {
    w >= 3200 || h >= 2000 -> "4K"
    w >= 1800 || h >= 1000 -> "1080p"
    w >= 1200 || h >= 700 -> "720p"
    w > 0 -> "SD"
    else -> ""
}

fun channelsLabel(c: Int) = when (c) { 1 -> "1.0"; 2 -> "2.0"; 3 -> "2.1"; 6 -> "5.1"; 7 -> "6.1"; 8 -> "7.1"; else -> if (c > 0) app.flarebelt.t(app.flarebelt.R.string.channels_n, c) else "" }

/** "Dolby Vision 8.1", "HDR10", "HLG" o "" (SDR). */
fun hdrLabel(v: VideoInfo) = when {
    v.dvProfile > 0 -> "Dolby Vision ${v.dvProfile}" + (if (v.dvCompat > 0) ".${v.dvCompat}" else "") + (if (v.hdr == "HDR10+") " + HDR10+" else "")
    else -> v.hdr
}

/** Códigos ISO 639-2/B ("fre", "ger") y otros de uso común que Android no reconoce solos. */
private val B_CODES = mapOf(
    "fre" to "fr", "ger" to "de", "chi" to "zh", "cze" to "cs", "gre" to "el", "dut" to "nl", "rum" to "ro", "per" to "fa",
    "alb" to "sq", "arm" to "hy", "baq" to "eu", "bur" to "my", "geo" to "ka", "ice" to "is", "mac" to "mk", "mao" to "mi",
    "may" to "ms", "slo" to "sk", "tib" to "bo", "wel" to "cy", "scc" to "sr", "scr" to "hr", "esp" to "es", "pob" to "pt-BR",
    "fil" to "fil", "nob" to "nb", "nno" to "nn",
)

/** "spa" → "es", "hun" → "hu" (con la lista de Android). */
private val ISO3 by lazy {
    java.util.Locale.getISOLanguages().associateBy { runCatching { java.util.Locale(it).isO3Language }.getOrDefault("") }
}

/** Beta 124: los nombres de idioma salen en el idioma de la app. Para comparar se usa [langKey]. */
private val SHOWN get() = app.flarebelt.Lang.locale()

/** Pasa cualquier código ("spa", "es-419", "fre", "pob") a etiqueta BCP 47 ("es", "es-419", "fr", "pt-BR"). */
private fun bcp(code: String): String {
    val parts = code.trim().replace('_', '-').split('-')
    val base = parts[0].lowercase()
    val rest = parts.drop(1).joinToString("-").let { if (it.isEmpty()) "" else "-$it" }
    B_CODES[base]?.let { return it + rest }
    if (base.length == 3) ISO3[base]?.let { return it + rest }
    return base + rest
}

private val NAME_LANGS = listOf(
    Regex("(?i)espa[ñn]ol|castellano|latino|spanish|\\bspa\\b|\\besp\\b|\\blat\\b") to "spa",
    Regex("(?i)english|ingl[eé]s|\\beng\\b") to "eng",
    Regex("(?i)portugu[eê]s|portuguese|brasil|\\bpor\\b") to "por",
    Regex("(?i)fran[cç][eé]s|french|fran[cç]ais|\\bfre\\b") to "fre",
    Regex("(?i)italiano|italian|\\bita\\b") to "ita",
    Regex("(?i)alem[aá]n|german|deutsch|\\bger\\b") to "ger",
    Regex("(?i)japon[eé]s|japanese|\\bjpn\\b") to "jpn",
    Regex("(?i)coreano|korean|\\bkor\\b") to "kor",
    Regex("(?i)catal[aà]n?|\\bcat\\b") to "cat",
)

/** Idioma de la pista: el marcado si sirve; si no ("", "und"), el que diga el nombre ("Español Latino", "English SDH"). */
fun trackLang(code: String, name: String, untagged: String = ""): String {
    if (langName(code).isNotEmpty()) return code
    return NAME_LANGS.firstOrNull { it.first.containsMatchIn(name) }?.second ?: untagged
}

private fun forcedByName(name: String) = Regex("(?i)forced|forzad").containsMatchIn(name)

/** "Español", "Español (Latinoamérica)", "Húngaro"… con la lista de idiomas de Android ("" si no se sabe). */
fun langName(code: String): String {
    val c = code.trim()
    val base = c.lowercase().substringBefore('-').substringBefore('_')
    if (base.isBlank() || base == "und" || base == "zxx" || base == "mis" || base == "mul") return ""
    val loc = java.util.Locale.forLanguageTag(bcp(c))
    val shown = SHOWN
    val lang = loc.getDisplayLanguage(shown)
    if (lang.isBlank() || lang.equals(loc.language, true)) return c
    val region = if (loc.country == "419") app.flarebelt.t(app.flarebelt.R.string.latin_america) else loc.getDisplayCountry(shown)
    val name = lang.replaceFirstChar { it.titlecase(shown) }
    return if (region.isBlank()) name else "$name ($region)"
}

/** Solo el idioma, sin la variante: "Español" para "es-419". Para mostrar; para comparar, [langKey]. */
fun langBase(code: String): String = langName(code).substringBefore(" (")

/** Beta 124: el idioma como código, sin variante ("es" para "spa", "es-419" o "esp"); "" si no se sabe. Sirve para comparar. */
fun langKey(code: String): String {
    val c = code.trim()
    val base = c.lowercase().substringBefore('-').substringBefore('_')
    if (base.isBlank() || base == "und" || base == "zxx" || base == "mis" || base == "mul") return ""
    if (langName(c).isEmpty()) return ""
    return java.util.Locale.forLanguageTag(bcp(c)).language.ifEmpty { base }
}

/** Abreviatura para insignias: "ESP", "ING", "POR"… */
fun langShort(code: String): String {
    val n = langBase(code)
    if (n.isEmpty()) return ""
    if (langKey(code) == "en" && SHOWN.language == "es") return "ING"
    val plain = java.text.Normalizer.normalize(n, java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    // Escrituras que no son latinas (日本語, Русский…): el código del idioma.
    return if (plain.take(3).all { it in 'A'..'Z' || it in 'a'..'z' }) plain.take(3).uppercase() else langKey(code).uppercase()
}

/** ¿Hay audio en español? (para el filtro). */
fun Tech.hasSpanishAudio() = audio.any { langKey(it.lang) == "es" }

// ------------------------------------------------------------------------------------- Guardar y leer

/** Versión del lector: si cambia, se vuelve a analizar lo que falló. */
const val TECH_PARSER = 4 // 4 (beta 64): HDR leído del video HEVC y HDR10+. 2 (beta 19): idioma por el nombre de la pista. 3 (beta 20): MKV sin marca = inglés, todos los idiomas

private fun clean(s: String) = s.replace('|', '/').replace('\n', ' ')

fun Tech.toRow(fp: String, now: Long) = app.flarebelt.data.TechRow(
    fingerprint = fp, ok = true,
    videoCodec = video?.codec.orEmpty(), width = video?.width ?: 0, height = video?.height ?: 0, bits = video?.bits ?: 0,
    fps = video?.fps ?: 0.0, hdr = video?.hdr.orEmpty(), dvProfile = video?.dvProfile ?: 0, dvCompat = video?.dvCompat ?: 0,
    audio = audio.joinToString("\n") { listOf(clean(it.codec), it.channels, clean(it.lang), if (it.default) 1 else 0, if (it.atmos) 1 else 0, clean(it.name)).joinToString("|") },
    subs = subs.joinToString("\n") { listOf(clean(it.format), clean(it.lang), if (it.forced) 1 else 0, if (it.default) 1 else 0, clean(it.name)).joinToString("|") },
    durationMs = durationMs, analyzedAt = now, parser = TECH_PARSER,
)

fun app.flarebelt.data.TechRow.toTech(): Tech? {
    if (!ok) return null
    val v = if (videoCodec.isNotEmpty() || width > 0) VideoInfo(videoCodec, width, height, bits, fps, hdr, dvProfile, dvCompat) else null
    val a = audio.lines().filter { it.isNotBlank() }.map { l ->
        val p = l.split('|')
        AudioTrack(p.getOrElse(0) { "" }, p.getOrNull(1)?.toIntOrNull() ?: 0, p.getOrElse(2) { "" }, p.getOrElse(5) { "" }, p.getOrNull(3) == "1", p.getOrNull(4) == "1")
    }
    val s = subs.lines().filter { it.isNotBlank() }.map { l ->
        val p = l.split('|')
        SubTrack(p.getOrElse(0) { "" }, p.getOrElse(1) { "" }, p.getOrElse(4) { "" }, p.getOrNull(2) == "1", p.getOrNull(3) == "1")
    }
    return Tech(v, a, s, durationMs)
}

/** Insignias cortas: "4K", "DV", "HDR10", "5.1", "Atmos". */
fun Tech.badges(): List<String> {
    val v = video
    val out = ArrayList<String>()
    if (v != null) {
        resolutionLabel(v.width, v.height).ifEmpty { null }?.let { out += it }
        when { v.dvProfile > 0 -> out += "DV"; v.hdr.isNotEmpty() -> out += v.hdr }
    }
    audio.maxOfOrNull { it.channels }?.takeIf { it >= 6 }?.let { out += channelsLabel(it) }
    if (audio.any { it.atmos }) out += "Atmos"
    return out
}

/** Para la tarjeta de la versión: "HEVC 10 bits · Dolby Vision 8.1 · 23,976 fps · 3840×1600". */
fun Tech.videoLine(): String? = video?.let { v ->
    listOfNotNull(
        listOfNotNull(v.codec.ifEmpty { null }, if (v.bits > 0) app.flarebelt.t(app.flarebelt.R.string.bits, v.bits) else null).joinToString(" ").ifEmpty { null },
        hdrLabel(v).ifEmpty { "SDR" },
        if (v.fps > 0) "%.3f".format(SHOWN, v.fps).trimEnd('0').trimEnd(',', '.') + " fps" else null,
        if (v.width > 0) "${v.width}×${v.height}" else null,
    ).joinToString(" · ")
}

/** "Español E-AC3 5.1 Atmos (por defecto) · Inglés AC3 2.0". */
fun Tech.audioLine(): String? = audio.takeIf { it.isNotEmpty() }?.joinToString(" · ") { a ->
    listOfNotNull(langName(a.lang).ifEmpty { app.flarebelt.t(app.flarebelt.R.string.no_language) }, a.codec, channelsLabel(a.channels).ifEmpty { null }, if (a.atmos) "Atmos" else null).joinToString(" ") +
        if (a.default && audio.size > 1) app.flarebelt.t(app.flarebelt.R.string.default_paren) else ""
}

/** "Español (SRT) · Inglés (ASS, forzados)". */
fun Tech.subsLine(): String? = subs.takeIf { it.isNotEmpty() }?.joinToString(" · ") { s ->
    langName(s.lang).ifEmpty { app.flarebelt.t(app.flarebelt.R.string.no_language) } + " (" + listOfNotNull(s.format, if (s.forced) app.flarebelt.t(app.flarebelt.R.string.forced) else null).joinToString(", ") + ")"
}
