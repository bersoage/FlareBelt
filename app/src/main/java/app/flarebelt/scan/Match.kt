package app.flarebelt.scan

/** Un resultado de búsqueda de TMDb, sin nada de Android (se prueba en JVM). */
data class Candidate(val title: String, val original: String, val date: String)

/**
 * Elige el resultado de TMDb que corresponde al nombre del archivo, o null si ninguno se parece lo suficiente.
 * Mejor dejarlo en "Otros videos" que ponerle la carátula de otra peli: el video del perro no es "Perros de la calle".
 * - Con año en el nombre y el mismo año en TMDb alcanza con que se parezca un poco.
 * - Sin año, el título tiene que ser casi igual.
 * TMDb ya los da ordenados por relevancia: ante un empate gana el primero.
 */
fun pickCandidate(query: String, year: Int?, list: List<Candidate>, show: Boolean = false): Int? {
    var best: Int? = null
    var bestScore = 0.0
    list.take(10).forEachIndexed { i, c ->
        val sim = maxOf(NameParser.similarity(query, c.title), NameParser.similarity(query, c.original))
        val y = c.date.take(4).toIntOrNull()
        val sameYear = year != null && y != null && (y == year || (!show && kotlin.math.abs(y - year) == 1))
        val need = when {
            sameYear -> 0.5
            year != null && y != null && show -> 0.75 // series: el año del archivo puede ser el de la temporada
            year != null -> 0.9
            else -> 0.75
        }
        val score = sim + (if (sameYear) 0.2 else 0.0)
        if (sim >= need && score > bestScore) { best = i; bestScore = score }
    }
    return best
}
