package app.flarebelt.scan

import app.flarebelt.data.EpisodeInfoRow
import app.flarebelt.data.FileRow
import app.flarebelt.data.MatchRow
import app.flarebelt.data.SourceRow
import app.flarebelt.data.TitleRow
import app.flarebelt.data.WatchRow
import app.flarebelt.data.TechRow
import java.text.Collator
import java.util.Locale

/*
 * Lo que se muestra, armado a partir del índice (sin nada de Android: se prueba en JVM).
 * Tres grupos (docs/REQUISITOS.md §2b): Pelis, Series y Otros videos.
 * Varias versiones de una misma peli (misma ID de TMDb) son una sola peli; el mismo archivo en dos
 * fuentes (misma huella) es una sola versión (docs/REQUISITOS.md §13).
 */

/** Un archivo, aunque esté copiado en varias fuentes. */
data class Version(
    val fingerprint: String,
    val fileName: String,
    val path: String,
    val size: Long,
    val addedAt: Long,
    val sources: List<String>,
    val available: Boolean,
    /** "4K", "1080p"…: del análisis técnico si ya está; si no, del nombre del archivo. */
    val quality: String,
    /** Ruta completa de cada copia (`//PC/compartida/…/archivo` o `/storage/…/archivo`), la local primero. */
    val locations: List<String> = emptyList(),
    /** Análisis técnico (null = todavía no se analizó o no se pudo). */
    val tech: Tech? = null,
)

data class Movie(
    val key: String,
    val tmdbId: Long,
    val title: String,
    val original: String,
    val overview: String,
    val releaseDate: String,
    val poster: String,
    val rating: Double,
    val addedAt: Long,
    /** La mejor primero (4K antes que 1080p; disponibles antes que desconectadas). */
    val versions: List<Version>,
    /** Alguna versión la corrigió el usuario (docs/REQUISITOS.md: corrección manual). */
    val manual: Boolean = false,
    /** Imagen de fondo de TMDb (ruta, sin el tamaño). */
    val backdrop: String = "",
    /** Visto y posición (null = nunca se reprodujo). */
    val watch: WatchRow? = null,
    /** Saga de TMDb (beta 35): 0 = ninguna. */
    val collectionId: Long = 0,
    val collection: String = "",
) {
    val year get() = releaseDate.take(4)
    val available get() = versions.any { it.available }
    val watched get() = watch?.watched == true
    val started get() = watch?.started == true
}

data class Episode(
    val season: Int, val number: Int, val versions: List<Version>, val key: String = "", val watch: WatchRow? = null,
    /** De TMDb (beta 21): nombre, estreno ("aaaa-mm-dd"), imagen y argumento. Vacíos si todavía no se buscaron. */
    val name: String = "", val airDate: String = "", val still: String = "", val overview: String = "",
) {
    val watched get() = watch?.watched == true
    val started get() = watch?.started == true
}

fun episodeKey(showKey: String, season: Int, episode: Int) = "$showKey:$season:$episode"
fun otherKey(fingerprint: String) = "f$fingerprint"

data class Show(
    val key: String,
    val tmdbId: Long,
    val title: String,
    val original: String,
    val overview: String,
    val firstAired: String,
    val poster: String,
    val rating: Double,
    /** Cuándo llegó el último capítulo (para "Recién agregadas"). */
    val addedAt: Long,
    val episodes: List<Episode>,
    val manual: Boolean = false,
    val backdrop: String = "",
    /** Beta 26: todo lo emitido hasta hoy (disco + TMDb, sin especiales) está visto. */
    val upToDate: Boolean = false,
) {
    val year get() = firstAired.take(4)
    val watchedCount get() = episodes.count { it.watched }
    /** Todos los capítulos del disco vistos. */
    val watched get() = episodes.isNotEmpty() && episodes.all { it.watched }
    /** Alguno empezado o vistos algunos pero no todos. */
    val started get() = !watched && episodes.any { it.started || it.watched }
    /** Última vez que se vio algo (para "Seguir viendo"). */
    val lastPlayed get() = episodes.maxOfOrNull { it.watch?.lastPlayed ?: 0 } ?: 0
    val fingerprints get() = episodes.flatMap { e -> e.versions.map { it.fingerprint } }
    val seasons get() = episodes.map { it.season }.distinct().sorted()
    /** El capítulo del disco que se estrenó último (beta 21); null si TMDb no tiene fechas. */
    val latest get() = episodes.filter { it.airDate.isNotBlank() }.maxByOrNull { it.airDate }
    /** Estreno para ordenar: el del capítulo más nuevo que hay en el disco; si no se sabe, el de la serie. */
    val lastAired get() = latest?.airDate ?: firstAired
}

