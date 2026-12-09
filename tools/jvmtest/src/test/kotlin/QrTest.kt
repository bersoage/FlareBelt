import app.flarebelt.util.Qr
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.client.j2se.BufferedImageLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals

class QrTest {
    private fun decode(text: String): String {
        val m = Qr.encode(text)
        val q = 4; val s = 6; val n = m.size
        val img = BufferedImage((n + 2 * q) * s, (n + 2 * q) * s, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until img.height) for (x in 0 until img.width) {
            val mx = x / s - q; val my = y / s - q
            val dark = mx in 0 until n && my in 0 until n && m[my][mx]
            img.setRGB(x, y, if (dark) 0x000000 else 0xFFFFFF)
        }
        val bmp = BinaryBitmap(HybridBinarizer(BufferedImageLuminanceSource(img)))
        return QRCodeReader().decode(bmp, mapOf(DecodeHintType.PURE_BARCODE to true)).text
    }

    @Test fun cafecito() = assertEquals("https://cafecito.app/bersoage", decode("https://cafecito.app/bersoage"))
    @Test fun paypal() = assertEquals("https://paypal.me/bersoage", decode("https://paypal.me/bersoage"))

    @Test fun todasLasVersiones() {
        // Largos que caen en cada versión de 1 a 10 (bloques cortos y largos, info de versión desde la 7).
        for (len in listOf(1, 10, 14, 20, 26, 40, 60, 80, 100, 120, 140, 160, 180, 200, 213)) {
            val t = (0 until len).map { "abcdefghijklmnopqrstuvwxyz0123456789/:.?=&"[(it * 7) % 42] }.joinToString("")
            assertEquals(t, decode(t), "largo $len")
        }
    }

    @Test fun utf8() = assertEquals("Invitame un cafecito ☕ ñandú", decode("Invitame un cafecito ☕ ñandú"))
}
