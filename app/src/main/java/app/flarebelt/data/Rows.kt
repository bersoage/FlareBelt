package app.flarebelt.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

// Filas del índice. Solo anotaciones de Room (así se prueban en JVM, sin Android).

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

/**
 * Qué es cada archivo, por huella (así sobrevive a renombres y movimientos).
 * - [kind]: `movie`, `episode` u `other` (video personal o algo que TMDb no reconoce).
 * - [tmdbId]: la peli o la serie. [season] y [episode] solo para capítulos.
 * - [manual]: lo corrigió el usuario (un escaneo nunca lo pisa).
 */
@Entity(tableName = "matches")
data class MatchRow(
    @PrimaryKey val fingerprint: String,
    val kind: String,
    val tmdbId: Long = 0,
    val season: Int = 0,
    val episode: Int = 0,
    val manual: Boolean = false,
    val triedAt: Long = 0,
)

/**
 * Peli o serie de TMDb. [key] = "m<id>" (peli) o "t<id>" (serie).
 * [addedAt]: cuándo entró a la biblioteca la primera versión. No cambia si se reemplaza por otra versión
 * (de 1080p a 4K): la peli no vuelve a aparecer como "recién agregada" (docs/REQUISITOS.md §13).
 * [releaseDate]: estreno mundial, `release_date` de TMDb ("aaaa-mm-dd"; en series, el primer capítulo).
 */
@Entity(tableName = "titles")
data class TitleRow(
    @PrimaryKey val key: String,
    val tmdbId: Long,
    val type: String,
    val title: String,
    val originalTitle: String = "",
    val overview: String = "",
    val releaseDate: String = "",
    val poster: String = "",
    val backdrop: String = "",
    val rating: Double = 0.0,
    val imdbId: String = "",
    val addedAt: Long = 0,
    val fetchedAt: Long = 0,
    /** Saga de TMDb (beta 35): -1 = todavía no se miró, 0 = no es de ninguna. */
    val collectionId: Long = -1,
    val collection: String = "",
)

/**
 * Escaneo a medias de una fuente (beta 12): para pausar, seguir donde quedó o sobrevivir a un corte.
 * - [passStart]: cuándo empezó esta pasada. Lo visto en esta pasada tiene `lastSeen >= passStart`.
 * - [queue]: carpetas que faltan recorrer, una por renglón ("" = la raíz).
 * - [paused]: la pausó el usuario (queda pausada hasta que toque "Seguir").
 * - [clean]: es un "Reindexar y limpiar".
 * - [skipped]: archivos que tardaron demasiado en leerse, uno por renglón (se reintentan en la próxima pasada).
 */
@Entity(tableName = "scan_state")
data class ScanStateRow(
    @PrimaryKey val sourceId: Long,
    val passStart: Long,
    val queue: String,
    val dirsDone: Int = 0,
    val videos: Int = 0,
    val paused: Boolean = false,
    val clean: Boolean = false,
    val skipped: String = "",
    val updatedAt: Long = 0,
)

/**
 * Lo visto y la posición para retomar (docs/REQUISITOS.md §10). Es de la peli o del capítulo, no del archivo:
 * vale para todas sus versiones.
 * - [key]: la peli (`m123`), el capítulo (`t456:1:2`, serie:temporada:capítulo) u otro video (`f` + huella).
 * - [position] y [duration] en milisegundos; [watched] = vista. [lastPlayed]: para "Seguir viendo".
 */
@Entity(tableName = "watch")
data class WatchRow(
    @PrimaryKey val key: String,
    val position: Long = 0,
    val duration: Long = 0,
    val watched: Boolean = false,
    val watchedAt: Long = 0,
    val lastPlayed: Long = 0,
) {
    /** Empezada: tiene posición guardada y no está vista. */
    val started get() = !watched && position > 0
    /**
     * Beta 126: vista y posición van por carriles separados. Se retoma desde [position] aunque esté vista
     * (un recap a medias), pero solo lo no visto cuenta como empezada.
     */
    val resumable get() = position > 0
    val percent get() = if (duration > 0) (position * 100 / duration).toInt().coerceIn(0, 100) else 0
}

/**
 * Análisis técnico de un archivo, por huella (docs/REQUISITOS.md §5). Se hace una vez.
 * [audio] y [subs]: una pista por renglón, campos separados por "|" (ver scan/Tech.kt).
 * [ok] = false: no se pudo leer ([error]); se reintenta si cambia [parser].
 */
@Entity(tableName = "tech")
data class TechRow(
    @PrimaryKey val fingerprint: String,
    val ok: Boolean,
    val error: String = "",
    val videoCodec: String = "",
    val width: Int = 0,
    val height: Int = 0,
    val bits: Int = 0,
    val fps: Double = 0.0,
    val hdr: String = "",
    val dvProfile: Int = 0,
    val dvCompat: Int = 0,
    val audio: String = "",
    val subs: String = "",
    val durationMs: Long = 0,
    val analyzedAt: Long = 0,
    val parser: Int = 1,
)

/**
 * Un capítulo según TMDb (beta 21): nombre, estreno ("aaaa-mm-dd"), imagen y argumento.
 * Sirve para ordenar las series por el estreno del capítulo más nuevo que hay en el disco.
 */
@Entity(tableName = "episode_info", primaryKeys = ["tmdbId", "season", "episode"])
data class EpisodeInfoRow(
    val tmdbId: Long,
    val season: Int,
    val episode: Int,
    val name: String = "",
    val airDate: String = "",
    val still: String = "",
    val overview: String = "",
)

/** Cuándo se pidió a TMDb el detalle de cada temporada (para no pedirlo de más). */
@Entity(tableName = "season_fetch", primaryKeys = ["tmdbId", "season"])
data class SeasonFetchRow(
    val tmdbId: Long,
    val season: Int,
    val fetchedAt: Long,
)

/**
 * "Quitar de la biblioteca" (beta 23): el archivo queda en el disco pero FlareBelt no lo muestra, ni aunque
 * se vuelva a escanear. Se deshace en Index → Excluidos. [name] es el nombre del archivo, para esa lista.
 */
@Entity(tableName = "excluded")
data class ExcludedRow(
    @PrimaryKey val fingerprint: String,
    val name: String = "",
    val excludedAt: Long = 0,
)
