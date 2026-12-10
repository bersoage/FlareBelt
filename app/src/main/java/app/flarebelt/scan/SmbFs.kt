package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.security.bc.BCSecurityProvider
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.rapid7.client.dcerpc.mssrvs.ServerService
import com.rapid7.client.dcerpc.transport.SMBTransportFactories
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.text.Collator
import java.util.EnumSet
import java.util.Locale
import java.util.concurrent.TimeUnit

private val collator get() = app.flarebelt.Lang.collator()

/**
 * Conexión con una PC Windows (SMB2/3, smbj). [user] vacío = sin usuario (anónimo o invitado).
 * Acepta "PC\usuario" o "DOMINIO\usuario". Si la PC no responde tira IOException al crearla.
 */
class SmbConn(host: String, user: String, password: String, timeoutSec: Long = 20) : Closeable {
    private val client = SMBClient(
        SmbConfig.builder()
            .withSecurityProvider(BCSecurityProvider())
            .withTimeout(timeoutSec, TimeUnit.SECONDS)
            .withSoTimeout(30, TimeUnit.SECONDS)
            .build(),
    )
    private val conn: Connection
    val session: Session
    private val disks = HashMap<String, DiskShare>()

    init {
        try {
            conn = client.connect(host.trim().trimStart('\\', '/'))
            session = login(conn, user.trim(), password)
        } catch (e: Exception) {
            runCatching { client.close() }
            throw if (e is IOException) e else IOException(e.message ?: e.javaClass.simpleName, e)
        }
    }

    private fun login(c: Connection, user: String, password: String): Session {
        if (user.isEmpty()) {
            return runCatching { c.authenticate(AuthenticationContext.anonymous()) }
                .getOrElse { c.authenticate(AuthenticationContext.guest()) }
        }
        val (domain, name) = if ('\\' in user) user.substringBefore('\\') to user.substringAfter('\\') else "" to user
        return c.authenticate(AuthenticationContext(name, password.toCharArray(), domain))
    }

    /** Todas las carpetas compartidas de la PC, sin las ocultas del sistema (C$, ADMIN$, IPC$…). */
    fun shares(): List<String> {
        val t = SMBTransportFactories.SRVSVC.getTransport(session)
        return ServerService(t).shares1
            .filter { (it.type and 0xFF) == 0 && !it.netName.endsWith("$") }
            .map { it.netName }
            .sortedWith(collator)
    }

    fun disk(share: String): DiskShare = disks.getOrPut(share.lowercase()) {
        session.connectShare(share.trim('\\', '/')) as? DiskShare ?: throw IOException(t(R.string.not_a_share, share))
    }

    override fun close() {
        disks.values.forEach { runCatching { it.close() } }
        runCatching { session.close() }
        runCatching { conn.close() }
        runCatching { client.close() }
    }
}

private fun FileIdBothDirectoryInformation.isDir() = fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L
private fun FileIdBothDirectoryInformation.isHidden() = fileAttributes and FileAttributes.FILE_ATTRIBUTE_HIDDEN.value != 0L
private fun FileIdBothDirectoryInformation.skip() = fileName == "." || fileName == ".." || fileName.startsWith(".") || isHidden()

private fun subDirs(disk: DiskShare, smbPath: String): List<String> =
    disk.list(smbPath).filter { !it.skip() && it.isDir() && !it.fileName.endsWith("$") }.map { it.fileName }.sortedWith(collator)

/** Una carpeta dentro de un recurso compartido: la fuente que se indexa. */
class SmbFs(host: String, private val share: String, private val root: String, user: String, password: String, timeoutSec: Long = 20) : SourceFs {
    private val c = SmbConn(host, user, password, timeoutSec)
    private val disk: DiskShare = try { c.disk(share) } catch (e: Exception) {
        c.close(); throw if (e is IOException) e else IOException(e.message, e)
    }

    private fun smb(path: String) = joinPath(root, path).replace('/', '\\')

    /** Beta 87: la más vieja entre creación y modificación (copiado de C a D, la de creación es la de la copia). */
    private fun com.hierynomus.msfscc.fileinformation.FileIdBothDirectoryInformation.downloaded(): Long =
        listOf(creationTime?.toEpochMillis() ?: 0L, lastWriteTime?.toEpochMillis() ?: 0L).filter { it > 0 }.minOrNull() ?: 0L

