package app.flarebelt.scan

/*
 * Beta 61: el buscador de la biblioteca (sin nada de Android: se prueba en JVM).
 * Busca en lo que hay en el disco: pelis y series (título en castellano y original), capítulos (por su nombre)
 * y otros videos (por el nombre del archivo). Sin tildes ni mayúsculas, y «spiderman» = «Spider-Man».
 */

sealed interface Found {
    val score: Int
    data class AMovie(val movie: Movie, override val score: Int) : Found
    data class AShow(val show: Show, override val score: Int) : Found
    data class AnEpisode(val show: Show, val episode: Episode, override val score: Int) : Found
    data class AnOther(val other: OtherVideo, override val score: Int) : Found
}

/** Para comparar: minúsculas, sin tildes ni signos; y lo mismo sin espacios («spider man» = «spiderman»). */
private fun norm(s: String) = NameParser.normalize(s)

/**
 * Cuánto coincide [q] (ya normalizado) con [text]: 3 si el título empieza así, 2 si alguna palabra empieza así,
 * 1 si está en el medio (o pegado sin espacios), 0 si no está. Todas las palabras buscadas tienen que estar.
 */
fun matchScore(q: String, text: String): Int {
    if (q.isBlank() || text.isBlank()) return 0
    val t = norm(text)
    if (t.isEmpty()) return 0
    val glued = t.replace(" ", "")
    val qGlued = q.replace(" ", "")
    if (t.startsWith(q) || glued.startsWith(qGlued)) return 3
    val words = q.split(' ').filter { it.isNotEmpty() }
    val tWords = t.split(' ')
    if (words.all { w -> tWords.any { it.startsWith(w) } }) return 2
    if (words.all { w -> t.contains(w) } || glued.contains(qGlued)) return 1
    return 0
}

fun searchLib(lib: Lib, query: String, limit: Int = 60): List<Found> {
    val q = norm(query)
    if (q.length < 2) return emptyList()
    val out = ArrayList<Found>()
    for (m in lib.movies) {
        val s = maxOf(matchScore(q, m.title), matchScore(q, m.original))
        if (s > 0) out += Found.AMovie(m, s + 10)
    }
    for (sh in lib.shows) {
        val s = maxOf(matchScore(q, sh.title), matchScore(q, sh.original))
        if (s > 0) out += Found.AShow(sh, s + 10)
        // Capítulos: solo por su nombre (el de la serie ya trae la serie).
        for (e in sh.episodes) {
            val se = matchScore(q, e.name)
            if (se > 0) out += Found.AnEpisode(sh, e, se + 5)
        }
    }
    for (o in lib.others) {
        val s = matchScore(q, o.version.fileName.substringBeforeLast('.'))
        if (s > 0) out += Found.AnOther(o, s)
    }
    return out.sortedByDescending { it.score }.take(limit)
}
