package app.flarebelt.data

import android.content.Context
import androidx.room.Dao
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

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
    @Query("SELECT * FROM matches")
    fun matches(): Flow<List<MatchRow>>

    @Query("SELECT * FROM matches")
    suspend fun matchesNow(): List<MatchRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMatches(m: List<MatchRow>)

    /** "Volver a buscar": olvida lo no reconocido (nunca lo corregido a mano). */
    @Query("DELETE FROM matches WHERE kind = 'other' AND manual = 0")
    suspend fun forgetOthers()

    @Query("DELETE FROM matches WHERE fingerprint IN (:fps)")
    suspend fun deleteMatches(fps: List<String>)

    @Query("SELECT * FROM matches WHERE fingerprint = :fp")
    suspend fun match(fp: String): MatchRow?

    @Query("SELECT * FROM titles")
    fun titles(): Flow<List<TitleRow>>

    @Query("SELECT * FROM titles")
    suspend fun titlesNow(): List<TitleRow>

    @Query("SELECT * FROM titles WHERE `key` = :key")
    suspend fun title(key: String): TitleRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTitle(t: TitleRow)

    @Query("SELECT * FROM files")
    suspend fun filesNow(): List<FileRow>

    @Query("SELECT * FROM scan_state")
    suspend fun scanStates(): List<ScanStateRow>

    @Query("SELECT * FROM scan_state WHERE sourceId = :id")
    suspend fun scanState(id: Long): ScanStateRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveScanState(s: ScanStateRow)

    @Query("DELETE FROM scan_state WHERE sourceId = :id")
    suspend fun deleteScanState(id: Long)

    /** Huellas sin identificar todavía (para TMDb). */
    @Query("SELECT DISTINCT fingerprint FROM files WHERE fingerprint NOT IN (SELECT fingerprint FROM matches)")
    suspend fun unmatched(): List<String>

    @Query("SELECT * FROM files WHERE fingerprint = :fp")
    suspend fun filesWith(fp: String): List<FileRow>

    @Query("SELECT * FROM files WHERE id = :id")
    suspend fun file(id: Long): FileRow?

    // Visto y posición (beta 16)
    @Query("SELECT * FROM watch")
    fun watches(): Flow<List<WatchRow>>

    @Query("SELECT * FROM watch")
    suspend fun watchesNow(): List<WatchRow>

    @Query("SELECT * FROM watch WHERE `key` = :key")
    suspend fun watch(key: String): WatchRow?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putWatch(w: WatchRow)

    @Query("DELETE FROM watch WHERE `key` = :key")
    suspend fun deleteWatch(key: String)

    /** Marcar en bloque (beta 26): todo junto. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putWatches(w: List<WatchRow>)

    /** Lo visto de una serie ("t123:" → sus capítulos). */
    @Query("SELECT * FROM watch WHERE `key` LIKE :prefix || '%'")
    suspend fun watchesStarting(prefix: String): List<WatchRow>

    // Análisis técnico (beta 18)
    @Query("SELECT * FROM tech")
    fun techs(): Flow<List<TechRow>>

    /** Huellas sin analizar, o analizadas con un lector más viejo (se vuelven a leer solas). */
    @Query("SELECT DISTINCT fingerprint FROM files WHERE missing = 0 AND fingerprint NOT IN (SELECT fingerprint FROM tech WHERE parser >= :parser)")
    suspend fun unanalyzed(parser: Int): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTech(t: TechRow)

    @Query("DELETE FROM tech")
    suspend fun forgetTech()

    // Capítulos según TMDb (beta 21)
    @Query("SELECT * FROM episode_info")
    fun episodeInfos(): Flow<List<EpisodeInfoRow>>

    @Query("SELECT * FROM episode_info WHERE tmdbId = :id AND season = :season")
    suspend fun episodeInfosOf(id: Long, season: Int): List<EpisodeInfoRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putEpisodeInfos(e: List<EpisodeInfoRow>)

    @Query("SELECT * FROM season_fetch")
    suspend fun seasonFetches(): List<SeasonFetchRow>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSeasonFetch(s: SeasonFetchRow)

    /** Cambió el idioma (2026-12-10): todas las temporadas se vuelven a pedir. */
    @Query("DELETE FROM season_fetch")
    suspend fun clearSeasonFetches()

    // Quitados de la biblioteca (beta 23)
    @Query("SELECT * FROM excluded ORDER BY excludedAt DESC")
    fun excluded(): Flow<List<ExcludedRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putExcluded(e: List<ExcludedRow>)

    @Query("DELETE FROM excluded WHERE fingerprint = :fp")
    suspend fun deleteExcluded(fp: String)
}

