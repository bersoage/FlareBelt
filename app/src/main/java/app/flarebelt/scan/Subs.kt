package app.flarebelt.scan

/** Un subtítulo en archivo aparte, al lado del video (beta 43): «Peli.es.srt», «Peli.spa.forced.srt». */
data class ExternalSub(val file: String, val lang: String, val forced: Boolean, val format: String)

val SUB_EXT = setOf("srt", "ass", "ssa", "vtt", "sub", "sup")

private val NAMES = mapOf(
    "spanish" to "es", "espanol" to "es", "español" to "es", "castellano" to "es", "latino" to "es-419", "lat" to "es-419",
    "english" to "en", "ingles" to "en", "inglés" to "en", "portuguese" to "pt", "portugues" to "pt", "português" to "pt",
    "french" to "fr", "italian" to "it", "german" to "de", "japanese" to "ja",
)
private val FORCED = setOf("forced", "forzados", "forzado", "forzada", "forzadas")

/**
 * Los subtítulos externos de [video] entre los [files] de su misma carpeta (solo nombres): mismo nombre de base
 * más, opcionalmente, idioma y «forced». Sin distinguir mayúsculas.
 */
fun externalSubs(video: String, files: List<String>): List<ExternalSub> {
    val base = video.substringBeforeLast('.').lowercase()
    if (base.isEmpty()) return emptyList()
    return files.mapNotNull { f ->
        val ext = f.substringAfterLast('.', "").lowercase()
        if (ext !in SUB_EXT) return@mapNotNull null
        val name = f.substringBeforeLast('.')
        if (!name.lowercase().startsWith(base)) return@mapNotNull null
        val rest = name.substring(base.length)
        // Lo que sigue al nombre tiene que empezar con un separador (si no, es otro video: «Peli 2.srt»).
        if (rest.isNotEmpty() && rest[0] !in ".-_ ") return@mapNotNull null
        val tokens = rest.lowercase().split('.', '-', '_', ' ', '[', ']', '(', ')').filter { it.isNotEmpty() }
        // «Peli 2.srt» es de otra peli (la segunda parte), no de esta.
        if (tokens.firstOrNull()?.all { it.isDigit() } == true) return@mapNotNull null
        val lang = tokens.firstNotNullOfOrNull { t -> NAMES[t] ?: t.takeIf { (it.length == 2 || it.length == 3) && langName(it).let { n -> n.isNotEmpty() && n != it } } }.orEmpty()
        ExternalSub(f, lang, tokens.any { it in FORCED }, ext)
    }.sortedWith(compareBy({ langName(it.lang).ifEmpty { "~" } }, { it.forced }))
}
