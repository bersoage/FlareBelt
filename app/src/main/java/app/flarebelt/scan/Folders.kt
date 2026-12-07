package app.flarebelt.scan

/*
 * Carpeta → serie (beta 48): «esta carpeta es tal serie». Manda sobre el nombre de los archivos, ahora y en cada
 * escaneo. La temporada sale de la subcarpeta (Temporada 5, Season 05, S05, T5, 5) o del nombre del archivo; el
 * capítulo, del nombre del archivo. Lo que no tiene número queda sin asignar (no se inventa nada).
 * Sin nada de Android: se prueba en JVM.
 */

/** Una carpeta asignada. [seasons]: subcarpetas (de primer nivel) sin número que el usuario resolvió: temporada, o -1 = ignorar. */
data class FolderRule(
    val sourceId: Long,
    val sourceName: String,
    val dir: String,
    val tmdbId: Long,
    val title: String,
    val seasons: Map<String, Int> = emptyMap(),
)

/** Lo que pasa con cada archivo de la carpeta. [season]/[episode] null = no se pudo leer. [sub]: subcarpeta de primer nivel ("" si está en la raíz). */
data class FolderItem(val path: String, val sub: String, val season: Int?, val episode: Int?)

private val SEASON_WORD = Regex("""(?i)(?:^|[^\p{L}\d])(?:temporada|temp|season|saison|seas|staffel|s|t)[\s._-]*(\d{1,2})(?!\d)""")
private val ONLY_NUMBER = Regex("""^\s*(\d{1,2})\s*$""")
private val SPECIALS = Regex("""(?i)^\s*(specials?|especiales?|extras? de temporada|season 0+|temporada 0+)\s*$""")

private val SXE = Regex("""(?i)(?:^|[^\p{L}\d])s(\d{1,2})[\s._-]*e(\d{1,3})(?!\d)""")
private val NXN = Regex("""(?<![\d\p{L}])(\d{1,2})x(\d{1,3})(?!\d)""")
private val EP_WORD = Regex("""(?i)(?:^|[^\p{L}\d])(?:e|ep|episode|episodio|cap|capitulo|capítulo|chapter)[\s._-]*(\d{1,3})(?!\d)""")
private val NOISE = Regex("""(?i)(?<![\d\p{L}])(?:(?:19|20)\d{2}|\d{3,4}[pi]|[xh]\.?26[45]|10bit|8bit|5[ .]1|7[ .]1|2[ .]0|ddp?5|dd2|aac2|4k|uhd)(?![\d\p{L}])""")
private val BRACKETED = Regex("""[\[({][^\])}]*[\])}]""")
private val NUMBER = Regex("""(?<![\d\p{L}])(\d{1,4})(?![\d\p{L}])""")
private val VIDEO_EXT_F = Regex("""\.[A-Za-z0-9]{2,4}$""")

/** Temporada que dice el nombre de una carpeta: «Temporada 5», «Season 05», «S05», «T5», «5», «Especiales» (0). */
fun seasonOfFolder(name: String): Int? {
    if (SPECIALS.matches(name)) return 0
    ONLY_NUMBER.matchEntire(name)?.let { return it.groupValues[1].toInt() }
    return SEASON_WORD.find(name)?.groupValues?.get(1)?.toInt()
}

/**
 * Temporada y capítulo que dice el nombre de un archivo, sabiendo (o no) la temporada por la carpeta.
 * «S05E03», «5x03», «E03», «Cap 3», «503» (con la temporada 5), «03 - Título».
 */
fun episodeOfName(file: String, season: Int?): Pair<Int?, Int?> {
    val name = VIDEO_EXT_F.replace(file, "")
    SXE.find(name)?.let { return it.groupValues[1].toInt() to it.groupValues[2].toInt() }
    NXN.find(name)?.let { return it.groupValues[1].toInt() to it.groupValues[2].toInt() }
    EP_WORD.find(name)?.let { return season to it.groupValues[1].toInt() }
    val clean = NOISE.replace(BRACKETED.replace(name, " "), " ")
    val nums = NUMBER.findAll(clean).map { it.groupValues[1] }.toList()
    // «503» o «1203» con la temporada de la carpeta: los últimos dos dígitos son el capítulo.
    if (season != null && season > 0) {
        nums.firstOrNull { it.length in 3..4 && it.dropLast(2).toInt() == season && it.takeLast(2).toInt() > 0 }
            ?.let { return season to it.takeLast(2).toInt() }
    }
    // «503» sin carpeta de temporada.
    if (season == null) {
        nums.firstOrNull { it.length in 3..4 && it.takeLast(2).toInt() > 0 }?.let { return it.dropLast(2).toInt() to it.takeLast(2).toInt() }
    }
    // Un número suelto chico: el capítulo.
    nums.firstOrNull { it.length <= 3 && it.toInt() > 0 }?.let { return season to it.toInt() }
    return season to null
}

/** ¿[path] está dentro de [dir]? ("" = la raíz de la fuente). */
fun insideDir(dir: String, path: String): Boolean = dir.isEmpty() || path.startsWith("$dir/")

/** La regla más específica que cubre [path] en esa fuente. */
fun ruleFor(rules: List<FolderRule>, sourceId: Long, path: String): FolderRule? =
    rules.filter { it.sourceId == sourceId && insideDir(it.dir, path) }.maxByOrNull { it.dir.length }

/** Qué temporada y capítulo es [path] según la regla (null si no se puede, o si su subcarpeta se ignora). */
fun folderItem(rule: FolderRule, path: String): FolderItem {
    val rel = if (rule.dir.isEmpty()) path else path.removePrefix(rule.dir + "/")
    val parts = rel.split('/').filter { it.isNotEmpty() }
    val file = parts.last()
    val sub = if (parts.size > 1) parts.first() else ""
    // La carpeta de temporada es la más cercana al archivo que tenga número (Serie/Temporada 5/Disco 1/…).
    val folderSeason: Int? = if (sub.isEmpty()) null else {
        rule.seasons[sub] ?: parts.dropLast(1).asReversed().firstNotNullOfOrNull { seasonOfFolder(it) }
    }
    if (folderSeason == -1) return FolderItem(path, sub, null, null)
    val (s, e) = episodeOfName(file, folderSeason)
    // Si la carpeta dice la temporada, manda la carpeta (el archivo puede traer «1x03» de otra numeración).
    // Beta 52: capítulos sueltos en la carpeta de la serie, sin temporada en el nombre («Serie - 01 [2022].mkv»): temporada 1.
    val season = folderSeason ?: s ?: if (sub.isEmpty() && e != null) 1 else null
    return FolderItem(path, sub, season, e)
}

/** Subcarpetas de primer nivel que no dicen temporada y que el usuario todavía no resolvió. */
fun unresolvedSubs(rule: FolderRule, items: List<FolderItem>): List<String> =
    items.filter { it.sub.isNotEmpty() && it.sub !in rule.seasons && it.season == null }.map { it.sub }.distinct().sorted()
