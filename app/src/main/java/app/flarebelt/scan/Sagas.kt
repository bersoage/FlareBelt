package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t

import java.text.Collator
import java.util.Locale

/** Una saga (colección de TMDb) con al menos dos pelis en el disco (beta 35). Las pelis, en orden de estreno. */
data class Saga(val id: Long, val name: String, val movies: List<Movie>) {
    val key get() = "saga$id"
    /** Cuándo llegó al disco la peli más nueva de la saga (para la fila de Inicio). */
    val addedAt get() = movies.maxOf { it.addedAt }
    val watched get() = movies.count { it.watched }
}

private val sagaCollator get() = app.flarebelt.Lang.collator()

/** "John Wick - Colección" → "John Wick"; "Colección Harry Potter" → "Harry Potter"; "Iron Man Collection" → "Iron Man". */
fun sagaName(raw: String): String {
    var s = raw.trim()
    for (suffix in listOf(" - Colección", " (Colección)", ": Colección", " Colección", " - Collection", " Collection")) {
        if (s.endsWith(suffix, ignoreCase = true)) s = s.dropLast(suffix.length).trim()
    }
    for (prefix in listOf("Colección de ", "Colección ", "Saga de ", "Saga ")) {
        if (s.startsWith(prefix, ignoreCase = true)) s = s.drop(prefix.length).trim()
    }
    return s.ifBlank { raw.trim() }
}

/**
 * Universos (beta 45): más grandes que una colección de TMDb, por palabra clave. Id negativo para no chocar con las
 * colecciones. Palabras clave verificadas en themoviedb.org (dic 2026): MCU 180547, DCEU 229266, DCU 312528.
 */
data class Universe(val id: Long, val name: String, val keywords: List<Long>)

val UNIVERSES = listOf(
    Universe(-1, t(R.string.marvel_universe), listOf(180547)),
    Universe(-2, t(R.string.dc_universe), listOf(229266, 312528)),
)

/**
 * Las sagas con dos pelis o más en el disco: primero los universos ([universes]: id → pelis de TMDb que lo forman),
 * después las colecciones, por nombre.
 */
fun sagas(movies: List<Movie>, universes: Map<Long, Set<Long>> = emptyMap()): List<Saga> =
    UNIVERSES.mapNotNull { u ->
        val ids = universes[u.id] ?: return@mapNotNull null
        val list = movies.filter { it.tmdbId in ids }
        if (list.size < 2) null
        else Saga(u.id, u.name, list.sortedWith(compareBy<Movie>({ it.releaseDate.ifBlank { "9999" } }, { it.title })))
    } + movies.filter { it.collectionId > 0 }.groupBy { it.collectionId }
        .filter { it.value.size >= 2 }
        .map { (id, list) ->
            Saga(id, sagaName(list.firstOrNull { it.collection.isNotBlank() }?.collection.orEmpty()).ifBlank { list.first().title },
                list.sortedWith(compareBy<Movie>({ it.releaseDate.ifBlank { "9999" } }, { it.title })))
        }
        .sortedWith { a, b -> sagaCollator.compare(a.name, b.name) }