    override fun rootExists() = root.isBlank() || disk.folderExists(smb(""))

    override fun list(dir: String): Pair<List<String>, List<Listed>> {
        val dirs = ArrayList<String>()
        val files = ArrayList<Listed>()
        for (f in disk.list(smb(dir))) {
            if (f.skip()) continue
            val p = joinPath(dir, f.fileName)
            if (f.isDir()) { if (!f.fileName.endsWith("$")) dirs += p } else if (isVideo(f.fileName)) files += Listed(p, f.endOfFile, f.downloaded())
        }
        return dirs.sortedWith(collator) to files
    }

    override fun listAll(dir: String): Pair<List<String>, List<Listed>> {
        val dirs = ArrayList<String>()
        val files = ArrayList<Listed>()
        for (f in disk.list(smb(dir))) {
            if (f.skip()) continue
            val p = joinPath(dir, f.fileName)
            if (f.isDir()) { if (!f.fileName.endsWith("$")) dirs += p } else files += Listed(p, f.endOfFile, f.downloaded())
        }
        return dirs.sortedWith(collator) to files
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
                if (n <= 0) throw EOFException(t(R.string.file_too_short, path))
                done += n
            }
            return b
        }
    }

    /** Abre el archivo una sola vez y lee de a 1 MB desde [offset]. Cerrar el flujo cierra el archivo. */
    override fun open(path: String, offset: Long, size: Long): java.io.InputStream {
        val f = disk.openFile(
            smb(path), EnumSet.of(AccessMask.GENERIC_READ), null,
            SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
        )
        return object : java.io.InputStream() {
            private var pos = offset
            private val one = ByteArray(1)
            override fun read(): Int = if (read(one, 0, 1) <= 0) -1 else one[0].toInt() and 0xFF
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                if (pos >= size) return -1
                val n = f.read(b, pos, off, minOf(len.toLong(), 1L shl 20, size - pos).toInt())
                if (n <= 0) return -1
                pos += n
                return n
            }
            override fun close() = f.close()
        }
    }

    override fun listDirs(path: String): List<String> = subDirs(disk, smb(path))

    /** Pide permiso de borrar sin borrar nada: si la carpeta es de solo lectura, Windows lo niega. */
    override fun canDelete(path: String): Boolean = runCatching {
        disk.openFile(
            smb(path), EnumSet.of(AccessMask.DELETE), null,
            SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
        ).close()
        true
    }.getOrDefault(false)

    override fun delete(path: String) = disk.rm(smb(path))

    override fun write(path: String, data: ByteArray) {
        var dir = ""
        for (part in path.split('/').dropLast(1).filter { it.isNotEmpty() }) {
            dir = joinPath(dir, part)
            if (!disk.folderExists(smb(dir))) disk.mkdir(smb(dir))
        }
        disk.openFile(
            smb(path), EnumSet.of(AccessMask.GENERIC_WRITE), null,
            SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OVERWRITE_IF, null,
        ).use { f -> f.outputStream.use { it.write(data) } }
    }

    override fun close() = c.close()
}

/**
 * Para elegir qué indexar, como NOVA: el primer nivel son las carpetas compartidas de la PC
 * y de ahí para abajo sus subcarpetas. Ruta "Compartida/sub/sub".
 */
class SmbBrowser(host: String, user: String, password: String) : SourceFs {
    private val c = SmbConn(host, user, password)
    private val shareList: List<String> = try { c.shares() } catch (e: Exception) {
        c.close(); throw if (e is IOException) e else IOException(e.message, e)
    }

    override fun listDirs(path: String): List<String> {
        if (path.isEmpty()) return shareList
        val share = path.substringBefore('/')
        return subDirs(c.disk(share), path.substringAfter('/', "").replace('/', '\\'))
    }

    override fun rootExists() = true
    override fun list(dir: String): Pair<List<String>, List<Listed>> = emptyList<String>() to emptyList()
    override fun read(path: String, offset: Long, len: Int): ByteArray = throw UnsupportedOperationException()
    override fun close() = c.close()
}
