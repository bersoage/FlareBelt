package app.flarebelt.scan

/*
 * Beta 64: lo que dice el propio video HEVC (sin nada de Android: se prueba en JVM).
 * - Muchos MKV no anotan el HDR en el contenedor: la curva de transferencia va en el SPS del video (VUI).
 * - HDR10+ va en los cuadros (SEI ST 2094-40): se busca en los primeros megas del video.
 */

data class HevcInfo(val bits: Int, val transfer: Int)

private class Bits(private val b: ByteArray) {
    private var pos = 0 // en bits
    fun u(n: Int): Int {
        var v = 0
        repeat(n) {
            val byte = pos ushr 3
            if (byte >= b.size) throw IndexOutOfBoundsException()
            v = (v shl 1) or ((b[byte].toInt() shr (7 - (pos and 7))) and 1)
            pos++
        }
        return v
    }
    fun skip(n: Int) { repeat(n) { u(1) } }
    fun ue(): Int {
        var zeros = 0
        while (u(1) == 0) { zeros++; if (zeros > 31) throw IllegalStateException() }
        return ((1 shl zeros) - 1) + if (zeros > 0) u(zeros) else 0
    }
    fun se(): Int { val k = ue(); return if (k and 1 == 1) (k + 1) / 2 else -(k / 2) }
}

/** Saca los bytes de prevención (00 00 03 → 00 00). */
private fun rbsp(nal: ByteArray): ByteArray {
    val out = java.io.ByteArrayOutputStream(nal.size)
    var zeros = 0
    for (x in nal) {
        val v = x.toInt() and 0xFF
        if (zeros >= 2 && v == 3) { zeros = 0; continue }
        out.write(v)
        zeros = if (v == 0) zeros + 1 else 0
    }
    return out.toByteArray()
}

/** El SPS dentro de la configuración HEVC (hvcC del MKV o del MP4), o null. */
fun hvccSps(p: ByteArray): ByteArray? {
    if (p.size < 23) return null
    var i = 23
    repeat(p[22].toInt() and 0xFF) {
        if (i + 3 > p.size) return null
        val type = p[i].toInt() and 0x3F
        val n = ((p[i + 1].toInt() and 0xFF) shl 8) or (p[i + 2].toInt() and 0xFF)
        i += 3
        repeat(n) {
            if (i + 2 > p.size) return null
            val len = ((p[i].toInt() and 0xFF) shl 8) or (p[i + 1].toInt() and 0xFF)
            i += 2
            if (i + len > p.size) return null
            if (type == 33) return p.copyOfRange(i, i + len)
            i += len
        }
    }
    return null
}

/** Bits y curva de transferencia del SPS (0 = no lo dice). Null si no se pudo leer. */
fun hevcSps(nal: ByteArray): HevcInfo? = runCatching {
    val r = Bits(rbsp(nal))
    r.skip(16) // encabezado del NAL
    r.skip(4)
    val maxSub = r.u(3)
    r.skip(1)
    // profile_tier_level
    r.skip(96)
    val subProfile = BooleanArray(maxSub); val subLevel = BooleanArray(maxSub)
    for (i in 0 until maxSub) { subProfile[i] = r.u(1) == 1; subLevel[i] = r.u(1) == 1 }
    if (maxSub > 0) for (i in maxSub until 8) r.skip(2)
    for (i in 0 until maxSub) { if (subProfile[i]) r.skip(88); if (subLevel[i]) r.skip(8) }
    r.ue() // sps id
    val chroma = r.ue()
    if (chroma == 3) r.skip(1)
    r.ue(); r.ue() // ancho y alto
    if (r.u(1) == 1) { r.ue(); r.ue(); r.ue(); r.ue() }
    val bits = r.ue() + 8
    r.ue()
    val pocBits = r.ue() + 4
    val ordering = r.u(1) == 1
    for (i in (if (ordering) 0 else maxSub)..maxSub) { r.ue(); r.ue(); r.ue() }
    repeat(6) { r.ue() }
    if (r.u(1) == 1 && r.u(1) == 1) scalingList(r)
    r.skip(2) // amp, sao
    if (r.u(1) == 1) { r.skip(8); r.ue(); r.ue(); r.skip(1) } // pcm
    val sets = r.ue()
    val deltas = IntArray(sets + 1)
    for (i in 0 until sets) deltas[i] = stRps(r, i, sets, deltas)
    if (r.u(1) == 1) repeat(r.ue()) { r.skip(pocBits); r.skip(1) }
    r.skip(2) // temporal mvp, strong intra smoothing
    var transfer = 0
    if (r.u(1) == 1) { // VUI
        if (r.u(1) == 1 && r.u(8) == 255) r.skip(32)
        if (r.u(1) == 1) r.skip(1)
        if (r.u(1) == 1) { r.skip(4); if (r.u(1) == 1) { r.skip(8); transfer = r.u(8) } }
    }
    HevcInfo(bits, transfer)
}.getOrNull()

private fun scalingList(r: Bits) {
    for (size in 0 until 4) {
        var m = 0
        while (m < 6) {
            if (r.u(1) == 0) r.ue()
            else {
                val n = minOf(64, 1 shl (4 + (size shl 1)))
                if (size > 1) r.se()
                repeat(n) { r.se() }
            }
            m += if (size == 3) 3 else 1
        }
    }
}

private fun stRps(r: Bits, idx: Int, num: Int, deltas: IntArray): Int {
    val inter = idx != 0 && r.u(1) == 1
    if (inter) {
        var deltaIdx = 1
        if (idx == num) deltaIdx = r.ue() + 1
        r.skip(1); r.ue()
        val ref = idx - deltaIdx
        var count = 0
        for (j in 0..deltas[ref]) {
            val used = r.u(1) == 1
            val use = used || r.u(1) == 1
            if (use) count++
        }
        return count
    }
    val neg = r.ue(); val pos = r.ue()
    repeat(neg + pos) { r.ue(); r.skip(1) }
    return neg + pos
}

/** HDR10+: SEI de ITU-T T.35 con país 0xB5, proveedor 0x003C, código 0x0001 y aplicación 4 (ST 2094-40). */
fun hasHdr10Plus(b: ByteArray): Boolean {
    val sig = byteArrayOf(0xB5.toByte(), 0x00, 0x3C, 0x00, 0x01, 0x04)
    outer@ for (i in 0..b.size - sig.size) {
        for (j in sig.indices) if (b[i + j] != sig[j]) continue@outer
        return true
    }
    return false
}
