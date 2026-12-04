package app.flarebelt.scan

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.security.bc.BCSecurityProvider
import java.io.EOFException
import java.io.IOException
import java.text.Collator
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Carpeta compartida de Windows (SMB2/3) con smbj.
 * [user] vacío = entra sin usuario (anónimo o invitado). Acepta "PC\usuario" o "DOMINIO\usuario".
 * Abrirla conecta en el acto: si la PC está apagada tira IOException.
 */
class SmbFs(
    host: String,
    share: String,
    private val root: String,
    user: String,
    password: String,
) : SourceFs {
    private val client = SMBClient(
        SmbConfig.builder()
            .withSecurityProvider(BCSecurityProvider())
            .withTimeout(20, TimeUnit.SECONDS)
            .withSoTimeout(30, TimeUnit.SECONDS)
            .build(),
    )
    private val conn: Connection
    private val session: Session
    private val disk: DiskShare
    private val collator = Collator.getInstance(Locale("es")).apply { strength = Collator.PRIMARY }

    init {
        try {
            conn = client.connect(host.trim())
            session = login(conn, user.trim(), password)
            disk = session.connectShare(share.trim().trim('\\', '/')) as? DiskShare
                ?: throw IOException("«$share» no es una carpeta compartida")
        } catch (e: Exception) {
            runCatching { client.close() }
            throw if (e is IOException) e else IOException(e.message ?: e.javaClass.simpleName, e)
        }
    }

    private fun login(c: Connection, user: String, password: String): Session {
        if (user.isEmpty()) {
            // Sin usuario: primero anónimo, después invitado.
            return runCatching { c.authenticate(AuthenticationContext.anonymous()) }
                .getOrElse { c.authenticate(AuthenticationContext.guest()) }
        }
        val (domain, name) = if ('\\' in user) user.substringBefore('\\') to user.substringAfter('\\') else "" to user
        return c.authenticate(AuthenticationContext(name, password.toCharArray(), domain))
    }

    private fun smb(path: String) = joinPath(root, path).replace('/', '\\')

    override fun rootExists() = root.isBlank() || disk.folderExists(smb(""))

    override fun walk(): List<Listed> {
        if (!rootExists()) throw IOException("No está la carpeta $root")
        val out = ArrayList<Listed>()
        fun go(rel: String) {
            for (f in disk.list(smb(rel))) {
                val name = f.fileName
                if (name == "." || name == ".." || name.startsWith(".")) continue
                val dir = f.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L
                val hidden = f.fileAttributes and FileAttributes.FILE_ATTRIBUTE_HIDDEN.value != 0L
                if (hidden) continue
                val p = joinPath(rel, name)
                if (dir) go(p) else if (isVideo(name)) out += Listed(p, f.endOfFile)
            }
        }
        go("")
        return out
    }

    override fun read(path: String, offset: Long, len: Int): ByteArray {
        disk.openFile(
            smb(path), EnumSet.of(AccessMask.GENERIC_READ), null,
            SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
        ).use { f ->
            val b = ByteArray(len)
            var done = 0
            while (done < len) {
                val n = f.read(b, offset + done, done, len - done)
                if (n <= 0) throw EOFException("Archivo más corto de lo esperado: $path")
                done += n
            }
            return b
        }
    }

    override fun listDirs(path: String): List<String> =
        disk.list(smb(path))
            .filter {
                val n = it.fileName
                n != "." && n != ".." && !n.startsWith(".") && !n.endsWith("$") &&
                    it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L &&
                    it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_HIDDEN.value == 0L
            }
            .map { it.fileName }
            .sortedWith(collator)

    override fun close() {
        runCatching { disk.close() }
        runCatching { session.close() }
        runCatching { conn.close() }
        runCatching { client.close() }
    }
}
