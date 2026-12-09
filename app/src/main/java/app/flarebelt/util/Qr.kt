package app.flarebelt.util

/**
 * Codificador de QR chiquito y sin dependencias (para el «☕ Invitame un cafecito» en la tele, que no tiene
 * navegador). Modo byte (UTF-8), corrección de errores nivel M, versiones 1 a 10 (hasta ~213 bytes), con la
 * máscara de menor penalidad. Basado en el estándar ISO/IEC 18004 (mismo método que el codificador de Nayuki).
 * Probado leyéndolo de vuelta con zxing en tools/jvmtest (QrTest).
 *
 * [encode] devuelve la matriz: `m[y][x] == true` es módulo oscuro. No incluye el margen blanco (dejar 4 módulos).
 */
object Qr {
    // Nivel M, versiones 1..10: codewords de corrección por bloque y cantidad de bloques.
    private val ECC_PER_BLOCK = intArrayOf(0, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26)
    private val NUM_BLOCKS = intArrayOf(0, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5)

    fun encode(text: String): Array<BooleanArray> {
        val data = text.toByteArray(Charsets.UTF_8)
        var ver = 1
        while (true) {
            require(ver <= 10) { "Texto demasiado largo para el QR" }
            val capBits = dataCodewords(ver) * 8
            val used = 4 + (if (ver < 10) 8 else 16) + data.size * 8
            if (used <= capBits) break
            ver++
        }
        // Bits de datos.
        val bits = ArrayList<Boolean>()
        fun put(v: Int, n: Int) { for (i in n - 1 downTo 0) bits.add((v ushr i) and 1 != 0) }
        put(0b0100, 4)
        put(data.size, if (ver < 10) 8 else 16)
        data.forEach { put(it.toInt() and 0xFF, 8) }
        val cap = dataCodewords(ver) * 8
        put(0, minOf(4, cap - bits.size))
        put(0, (8 - bits.size % 8) % 8)
        var pad = 0xEC
        while (bits.size < cap) { put(pad, 8); pad = pad xor 0xEC xor 0x11 }
        val dataCw = IntArray(bits.size / 8) { i -> (0 until 8).fold(0) { a, j -> (a shl 1) or (if (bits[i * 8 + j]) 1 else 0) } }

        val all = interleave(ver, dataCw)
        val size = ver * 4 + 17
        val m = Array(size) { BooleanArray(size) }
        val fn = Array(size) { BooleanArray(size) }
        drawFunctions(ver, m, fn)
        drawCodewords(all, m, fn)
        var best = 0; var bestScore = Int.MAX_VALUE
        for (mask in 0 until 8) {
            applyMask(mask, m, fn)
            drawFormat(mask, m, fn)
            val s = penalty(m)
            if (s < bestScore) { bestScore = s; best = mask }
            applyMask(mask, m, fn) // deshace (xor)
        }
        applyMask(best, m, fn)
        drawFormat(best, m, fn)
        return m
    }

    private fun rawModules(ver: Int): Int {
        var r = (16 * ver + 128) * ver + 64
        if (ver >= 2) {
            val n = ver / 7 + 2
            r -= (25 * n - 10) * n - 55
            if (ver >= 7) r -= 36
        }
        return r
    }

    private fun dataCodewords(ver: Int) = rawModules(ver) / 8 - ECC_PER_BLOCK[ver] * NUM_BLOCKS[ver]

    private fun interleave(ver: Int, data: IntArray): IntArray {
        val numBlocks = NUM_BLOCKS[ver]; val eccLen = ECC_PER_BLOCK[ver]
        val raw = rawModules(ver) / 8
        val numShort = numBlocks - raw % numBlocks
        val shortLen = raw / numBlocks
        val div = rsDivisor(eccLen)
        val blocks = ArrayList<IntArray>()
        var k = 0
        for (i in 0 until numBlocks) {
            val dlen = shortLen - eccLen + (if (i < numShort) 0 else 1)
            val dat = data.copyOfRange(k, k + dlen); k += dlen
            val ecc = rsRemainder(dat, div)
            // Los bloques cortos llevan un hueco para alinear con los largos.
            val b = IntArray(shortLen + 1) { -1 }
            dat.copyInto(b, 0)
            ecc.copyInto(b, shortLen + 1 - eccLen)
            blocks.add(b)
        }
        val out = ArrayList<Int>()
        for (i in 0..shortLen) for (b in blocks) { if (b[i] >= 0) out.add(b[i]) }
        return out.toIntArray()
    }

    private fun gfMul(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z and 0xFF
    }

    private fun rsDivisor(degree: Int): IntArray {
        val r = IntArray(degree); r[degree - 1] = 1
        var root = 1
        repeat(degree) {
            for (j in 0 until degree) {
                r[j] = gfMul(r[j], root)
                if (j + 1 < degree) r[j] = r[j] xor r[j + 1]
            }
            root = gfMul(root, 0x02)
        }
        return r
    }

    private fun rsRemainder(data: IntArray, div: IntArray): IntArray {
        val r = IntArray(div.size)
        for (b in data) {
            val f = b xor r[0]
            for (i in 0 until r.size - 1) r[i] = r[i + 1]
            r[r.size - 1] = 0
            for (i in r.indices) r[i] = r[i] xor gfMul(div[i], f)
        }
        return r
    }

