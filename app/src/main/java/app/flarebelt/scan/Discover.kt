package app.flarebelt.scan

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/** Una PC que comparte carpetas en la red. [name] es el nombre de Windows, si se pudo averiguar. */
data class FoundPc(val ip: String, val name: String?)

/**
 * Busca PCs con carpetas compartidas en la red local, como NOVA:
 * prueba el puerto de Windows (445) en todas las direcciones de la red (/24) y les pregunta el nombre (NetBIOS).
 * Puede no encontrar todas (depende de cómo esté configurado Windows): siempre se puede cargar a mano.
 */
object Discover {
    /** Las redes /24 de esta tele, por ejemplo "192.168.0.". */
    fun prefixes(): List<Pair<String, String>> =
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
            .flatMap { ni -> ni.inetAddresses.toList().filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress } }
            .map { it.hostAddress!!.substringBeforeLast('.') + "." to it.hostAddress!! }
            .distinctBy { it.first }

    suspend fun scan(onProgress: (Int, Int) -> Unit = { _, _ -> }): List<FoundPc> = withContext(Dispatchers.IO) {
        val nets = prefixes()
        val targets = nets.flatMap { (p, me) -> (1..254).map { "$p$it" }.filter { it != me } }
        val gate = Semaphore(48)
        var done = 0
        coroutineScope {
            targets.map { ip ->
                async {
                    gate.withPermit {
                        val open = smbOpen(ip)
                        synchronized(this@Discover) { done++; onProgress(done, targets.size) }
                        if (open) FoundPc(ip, netbiosName(ip)) else null
                    }
                }
            }.awaitAll().filterNotNull()
        }.sortedBy { it.ip.substringAfterLast('.').toIntOrNull() ?: 0 }
    }

    private fun smbOpen(ip: String): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress(ip, 445), 400); true }
    }.getOrDefault(false)

    /** Pregunta el nombre de la PC por NetBIOS (puerto 137). null si no contesta. */
    fun netbiosName(ip: String): String? = runCatching {
        val q = ByteArray(50)
        q[0] = 0x13; q[1] = 0x37          // id
        q[5] = 1                          // 1 pregunta
        q[12] = 0x20                      // nombre codificado: "*" + 15 ceros
        val raw = ByteArray(16).also { it[0] = '*'.code.toByte() }
        for (i in 0 until 16) {
            val b = raw[i].toInt() and 0xFF
            q[13 + 2 * i] = ('A'.code + (b shr 4)).toByte()
            q[14 + 2 * i] = ('A'.code + (b and 0x0F)).toByte()
        }
        q[45] = 0; q[46] = 0; q[47] = 0x21; q[48] = 0; q[49] = 1  // fin del nombre, tipo NBSTAT, clase IN
        DatagramSocket().use { s ->
            s.soTimeout = 600
            s.send(DatagramPacket(q, q.size, InetAddress.getByName(ip), 137))
            val buf = ByteArray(1024)
            val p = DatagramPacket(buf, buf.size)
            s.receive(p)
            val n = buf[56].toInt() and 0xFF
            (0 until n).map { 57 + it * 18 }.firstNotNullOfOrNull { o ->
                if (o + 18 > p.length) return@firstNotNullOfOrNull null
                val suffix = buf[o + 15].toInt() and 0xFF
                val group = (buf[o + 16].toInt() and 0x80) != 0
                if (!group && (suffix == 0x20 || suffix == 0x00)) String(buf, o, 15, Charsets.US_ASCII).trim() else null
            }
        }
    }.getOrNull()?.takeIf { it.isNotBlank() }
}
