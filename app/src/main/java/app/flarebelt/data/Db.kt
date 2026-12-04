package app.flarebelt.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * Fuente de video (docs/ARQUITECTURA.md, "Modelo de datos").
 * - [kind] `local` (memoria de la tele), `usb` o `smb` (carpeta de Windows).
 * - [volume]: identificador estable del volumen (UUID del USB, "interna" para la memoria de la tele). Nunca la ruta de montaje.
 * - [root]: carpeta dentro del volumen o del recurso compartido.
 * - [host]: editable si cambia la IP de la PC, sin perder nada.
 */
@Entity(tableName = "sources")
data class SourceRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val name: String,
    val volume: String = "",
    val root: String = "",
    val host: String = "",
    val share: String = "",
    val user: String = "",
    val password: String = "",
    val connected: Boolean = false,
    val lastScan: Long = 0,
    val lastError: String = "",
)

/**
 * Archivo indexado. [addedAt] se conserva aunque se renombre o mueva (huella).
 * [missing]: la fuente responde pero el archivo no está. [keepMissing]: el usuario eligió dejarlo igual.
 */
@Entity(tableName = "files", indices = [Index("sourceId"), Index("fingerprint")])
data class FileRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: Long,
    val path: String,
    val size: Long,
    val fingerprint: String,
    val addedAt: Long,
    val lastSeen: Long,
    val missing: Boolean = false,
    val keepMissing: Boolean = false,
)

@Dao
interface LibDao {
    @Query("SELECT * FROM sources ORDER BY name COLLATE NOCASE")
    fun sources(): Flow<List<SourceRow>>

    @Query("SELECT * FROM sources")
    suspend fun sourcesNow(): List<SourceRow>

    @Query("SELECT * FROM sources WHERE id = :id")
    suspend fun source(id: Long): SourceRow?

    @Insert
    suspend fun insert(s: SourceRow): Long

    @Update
    suspend fun update(s: SourceRow)

    @Query("DELETE FROM sources WHERE id = :id")
    suspend fun deleteSource(id: Long)

    @Query("DELETE FROM files WHERE sourceId = :id")
    suspend fun deleteFilesOf(id: Long)

    @Query("SELECT * FROM files")
    fun files(): Flow<List<FileRow>>

    @Query("SELECT * FROM files WHERE sourceId = :id")
    suspend fun filesOf(id: Long): List<FileRow>

    @Query("SELECT MIN(addedAt) FROM files WHERE fingerprint = :fp")
    suspend fun firstAdded(fp: String): Long?

    @Insert
    suspend fun insertFiles(f: List<FileRow>)

    @Update
    suspend fun updateFiles(f: List<FileRow>)

    @Query("DELETE FROM files WHERE id IN (:ids)")
    suspend fun deleteFiles(ids: List<Long>)
}

@Database(entities = [SourceRow::class, FileRow::class], version = 1, exportSchema = false)
abstract class LibDb : RoomDatabase() {
    abstract fun dao(): LibDao

    companion object {
        const val NAME = "indice.db"
        @Volatile private var db: LibDb? = null
        fun get(ctx: Context): LibDb = db ?: synchronized(this) {
            db ?: Room.databaseBuilder(ctx.applicationContext, LibDb::class.java, NAME).build().also { db = it }
        }
    }
}