@Database(entities = [SourceRow::class, FileRow::class, PcRow::class, MatchRow::class, TitleRow::class, ScanStateRow::class, WatchRow::class, TechRow::class, EpisodeInfoRow::class, SeasonFetchRow::class, ExcludedRow::class], version = 9, exportSchema = false)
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
        /** Beta 11: lo que reconoce TMDb (por huella) y las pelis y series. No toca lo que ya había. */
        private val V2_V3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `matches` (`fingerprint` TEXT NOT NULL, `kind` TEXT NOT NULL, " +
                        "`tmdbId` INTEGER NOT NULL, `season` INTEGER NOT NULL, `episode` INTEGER NOT NULL, " +
                        "`manual` INTEGER NOT NULL, `triedAt` INTEGER NOT NULL, PRIMARY KEY(`fingerprint`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `titles` (`key` TEXT NOT NULL, `tmdbId` INTEGER NOT NULL, `type` TEXT NOT NULL, " +
                        "`title` TEXT NOT NULL, `originalTitle` TEXT NOT NULL, `overview` TEXT NOT NULL, `releaseDate` TEXT NOT NULL, " +
                        "`poster` TEXT NOT NULL, `backdrop` TEXT NOT NULL, `rating` REAL NOT NULL, `imdbId` TEXT NOT NULL, " +
                        "`addedAt` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`key`))",
                )
            }
        }
        /** Beta 12: escaneo pausable (se guarda qué carpetas faltan). */
        private val V3_V4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `scan_state` (`sourceId` INTEGER NOT NULL, `passStart` INTEGER NOT NULL, " +
                        "`queue` TEXT NOT NULL, `dirsDone` INTEGER NOT NULL, `videos` INTEGER NOT NULL, `paused` INTEGER NOT NULL, " +
                        "`clean` INTEGER NOT NULL, `skipped` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`sourceId`))",
                )
            }
        }
        /** Beta 16: lo visto y la posición para retomar. */
        private val V4_V5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `watch` (`key` TEXT NOT NULL, `position` INTEGER NOT NULL, `duration` INTEGER NOT NULL, " +
                        "`watched` INTEGER NOT NULL, `watchedAt` INTEGER NOT NULL, `lastPlayed` INTEGER NOT NULL, PRIMARY KEY(`key`))",
                )
            }
        }
        /** Beta 18: análisis técnico de cada archivo. */
        private val V5_V6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `tech` (`fingerprint` TEXT NOT NULL, `ok` INTEGER NOT NULL, `error` TEXT NOT NULL, " +
                        "`videoCodec` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `bits` INTEGER NOT NULL, " +
                        "`fps` REAL NOT NULL, `hdr` TEXT NOT NULL, `dvProfile` INTEGER NOT NULL, `dvCompat` INTEGER NOT NULL, " +
                        "`audio` TEXT NOT NULL, `subs` TEXT NOT NULL, `durationMs` INTEGER NOT NULL, `analyzedAt` INTEGER NOT NULL, " +
                        "`parser` INTEGER NOT NULL, PRIMARY KEY(`fingerprint`))",
                )
            }
        }
        /** Beta 21: nombre, estreno e imagen de cada capítulo (TMDb). */
        private val V6_V7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `episode_info` (`tmdbId` INTEGER NOT NULL, `season` INTEGER NOT NULL, `episode` INTEGER NOT NULL, " +
                        "`name` TEXT NOT NULL, `airDate` TEXT NOT NULL, `still` TEXT NOT NULL, `overview` TEXT NOT NULL, " +
                        "PRIMARY KEY(`tmdbId`, `season`, `episode`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `season_fetch` (`tmdbId` INTEGER NOT NULL, `season` INTEGER NOT NULL, " +
                        "`fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`tmdbId`, `season`))",
                )
            }
        }
        /** Beta 23: lo que se quitó de la biblioteca sin borrar el archivo. */
        private val V7_V8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `excluded` (`fingerprint` TEXT NOT NULL, `name` TEXT NOT NULL, " +
                        "`excludedAt` INTEGER NOT NULL, PRIMARY KEY(`fingerprint`))",
                )
            }
        }
        /** Beta 35: sagas. Las pelis que ya estaban quedan "sin mirar" (-1) y se completan solas en segundo plano. */
        private val V8_V9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE titles ADD COLUMN collectionId INTEGER NOT NULL DEFAULT -1")
                db.execSQL("ALTER TABLE titles ADD COLUMN collection TEXT NOT NULL DEFAULT ''")
            }
        }
        @Volatile private var db: LibDb? = null
        fun get(ctx: Context): LibDb = db ?: synchronized(this) {
            db ?: Room.databaseBuilder(ctx.applicationContext, LibDb::class.java, NAME).addMigrations(V1_V2, V2_V3, V3_V4, V4_V5, V5_V6, V6_V7, V7_V8, V8_V9).build().also { db = it }
        }
    }
}
