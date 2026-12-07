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


// ---------------- ¿Es esta? (beta 37) ----------------

/**
 * Búsquedas para cuando TMDb no encuentra nada con el nombre exacto ("Piter Acending"): el nombre entero,
 * sin la primera palabra, sin la última y cada palabra larga sola (TMDb tolera errores en palabras sueltas:
 * "acending" trae "Jupiter Ascending"). Como mucho 5.
 */
fun queryVariants(query: String): List<String> {
    val w = NameParser.normalize(query).split(' ').filter { it.isNotEmpty() }
    if (w.isEmpty()) return emptyList()
    val out = LinkedHashSet<String>()
    out += w.joinToString(" ")
    if (w.size > 2) { out += w.drop(1).joinToString(" "); out += w.dropLast(1).joinToString(" ") }
    if (w.size > 1) w.filter { it.length >= 4 }.sortedByDescending { it.length }.forEach { out += it }
    return out.take(5)
}

/** Parecido por ortografía (0 a 1), sin espacios ni acentos: pares de letras en común (Dice). "piter acending" ≈ "jupiter ascending". */
fun spelling(a: String, b: String): Double {
    fun pairs(s: String): List<String> {
        val t = NameParser.normalize(s).replace(" ", "")
        return if (t.length < 2) listOf(t) else (0 until t.length - 1).map { t.substring(it, it + 2) }
    }
    val x = pairs(a)
    val y = pairs(b).toMutableList()
    if (x.isEmpty() || y.isEmpty() || x == listOf("") || y == listOf("")) return 0.0
    val total = x.size + y.size
    var common = 0
    for (p in x) if (y.remove(p)) common++
    return 2.0 * common / total
}

/**
 * La mejor sugerencia para preguntar «¿Es esta?», o null si ninguna se parece lo suficiente (0.7).
 * Solo genera la pregunta: nunca se asigna sola. Con el mismo año suma un poco.
 */
fun pickSuggestion(query: String, year: Int?, list: List<Candidate>): Int? {
    var best: Int? = null
    var bestScore = 0.0
    list.forEachIndexed { i, c ->
        val sim = maxOf(spelling(query, c.title), spelling(query, c.original))
        val y = c.date.take(4).toIntOrNull()
        val score = sim + (if (year != null && y == year) 0.1 else 0.0)
        if (sim >= 0.7 && score > bestScore) { best = i; bestScore = score }
    }
    return best
}
