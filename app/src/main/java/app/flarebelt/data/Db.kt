package app.flarebelt.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    /** PC a la que pertenece (solo carpetas de Windows). Host, usuario y contraseña se copian de la PC. */
    @ColumnInfo(defaultValue = "0") val pcId: Long = 0,
)

/** PC con Windows ya agregada: sus datos valen para todas sus carpetas. */
@Entity(tableName = "pcs")
data class PcRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val host: String,
    val user: String = "",
    val password: String = "",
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

    @Query("SELECT * FROM pcs ORDER BY name COLLATE NOCASE")
    fun pcs(): Flow<List<PcRow>>

    @Insert
    suspend fun insertPc(p: PcRow): Long

    @Update
    suspend fun updatePc(p: PcRow)

    @Query("DELETE FROM pcs WHERE id = :id")
    suspend fun deletePc(id: Long)

    @Query("SELECT * FROM sources WHERE pcId = :pcId")
    suspend fun sourcesOfPc(pcId: Long): List<SourceRow>
}

@Database(entities = [SourceRow::class, FileRow::class, PcRow::class], version = 2, exportSchema = false)
abstract class LibDb : RoomDatabase() {
    abstract fun dao(): LibDao

    companion object {
        const val NAME = "indice.db"

        /** Beta 7: las PCs se guardan aparte. Las carpetas de Windows que ya había se agrupan por PC, sin perder nada. */
        private val V1_V2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sources ADD COLUMN pcId INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS pcs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "name TEXT NOT NULL, host TEXT NOT NULL, `user` TEXT NOT NULL, password TEXT NOT NULL)",
                )
                db.execSQL(
                    "INSERT INTO pcs (name, host, `user`, password) " +
                        "SELECT DISTINCT host, host, `user`, password FROM sources WHERE kind = 'smb'",
                )
                db.execSQL(
                    "UPDATE sources SET pcId = (SELECT p.id FROM pcs p WHERE p.host = sources.host " +
                        "AND p.`user` = sources.`user` AND p.password = sources.password) WHERE kind = 'smb'",
                )
            }
        }
        @Volatile private var db: LibDb? = null
        fun get(ctx: Context): LibDb = db ?: synchronized(this) {
            db ?: Room.databaseBuilder(ctx.applicationContext, LibDb::class.java, NAME).addMigrations(V1_V2).build().also { db = it }
        }
    }
}
