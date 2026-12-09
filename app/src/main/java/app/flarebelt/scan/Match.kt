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
        var sim = maxOf(NameParser.similarity(query, c.title), NameParser.similarity(query, c.original))
        val y = c.date.take(4).toIntOrNull()
        val sameYear = year != null && y != null && (y == year || (!show && kotlin.math.abs(y - year) == 1))
        val need = when {
            sameYear -> 0.5
            year != null && y != null && show -> 0.75 // series: el año del archivo puede ser el de la temporada
            year != null -> 0.9
            else -> 0.75
        }
        // Beta 58: «Star Wars Episode IV A New Hope 1977» = «Star Wars» 1977, «F1 The Movie 2025» = «F1» 2025: con el
        // mismo año, si el nombre del archivo empieza con el título entero de TMDb, alcanza.
        val q = NameParser.normalize(query)
        val starts = sameYear && listOf(c.title, c.original).any { t -> NameParser.normalize(t).let { it.isNotEmpty() && q.startsWith("$it ") } }
        if (starts) sim = maxOf(sim, 0.8)
        val score = sim + (if (sameYear) 0.2 else 0.0)
        if (sim >= need && score > bestScore) { best = i; bestScore = score }
    }
    return best
}


/**
 * Beta 110: segunda vuelta con los otros nombres que TMDb conoce de cada resultado (títulos alternativos y
 * traducciones). «La Teoria del Big Bang» no se parece a «Big Bang» ni a «The Big Bang Theory», pero sí al título
 * latino. Mismas exigencias que [pickCandidate]; gana el primero de la lista de TMDb que coincida.
 */
fun pickByAltTitles(query: String, year: Int?, list: List<Candidate>, alts: List<List<String>>, show: Boolean = false): Int? {
    list.forEachIndexed { i, c ->
        val names = alts.getOrNull(i).orEmpty()
        if (names.isEmpty()) return@forEachIndexed
        if (pickCandidate(query, year, names.map { Candidate(it, c.original, c.date) }, show) != null) return i
    }
    return null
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


// ---------------- Ediciones y reestrenos (beta 53) ----------------

/** Palabras de edición que no son parte del título en TMDb («Avengers Endgame Encore IMAX» = «Avengers: Endgame»). */
private val EDITION = Regex(
    """(?i)(?<![\p{L}\d])(?:encore|imax(?:\s+enhanced)?|extended(?:\s+(?:cut|edition))?|director'?s\s+cut|directors\s+cut|theatrical(?:\s+cut)?|unrated|""" +
        """remaster(?:ed)?|anniversary(?:\s+edition)?|\d{1,3}(?:th|st|nd|rd)\s+anniversary|open\s+matte|special\s+edition|ultimate\s+(?:cut|edition)|""" +
        """collector'?s\s+edition|criterion|final\s+cut|redux|re-?release|reestreno|versi[oó]n\s+extendida|edici[oó]n\s+especial)(?![\p{L}\d])""",
)

/** El título sin palabras de edición, o null si no tenía ninguna (o si no queda nada). */
fun stripEdition(title: String): String? {
    val t = EDITION.replace(title, " ").replace(Regex("""\s+"""), " ").trim()
    return t.takeIf { it != title.trim() && it.length >= 2 }
}

/**
 * Reestreno o edición especial: con el título ya sin palabras de edición, tiene que ser casi igual (0.9) y el año de
 * TMDb no puede ser posterior al del archivo (el reestreno trae su año: Endgame 2019, «Encore» 2026).
 */
fun pickRerelease(query: String, year: Int?, list: List<Candidate>): Int? {
    var best: Int? = null
    var bestScore = 0.0
    list.take(10).forEachIndexed { i, c ->
        val sim = maxOf(NameParser.similarity(query, c.title), NameParser.similarity(query, c.original))
        val y = c.date.take(4).toIntOrNull()
        if (year != null && y != null && y > year) return@forEachIndexed
        if (sim >= 0.9 && sim > bestScore) { best = i; bestScore = sim }
    }
    return best
}