    private fun set(m: Array<BooleanArray>, fn: Array<BooleanArray>, x: Int, y: Int, dark: Boolean) {
        m[y][x] = dark; fn[y][x] = true
    }

    private fun drawFunctions(ver: Int, m: Array<BooleanArray>, fn: Array<BooleanArray>) {
        val size = m.size
        for (i in 0 until size) { set(m, fn, 6, i, i % 2 == 0); set(m, fn, i, 6, i % 2 == 0) }
        fun finder(cx: Int, cy: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val x = cx + dx; val y = cy + dy
                if (x !in 0 until size || y !in 0 until size) continue
                val d = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                set(m, fn, x, y, d != 2 && d != 4)
            }
        }
        finder(3, 3); finder(size - 4, 3); finder(3, size - 4)
        if (ver >= 2) {
            val n = ver / 7 + 2
            val step = (ver * 4 + n * 2 + 1) / (n * 2 - 2) * 2
            val pos = IntArray(n); pos[0] = 6
            var p = size - 7
            for (i in n - 1 downTo 1) { pos[i] = p; p -= step }
            for (i in 0 until n) for (j in 0 until n) {
                if ((i == 0 && j == 0) || (i == 0 && j == n - 1) || (i == n - 1 && j == 0)) continue
                for (dy in -2..2) for (dx in -2..2)
                    set(m, fn, pos[i] + dx, pos[j] + dy, maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy)) != 1)
            }
        }
        drawFormat(0, m, fn) // reserva las zonas de formato
        if (ver >= 7) {
            var rem = ver
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val bits = (ver shl 12) or rem
            for (i in 0 until 18) {
                val bit = (bits ushr i) and 1 != 0
                val a = size - 11 + i % 3; val b = i / 3
                set(m, fn, a, b, bit); set(m, fn, b, a, bit)
            }
        }
    }

    private fun drawFormat(mask: Int, m: Array<BooleanArray>, fn: Array<BooleanArray>) {
        val size = m.size
        val data = (0 shl 3) or mask // nivel M = 00
        var rem = data
        repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
        val bits = ((data shl 10) or rem) xor 0x5412
        fun b(i: Int) = (bits ushr i) and 1 != 0
        for (i in 0..5) set(m, fn, 8, i, b(i))
        set(m, fn, 8, 7, b(6)); set(m, fn, 8, 8, b(7)); set(m, fn, 7, 8, b(8))
        for (i in 9 until 15) set(m, fn, 14 - i, 8, b(i))
        for (i in 0 until 8) set(m, fn, size - 1 - i, 8, b(i))
        for (i in 8 until 15) set(m, fn, 8, size - 15 + i, b(i))
        set(m, fn, 8, size - 8, true)
    }

    private fun drawCodewords(data: IntArray, m: Array<BooleanArray>, fn: Array<BooleanArray>) {
        val size = m.size
        var i = 0
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) for (j in 0..1) {
                val x = right - j
                val up = ((right + 1) and 2) == 0
                val y = if (up) size - 1 - vert else vert
                if (!fn[y][x] && i < data.size * 8) {
                    m[y][x] = (data[i ushr 3] ushr (7 - (i and 7))) and 1 != 0
                    i++
                }
            }
            right -= 2
        }
    }

    private fun applyMask(mask: Int, m: Array<BooleanArray>, fn: Array<BooleanArray>) {
        val size = m.size
        for (y in 0 until size) for (x in 0 until size) {
            if (fn[y][x]) continue
            val inv = when (mask) {
                0 -> (x + y) % 2 == 0
                1 -> y % 2 == 0
                2 -> x % 3 == 0
                3 -> (x + y) % 3 == 0
                4 -> (x / 3 + y / 2) % 2 == 0
                5 -> x * y % 2 + x * y % 3 == 0
                6 -> (x * y % 2 + x * y % 3) % 2 == 0
                else -> ((x + y) % 2 + x * y % 3) % 2 == 0
            }
            if (inv) m[y][x] = !m[y][x]
        }
    }

    /** Penalidad simplificada (reglas 1, 2 y 4 del estándar): alcanza para elegir una máscara razonable. */
    private fun penalty(m: Array<BooleanArray>): Int {
        val size = m.size
        var s = 0
        for (y in 0 until size) {
            var run = 1
            for (x in 1 until size) {
                if (m[y][x] == m[y][x - 1]) { run++; if (run == 5) s += 3 else if (run > 5) s++ } else run = 1
            }
        }
        for (x in 0 until size) {
            var run = 1
            for (y in 1 until size) {
                if (m[y][x] == m[y - 1][x]) { run++; if (run == 5) s += 3 else if (run > 5) s++ } else run = 1
            }
        }
        for (y in 0 until size - 1) for (x in 0 until size - 1) {
            val c = m[y][x]
            if (c == m[y][x + 1] && c == m[y + 1][x] && c == m[y + 1][x + 1]) s += 3
        }
        val dark = m.sumOf { r -> r.count { it } }
        val total = size * size
        val k = (kotlin.math.abs(dark * 20 - total * 10) + total - 1) / total - 1
        s += maxOf(0, k) * 10
        return s
    }
}
