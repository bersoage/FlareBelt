package app.flarebelt.scan

import java.text.Collator
import java.util.Locale

/*
 * Orden y filtro de Pelis y Series (docs/REQUISITOS.md §6). Todo en las dos direcciones.
 * Filtro del "ojito": Todas, No vistas, Empezadas (beta 16, con la reproducción).
 */

enum class WatchFilter(val label: String) { TODAS("Todas"), NO_VISTAS("No vistas"), EMPEZADAS("Empezadas") }

/** Beta 55: subtítulos en el idioma de la tele (Android). */
enum class SubFilter(val label: String) { TODAS("todas"), CON("con"), SIN("sin") }

/**
 * ¿Esta versión tiene subtítulos (no forzados) en el idioma [lang]? Cuentan los de adentro del archivo y los
 * externos ([ext], códigos de idioma). null = todavía no se sabe (sin analizar o sin mirar la carpeta).
 */
fun Version.subsIn(lang: String, ext: Set<String>?): Boolean? {
    val want = langBase(lang)
    if (want.isEmpty()) return null
    val inside = tech?.subs?.any { !it.forced && langBase(it.lang) == want }
    val outside = ext?.any { langBase(it) == want }
    return when {
        inside == true || outside == true -> true
        inside == null || outside == null -> null
        else -> false
    }
}

private fun anyVersion(vs: List<Version>, lang: String, ext: (String) -> Set<String>?): Boolean? {
    val r = vs.map { it.subsIn(lang, ext(it.fingerprint)) }
    return when { r.any { it == true } -> true; r.isNotEmpty() && r.all { it == false } -> false; else -> null }
}

/** Una peli tiene subtítulos si alguna versión los tiene. */
fun Movie.subsIn(lang: String, ext: (String) -> Set<String>?): Boolean? = anyVersion(versions, lang, ext)

/** Una serie: «con» si todos sus capítulos del disco los tienen; «sin» si a alguno le faltan. */
fun Show.subsIn(lang: String, ext: (String) -> Set<String>?): Boolean? {
    val r = episodes.map { anyVersion(it.versions, lang, ext) }
    return when { r.any { it == false } -> false; r.isNotEmpty() && r.all { it == true } -> true; else -> null }
}

fun SubFilter.keeps(v: Boolean?) = when (this) { SubFilter.TODAS -> true; SubFilter.CON -> v == true; SubFilter.SIN -> v == false }

/** Beta 66: calidad, HDR y formato. Cada botón pasa por sus opciones con cada OK. */
enum class QualityFilter(val label: String) { TODAS("Todas"), K4("4K"), FHD("1080p"), HD("720p") }
enum class HdrFilter(val label: String) { TODOS("Todos"), HDR("HDR"), HDR10("HDR10"), HDR10P("HDR10+"), DV("Dolby Vision") }
enum class FormatFilter(val label: String) { TODOS("Todos"), MKV("MKV"), MP4("MP4") }

/** ¿Esta versión cumple los tres a la vez? «HDR10» es HDR10 a secas: lo que tiene HDR10+ va en «HDR10+». */
fun Version.keeps(q: QualityFilter, h: HdrFilter, f: FormatFilter): Boolean {
    if (q != QualityFilter.TODAS && quality != q.label) return false
    val v = tech?.video
    val hdr = v?.hdr.orEmpty()
    val dv = (v?.dvProfile ?: 0) > 0
    val okHdr = when (h) {
        HdrFilter.TODOS -> true
        HdrFilter.HDR -> hdr.isNotEmpty() || dv
        HdrFilter.HDR10 -> hdr == "HDR10"
        HdrFilter.HDR10P -> hdr == "HDR10+"
        HdrFilter.DV -> dv
    }
    if (!okHdr) return false
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when (f) { FormatFilter.TODOS -> true; FormatFilter.MKV -> ext == "mkv"; FormatFilter.MP4 -> ext == "mp4" || ext == "m4v" }
}

/** Una peli entra si alguna versión cumple; una serie, si algún capítulo tiene una versión que cumple. */
fun Movie.keeps(q: QualityFilter, h: HdrFilter, f: FormatFilter) = versions.any { it.keeps(q, h, f) }
fun Show.keeps(q: QualityFilter, h: HdrFilter, f: FormatFilter) = episodes.any { e -> e.versions.any { it.keeps(q, h, f) } }