/** Video personal o algo que TMDb no reconoció (o que todavía no se buscó: [pending]). */
data class OtherVideo(val version: Version, val folder: String, val pending: Boolean, val manual: Boolean = false, val watch: WatchRow? = null)

data class Lib(
    val movies: List<Movie> = emptyList(),
    val shows: List<Show> = emptyList(),
    val others: List<OtherVideo> = emptyList(),
) {
    val pending get() = others.count { it.pending }
    val episodeCount get() = shows.sumOf { it.episodes.size }
}

private val collator = Collator.getInstance(Locale("es")).apply { strength = Collator.PRIMARY }

private val Q4K = Regex("""(?i)(?<![a-z0-9])(2160p|4k|uhd)(?![a-z0-9])""")
private val Q1080 = Regex("""(?i)(?<![0-9])1080[pi]?(?![0-9])""")
private val Q720 = Regex("""(?i)(?<![0-9])720p?(?![0-9])""")
private val Q480 = Regex("""(?i)(?<![0-9])(480|576)[pi]?(?![0-9])""")

fun qualityOf(name: String): String = when {
    Q4K.containsMatchIn(name) -> "4K"
    Q1080.containsMatchIn(name) -> "1080p"
    Q720.containsMatchIn(name) -> "720p"
    Q480.containsMatchIn(name) -> "SD"
    else -> ""
}

private fun qualityRank(q: String) = when (q) { "4K" -> 4; "1080p" -> 3; "720p" -> 2; "SD" -> 1; else -> 0 }

/** Dolby Vision antes que HDR10 y que SDR (docs/REQUISITOS.md §13). */
private fun hdrRank(v: Version) = v.tech?.video?.let { when { it.dvProfile > 0 -> 3; it.hdr == "HDR10" -> 2; it.hdr == "HLG" -> 1; else -> 0 } } ?: 0

/** Orden de versiones: disponibles primero, después la de más calidad (y DV > HDR10 > SDR), después la más pesada. */
private val versionOrder = compareByDescending<Version> { it.available }.thenByDescending { qualityRank(it.quality) }
    .thenByDescending { hdrRank(it) }.thenByDescending { it.size }

/**
 * [base] da la carpeta raíz completa de cada fuente (la arma la app: nombre de la PC o ruta real del volumen).
 * Si devuelve vacío, se usa el nombre de la fuente.
 */
