package app.flarebelt.scan

import java.text.Collator
import java.util.Locale

/** Una saga (colección de TMDb) con al menos dos pelis en el disco (beta 35). Las pelis, en orden de estreno. */
data class Saga(val id: Long, val name: String, val movies: List<Movie>) {
    val key get() = "saga$id"
    /** Cuándo llegó al disco la peli más nueva de la saga (para la fila de Inicio). */
    val addedAt get() = movies.maxOf { it.addedAt }
    val watched get() = movies.count { it.watched }
}

private val sagaCollator = Collator.getInstance(Locale("es")).apply { strength = Collator.PRIMARY }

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

/** Las sagas con dos pelis o más en el disco, ordenadas por nombre. */
fun sagas(movies: List<Movie>): List<Saga> =
    movies.filter { it.collectionId > 0 }.groupBy { it.collectionId }
        .filter { it.value.size >= 2 }
        .map { (id, list) ->
            Saga(id, sagaName(list.firstOrNull { it.collection.isNotBlank() }?.collection.orEmpty()).ifBlank { list.first().title },
                list.sortedWith(compareBy<Movie>({ it.releaseDate.ifBlank { "9999" } }, { it.title })))
        }
        .sortedWith { a, b -> sagaCollator.compare(a.name, b.name) }
