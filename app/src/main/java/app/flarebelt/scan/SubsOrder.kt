package app.flarebelt.scan

/**
 * Beta 61 (docs/REQUISITOS.md §13): en la ficha, primero los subtítulos en los idiomas preferidos (en ese orden,
 * con sus forzados) y el resto plegado en «+N idiomas más». Devuelve los índices de cada grupo.
 */
fun splitPreferred(langs: List<String>, preferred: List<String>): Pair<List<Int>, List<Int>> {
    val pref = preferred.map { langBase(it) }.filter { it.isNotEmpty() }
    val rank = langs.map { l -> langBase(l).let { b -> pref.indexOf(b) } }
    val first = langs.indices.filter { rank[it] >= 0 }.sortedBy { rank[it] }
    val rest = langs.indices.filter { rank[it] < 0 }
    return first to rest
}