fun buildLib(
    sources: List<SourceRow>,
    files: List<FileRow>,
    matches: List<MatchRow>,
    titles: List<TitleRow>,
    watches: List<WatchRow> = emptyList(),
    techs: List<TechRow> = emptyList(),
    episodeInfos: List<EpisodeInfoRow> = emptyList(),
    /** Huellas quitadas de la biblioteca (beta 23): no se muestran. */
    excluded: Set<String> = emptySet(),
    /** Hoy ("aaaa-mm-dd"), para saber qué capítulos ya se emitieron. */
    today: String = java.time.LocalDate.now().toString(),
    base: (SourceRow) -> String = { "" },
): Lib {
    val epInfo = episodeInfos.associateBy { Triple(it.tmdbId, it.season, it.episode) }
    val infosOf = episodeInfos.groupBy { it.tmdbId }
    val techOf = techs.associateBy { it.fingerprint }
    val seen = watches.associateBy { it.key }
    val src = sources.associateBy { it.id }
    val match = matches.associateBy { it.fingerprint }
    val title = titles.associateBy { it.key }

    val versions = files.filter { it.sourceId in src && it.fingerprint !in excluded }.groupBy { it.fingerprint }.map { (fp, copies) ->
        val ok = copies.filter { !it.missing && src[it.sourceId]?.connected == true }
        // Si está en la memoria de la tele y en la PC, se usa la local.
        val main = ok.minByOrNull { if (src[it.sourceId]?.kind == "smb") 1 else 0 } ?: copies.first()
        val name = main.path.substringAfterLast('/')
        val tech = techOf[fp]?.toTech()
        Version(
            fingerprint = fp,
            fileName = name,
            path = main.path,
            size = main.size,
            addedAt = copies.minOf { it.addedAt },
            sources = copies.sortedBy { if (src[it.sourceId]?.kind == "smb") 1 else 0 }.mapNotNull { src[it.sourceId]?.name }.distinct(),
            available = ok.isNotEmpty(),
            quality = tech?.video?.let { resolutionLabel(it.width, it.height) }?.ifEmpty { null } ?: qualityOf(main.path),
            tech = tech,
            locations = copies.sortedBy { if (src[it.sourceId]?.kind == "smb") 1 else 0 }.mapNotNull { c ->
                val s = src[c.sourceId] ?: return@mapNotNull null
                val b = base(s).ifBlank { s.name }.trimEnd('/', '\\')
                "$b/${c.path.trimStart('/')}"
            }.distinct(),
        )
    }

    val movieFiles = HashMap<String, MutableList<Version>>()
    val episodeFiles = HashMap<String, MutableList<Pair<MatchRow, Version>>>()
    val others = ArrayList<OtherVideo>()
    for (v in versions) {
        val m = match[v.fingerprint]
        when {
            m?.kind == "movie" && title["m${m.tmdbId}"] != null -> movieFiles.getOrPut("m${m.tmdbId}") { ArrayList() } += v
            m?.kind == "episode" && title["t${m.tmdbId}"] != null -> episodeFiles.getOrPut("t${m.tmdbId}") { ArrayList() } += m to v
            else -> others += OtherVideo(v, v.path.substringBeforeLast('/', ""), pending = m == null, manual = m?.manual == true, watch = seen[otherKey(v.fingerprint)])
        }
    }

    val movies = movieFiles.map { (key, vs) ->
        val t = title.getValue(key)
        Movie(
            key, t.tmdbId, t.title, t.originalTitle, t.overview, t.releaseDate, t.poster, t.rating,
            addedAt = minOf(t.addedAt.takeIf { it > 0 } ?: Long.MAX_VALUE, vs.minOf { it.addedAt }),
            versions = vs.sortedWith(versionOrder),
            manual = vs.any { match[it.fingerprint]?.manual == true },
            backdrop = t.backdrop,
            watch = seen[key],
            collectionId = t.collectionId.coerceAtLeast(0),
            collection = t.collection,
        )
    }
        // Por fecha de estreno exacta, la más nueva primero (docs/REQUISITOS.md §4: siempre la mundial).
        .sortedWith(compareByDescending<Movie> { it.releaseDate }.thenComparator { a, b -> collator.compare(a.title, b.title) })

    val shows = episodeFiles.map { (key, eps) ->
        val t = title.getValue(key)
        val episodes = eps.groupBy { (m, _) -> m.season to m.episode }
            .map { (se, list) ->
                val k = episodeKey(key, se.first, se.second)
                val info = epInfo[Triple(t.tmdbId, se.first, se.second)]
                Episode(
                    se.first, se.second, list.map { it.second }.sortedWith(versionOrder), k, seen[k],
                    info?.name.orEmpty(), info?.airDate.orEmpty(), info?.still.orEmpty(), info?.overview.orEmpty(),
                )
            }
            .sortedWith(compareBy({ it.season }, { it.number }))
        Show(
            key, t.tmdbId, t.title, t.originalTitle, t.overview, t.releaseDate, t.poster, t.rating,
            addedAt = eps.maxOf { it.second.addedAt },
            episodes = episodes,
            manual = eps.any { it.first.manual },
            backdrop = t.backdrop,
            upToDate = upToDate(key, knownEpisodes(episodes.map { it.season to it.number }, infosOf[t.tmdbId].orEmpty(), today), seen),
        )
    }.sortedWith { a, b -> collator.compare(a.title, b.title) }

    // Otros videos: por carpeta y, adentro, el más nuevo primero.
    val sortedOthers = others.sortedWith(
        Comparator<OtherVideo> { a, b -> collator.compare(a.folder, b.folder) }.thenByDescending { it.version.addedAt },
    )
    return Lib(movies, shows, sortedOthers)
}

fun cleanTitle(fileName: String): String =
    fileName.substringBeforeLast('.').replace(Regex("[._]+"), " ").replace(Regex("\\s+"), " ").trim()

fun humanSize(b: Long): String = when {
    b >= 1L shl 30 -> "%.1f GB".format(Locale("es"), b / (1L shl 30).toDouble())
    b >= 1L shl 20 -> "%.0f MB".format(Locale("es"), b / (1L shl 20).toDouble())
    else -> "${b / 1024} KB"
}
