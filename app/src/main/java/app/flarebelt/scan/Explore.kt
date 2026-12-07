package app.flarebelt.scan

/**
 * Explorar (beta 38): una carpeta de una fuente, cruzada con el índice.
 * [fingerprint] no es null si el archivo está en el índice (por ruta).
 */
data class Entry(val name: String, val path: String, val size: Long, val dir: Boolean, val video: Boolean, val fingerprint: String?)

private fun nameOf(path: String) = path.trimEnd('/').substringAfterLast('/')

/** Lo que hay en [dirs] y [files] (todos los archivos, no solo videos), con la huella de los indexados ([indexed]: ruta → huella). Carpetas primero. */
fun exploreEntries(dirs: List<String>, files: List<Listed>, indexed: Map<String, String>): List<Entry> {
    val byName = compareBy<Entry, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
    return dirs.map { Entry(nameOf(it), it, 0, dir = true, video = false, fingerprint = null) }.sortedWith(byName) +
        files.map { Entry(nameOf(it.path), it.path, it.size, dir = false, video = isVideo(it.path), fingerprint = indexed[it.path]) }.sortedWith(byName)
}

/**
 * Si la fuente no responde: lo que el índice sabe de la carpeta [dir] ([known]: ruta → tamaño).
 * Devuelve subcarpetas y archivos directos, como [SourceFs.list].
 */
fun fromIndex(dir: String, known: Map<String, Long>): Pair<List<String>, List<Listed>> {
    val prefix = dir.trim('/').let { if (it.isEmpty()) "" else "$it/" }
    val dirs = LinkedHashSet<String>()
    val files = ArrayList<Listed>()
    for ((p, size) in known) {
        if (!p.startsWith(prefix)) continue
        val rest = p.removePrefix(prefix)
        if ('/' in rest) dirs += prefix + rest.substringBefore('/') else files += Listed(p, size)
    }
    return dirs.toList() to files
}