enum class MovieSort(val label: String) { ESTRENO("Estreno"), NOMBRE("Nombre"), AGREGADA("Agregada"), PUNTAJE("Puntaje"), TAMANO("Tamaño") }

enum class ShowSort(val label: String) { NOMBRE("Nombre"), ESTRENO("Estreno"), AGREGADA("Último en el disco"), PUNTAJE("Puntaje") }

private val names = Collator.getInstance(Locale("es")).apply { strength = Collator.PRIMARY }

val Movie.is4K get() = versions.any { it.quality == "4K" }
val Show.is4K get() = episodes.any { e -> e.versions.any { it.quality == "4K" } }
val Movie.isDV get() = versions.any { (it.tech?.video?.dvProfile ?: 0) > 0 }
val Show.isDV get() = episodes.any { e -> e.versions.any { (it.tech?.video?.dvProfile ?: 0) > 0 } }
val Movie.spanishAudio get() = versions.any { it.tech?.hasSpanishAudio() == true }
val Show.spanishAudio get() = episodes.any { e -> e.versions.any { it.tech?.hasSpanishAudio() == true } }

/** Sin fecha o sin puntaje van siempre al final, en cualquier dirección. */
fun sortMovies(list: List<Movie>, by: MovieSort, asc: Boolean, only4K: Boolean = false, filter: WatchFilter = WatchFilter.TODAS): List<Movie> {
    val l = list.filter { (!only4K || it.is4K) && filter.keeps(it.watched, it.started) }
    val byName = Comparator<Movie> { a, b -> names.compare(a.title, b.title) }
    return when (by) {
        MovieSort.NOMBRE -> l.sortedWith(if (asc) byName else byName.reversed())
        MovieSort.ESTRENO -> l.sortedWith(lastIfEmpty({ it.releaseDate.ifBlank { null } }, asc, byName))
        MovieSort.AGREGADA -> l.sortedWith(lastIfEmpty({ it.addedAt }, asc, byName))
        MovieSort.PUNTAJE -> l.sortedWith(lastIfEmpty({ it.rating.takeIf { r -> r > 0 } }, asc, byName))
        MovieSort.TAMANO -> l.sortedWith(lastIfEmpty({ it.versions.maxOfOrNull { v -> v.size } }, asc, byName))
    }
}

fun sortShows(list: List<Show>, by: ShowSort, asc: Boolean, only4K: Boolean = false, filter: WatchFilter = WatchFilter.TODAS): List<Show> {
    val l = list.filter { (!only4K || it.is4K) && filter.keeps(it.watched, it.started) }
    val byName = Comparator<Show> { a, b -> names.compare(a.title, b.title) }
    return when (by) {
        ShowSort.NOMBRE -> l.sortedWith(if (asc) byName else byName.reversed())
        // Por el capítulo más nuevo del disco (beta 21): una serie de 2024 con un capítulo de ayer va arriba.
        ShowSort.ESTRENO -> l.sortedWith(lastIfEmpty({ it.lastAired.ifBlank { null } }, asc, byName))
        ShowSort.AGREGADA -> l.sortedWith(lastIfEmpty({ it.addedAt }, asc, byName))
        ShowSort.PUNTAJE -> l.sortedWith(lastIfEmpty({ it.rating.takeIf { r -> r > 0 } }, asc, byName))
    }
}

/** Ordena por [key] (nulos al final) y, si empatan, por nombre. */
private fun <T, K : Comparable<K>> lastIfEmpty(key: (T) -> K?, asc: Boolean, then: Comparator<T>): Comparator<T> =
    Comparator<T> { a, b ->
        val x = key(a); val y = key(b)
        when {
            x == null && y == null -> 0
            x == null -> 1
            y == null -> -1
            else -> if (asc) x.compareTo(y) else y.compareTo(x)
        }
    }.then(then)

private fun WatchFilter.keeps(watched: Boolean, started: Boolean) = when (this) {
    WatchFilter.TODAS -> true
    WatchFilter.NO_VISTAS -> !watched
    WatchFilter.EMPEZADAS -> started
}
