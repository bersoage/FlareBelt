package app.flarebelt.scan

import java.util.Calendar
import java.util.Locale

/*
 * Qué dice el nombre del archivo: peli (título y año), capítulo (serie, temporada y número) o video personal.
 *
 * Adaptado de NOVA Video Player (aos-MediaLib: ParseUtils, ShowUtils, MovieDefaultMatcher y TvShowPathMatcher),
 * Copyright 2017 Archos SA, con licencia Apache 2.0 (http://www.apache.org/licenses/LICENSE-2.0).
 * Créditos en Ajustes → Acerca de y en docs/NOVA-REFERENCIA.md.
 */

sealed interface Guess {
    data class Movie(val title: String, val year: Int?) : Guess
    data class Episode(val show: String, val season: Int, val episode: Int, val year: Int?) : Guess
    /** Video personal (cámara, WhatsApp, sin un título que se pueda buscar). */
    data object Personal : Guess
}

object NameParser {
    // Separadores: espacios y puntuación ASCII, menos el apóstrofo (lo escribimos a mano: en Android
    // \p{Punct} y las intersecciones [..&&..] no se comportan igual que en Java).
    private const val PUNCT = "!\"#$%&()*+,\\-./:;<=>?@\\[\\\\\\]^_`{|}~"
    private const val SEP_CHARS = "[\\s$PUNCT]"
    private const val SEP_NO_PAREN = "[\\s!\"#$%&*+,\\-./:;<=>?@\\[\\\\\\]^_`{|}~]"
    private const val SEP_OPT = "$SEP_NO_PAREN*+"
    private const val SEP_MAN = "$SEP_NO_PAREN++"

    private val VIDEO_EXT = Regex("""\.(mkv|avi|mp4|mov|wmv|flv|mpg|mpeg|vob|asf|divx|f4v|ts|m2ts|m4v|webm|ogv|3gp)$""", RegexOption.IGNORE_CASE)
    private val MULTI_SEP = Regex("$SEP_CHARS+")
    private val ACRONYM_DOTS = Regex("""(?<=(\b|[._])\p{Lu})[.](?=\p{Lu}([.]|$))""")
    private val LEADING_NUMBERING = Regex("""^(\d{1,3}([.)][\s$PUNCT]+|\s+[!"#$%&*+,\-./:;<=>?@\\^_`|}~][\s$PUNCT]*))*""")
    private val BRACKETS = Regex("""(?<=\s|^)[<({\[].+?[>)}\]]""")
    private val YEAR_ANYWHERE = Regex("""(?<![\d\p{L}])(\d{4})(?![\d\p{L}])""")
    private val YEAR_END = Regex("""(.*)[\s$PUNCT]((?:19|20)\d{2})(?!\d)$""")
    private val PAREN_YEAR = Regex("""(.*?)[\s$PUNCT]*\(((?:19|20)\d{2})\)(.*)""")
    private val EMPTY_PAREN = Regex("""(.*)[\s$PUNCT]+([(][)])(.*)""")

    /** Lo que suele venir después del título en los nombres de las descargas. */
    private val GARBAGE_LOWER = listOf(
        "dvdrip", "dvd rip", "dvdscreener", "dvdscr", "dvd scr", "brrip", "br rip", "bdrip", "bd rip", "blu ray", "bluray",
        "hddvd", "hd dvd", "hdrip", "hd rip", "hdlight", "minibdrip", "webrip", "web rip", "web dl", "webdl",
        "720p", "1080p", "1080i", "720", "1080", "480i", "2160p", "4k", "480p", "576p", "576i", "240p", "360p", "4320p", "8k",
        "1920x1080", "1280x720", "3840x2160", "1280x800", "1024x768", "720x480", "720x576",
        "hdtv", "sdtv", "m hd", "ultrahd", "mhd", "h264", "x264", "h 264", "h265", "h 265", "aac", "ac3", "eac3", "ddp5", "dd5", "ogm", "dts", "hevc", "x265", "av1",
        "10bit", "8bit", "avi", "mkv", "xvid", "divx", "wmv", "mpg", "mpeg", "flv", "f4v", "asf", "vob", "mp4", "mov",
        "directors cut", "dircut", "readnfo", "read nfo", "repack", "rerip", "multi", "remastered", "truefrench", "srt", "extended cut",
        "sbs", "hsbs", "side by side", "sidebyside", "3d", "h sbs", "h tb", "tb", "htb", "top bot", "topbot", "top bottom", "topbottom", "tab", "htab",
        "anaglyph", "anaglyphe", "truehd", "atmos", "uhd", "hdr10+", "hdr10", "hdr", "dolby", "dovi", "dv", "dts-x", "dts-hd ma", "hfr",
        "6ch", "5 1", "7 1", "2 0", "castellano", "latino", "dual audio", "subtitulado", "sub esp",
    )
    private val GARBAGE_LOWER_PATTERNS = GARBAGE_LOWER.map {
        Regex("(^|$SEP_CHARS+)(" + Regex.escape(it) + ")(?=$|$SEP_CHARS+)", RegexOption.IGNORE_CASE)
    }

    /** Palabras que podrían ser parte de un título real: solo cuentan en mayúsculas y entre separadores. */
    private val GARBAGE_CASE = listOf(
        "FRENCH", "TRUEFRENCH", "DUAL", "MULTISUBS", "MULTI", "MULTi", "SUBFORCED", "SUBFORCES", "UNRATED", "UNRATED[ ._-]DC", "EXTENDED", "IMAX",
        "COMPLETE", "PROPER", "iNTERNAL", "INTERNAL", "SUBBED", "ANiME", "LIMITED", "REMUX", "DCPRip",
        "TS", "TC", "REAL", "HD", "DDR", "WEB", "EN", "ENG", "FR", "ES", "IT", "NL", "VFQ", "VF", "VO", "VOF", "VOSTFR", "Eng",
        "VOST", "VFF", "VF2", "VFI", "VFSTFR", "SPA", "LAT", "CAST", "AMZN", "NF", "DSNP", "HMAX", "ATVP",
    ).map { Regex("[ ._-]$it(?:[ ._-]|$)") }

    /**
     * Nombres de cámaras, celulares y WhatsApp: videos personales, no se buscan en TMDb.
     * Beta 58: el número va pegado al prefijo («WA0001», «VID_2023…»); antes «Wake Up… 2025» o «War Machine 2026» caían acá.
     */
    private val CAMERA = Regex(
        """(?i)^(vid|img|pxl|mov|mvi|dsc|dscn|gopr|gp|dji|wa|whatsapp video|video|screenrecord|screen_recording|record|rec|grabacion|grabación|signal)[-_ ]?\d{3,}.*|^\d{8}[_ -]?\d{6}.*|^\d{4}[-_.]\d{2}[-_.]\d{2}.*""",
    )

    /** Carpetas de extras de un disco: no se buscan (NOVA: NON_SCRAPABLE_FOLDER_NAMES). */
    private val EXTRAS_FOLDERS = setOf("bonus", "bonuses", "bonus features", "extra", "extras", "featurettes", "behind the scenes", "deleted scenes", "sample", "samples")

    /** Serie primero: "Show S01E02", "Show [1x02]", "Show 1x02", "Show E02". */
    private val SHOW_FIRST = listOf(
        Regex("(.+?)$SEP_MAN(?:s|seas|season|temporada|t)$SEP_OPT(20\\d{2}|19\\d{2}|\\d{1,2})$SEP_OPT(?:e|ep|episode|episodio|cap|x)$SEP_OPT(1?\\d{1,3})(?!\\d).*", RegexOption.IGNORE_CASE),
        Regex("(.+?)$SEP_OPT(?:\\[)$SEP_OPT(\\d{1,3})$SEP_OPT(?:x)$SEP_OPT(\\d{1,3})$SEP_OPT(?:\\])$SEP_OPT.*", RegexOption.IGNORE_CASE),
        Regex("(.+?)$SEP_MAN(20\\d{2}|19\\d{2}|\\d{1,2})$SEP_OPT" + "x" + "$SEP_MAN(1?\\d{1,3})(?!\\d).*", RegexOption.IGNORE_CASE),
        Regex("(.+?)$SEP_MAN(20\\d{2}|19\\d{2}|\\d{1,2})$SEP_OPT" + "x" + "$SEP_OPT(?!(?:264|265|720))(1?\\d{1,3})(?!\\d).*", RegexOption.IGNORE_CASE),
        Regex("(.+?)$SEP_MAN(?:e|ep|episode|episodio|cap|capitulo|capítulo)$SEP_OPT(1?\\d{1,3})(?!\\d).*", RegexOption.IGNORE_CASE),
    )

    private val SEASON_FOLDER = Regex("""(?i)^(?:s|seas|season|saison|temporada|t)[\s._-]*(\d{1,2})(?!\d).*""")
    private val EPISODE_ONLY = Regex("""(?i)^(?:e|ep|episode|episodio|cap|capitulo|capítulo)?[\s._-]*(\d{1,3})(?!\d).*""")
    private val SEASON_EPISODE_ONLY = Regex("""(?i)^(?:s(\d{1,2})[\s._-]*e|(\d{1,2})x)(\d{1,3})(?!\d).*""")

    private val currentYear get() = Calendar.getInstance().get(Calendar.YEAR)

    /** [path]: ruta dentro de la fuente, con "/" (sirve para mirar las carpetas). */
    fun parse(path: String): Guess {
        val parts = path.split('/').filter { it.isNotBlank() }
        val file = parts.lastOrNull() ?: return Guess.Personal
        val folders = parts.dropLast(1)
        if (folders.any { it.replace('_', ' ').trim().lowercase(Locale.ROOT) in EXTRAS_FOLDERS }) return Guess.Personal
        if (VIDEO_EXT.replace(file, "").trim().equals("sample", ignoreCase = true)) return Guess.Personal
        val name = cleanRaw(VIDEO_EXT.replace(file, ""))
        if (CAMERA.matches(name.trim())) return Guess.Personal

        parseShow(name)?.let { return it }
        parseShowFromFolders(name, folders)?.let { return it }
        parseDashEpisode(name)?.let { return it }

        var movie = parseMovie(name)
        // "Título (Año)/archivo-raro.mkv": NOVA usa la carpeta si el archivo no dice nada útil (MoviePathMatcher).
        val parent = folders.lastOrNull()
        if (parent != null && (movie == null || movie.year == null)) {
            val fromFolder = parseMovie(parent)
            if (fromFolder?.year != null) movie = fromFolder
        }
        return movie ?: Guess.Personal
    }

    /** Beta 58: «[DKB] Serie…»: la etiqueta del grupo al principio no es parte del título (si no es un año). */
    private val LEADING_GROUP = Regex("""^\s*\[(?!(?:19|20)\d{2}\])[^\]]*\]\s*""")

    /**
     * Beta 58: «Love and Monsters A.K.A Monster Problems 2020», «Thunderbolts AKA The New Avengers 2025»: el segundo
     * título se saca hasta el año (o el SxxEyy) y se busca el primero.
     */
    private val AKA = Regex(
        """(?i)(?<=[\s._-])a\.?k\.?a\.?[\s._-].*?(?=[\s._(\[-]+(?:(?:19|20)\d{2}(?!\d)|s\d{1,2}[\s._-]*e\d)|$)""",
    )

    private fun cleanRaw(name: String): String {
        val n = LEADING_GROUP.replace(name, "")
        val cut = AKA.replace(n, "").trim()
        return (if (cut.length >= 2) cut else n).trim()
    }

    /** Por qué un archivo quedó como video personal (para Otros videos). */
    fun personalWhy(path: String): String {
        val parts = path.split('/').filter { it.isNotBlank() }
        val file = parts.lastOrNull().orEmpty()
        parts.dropLast(1).firstOrNull { it.replace('_', ' ').trim().lowercase(Locale.ROOT) in EXTRAS_FOLDERS }?.let {
            return "Está en la carpeta de extras «$it»: no se busca en TMDb."
        }
        val name = VIDEO_EXT.replace(file, "").trim()
        if (name.equals("sample", ignoreCase = true)) return "Es la muestra de una descarga: no se busca en TMDb."
        if (CAMERA.matches(cleanRaw(name))) return "El nombre parece de cámara o celular: no se busca en TMDb."
        return "No se pudo leer un título del nombre del archivo."
    }

    private fun parseShow(raw: String): Guess.Episode? {
        val input = removeSeparatorJunk(cutOffBeforeFirstGarbage(raw))
        for (re in SHOW_FIRST) {
            val m = re.find(input) ?: continue
            val pair = twoPattern(m.groupValues[1], PAREN_YEAR, 3)
            var year = pair.second?.takeIf { validYear(it) }
            var name = removeAfterEmptyParenthesis(pair.first)
            val nameForYear = cleanUpName(removeGarbage(name))
            name = cleanUpName(name)
            if (year == null) {
                val y = twoPattern(nameForYear, YEAR_END, 3)
                if (y.first.isNotEmpty() && y.second != null && validYear(y.second!!)) {
                    name = cleanUpName(y.first); year = y.second
                }
            }
            if (name.length < 2) continue
            // El último patrón ("Show E05") no trae temporada: es la 1.
            val onlyEpisode = re === SHOW_FIRST.last()
            val season = if (onlyEpisode) 1 else m.groupValues[2].toIntOrNull() ?: continue
            val episode = (if (onlyEpisode) m.groupValues[2] else m.groupValues[3]).toIntOrNull() ?: continue
            return Guess.Episode(name, season, episode, year?.toInt())
        }
        return null
    }

    /** "Serie/Temporada 2/03 - Título.mkv" o "Serie/S02/E03.mkv" (NOVA: TvShowPathMatcher). */
    private fun parseShowFromFolders(name: String, folders: List<String>): Guess.Episode? {
        if (folders.size < 2) return null
        val season = SEASON_FOLDER.matchEntire(folders.last())?.groupValues?.get(1)?.toIntOrNull() ?: return null
        val showFolder = folders[folders.size - 2]
        val ep = SEASON_EPISODE_ONLY.matchEntire(name.trim())?.groupValues?.get(3)?.toIntOrNull()
            ?: EPISODE_ONLY.matchEntire(name.trim())?.groupValues?.get(1)?.toIntOrNull()
            ?: return null
        val (show, year) = parseMovie(showFolder)?.let { it.title to it.year } ?: return null
        return Guess.Episode(show, season, ep, year)
    }

    /**
     * Beta 52: «Serie (algo) - 07 [2022 4K HEVC].mkv» (estilo anime / descargas asiáticas): el número suelto después
     * del guion, y después nada o solo corchetes, es el capítulo (temporada 1). El año, si está en los corchetes.
     */
    private val DASH_EPISODE = Regex("""^(.+?)\s+-\s+(\d{1,3})(?:v\d)?\s*((?:[\[(][^\])]*[\])]\s*)*)$""", RegexOption.IGNORE_CASE)

    private fun parseDashEpisode(name: String): Guess.Episode? {
        val m = DASH_EPISODE.matchEntire(name.trim()) ?: return null
        val show = cleanUpName(BRACKETS.replace(m.groupValues[1], " ")).trim()
        if (show.length < 2 || show.all { it.isDigit() || it == ' ' }) return null
        val ep = m.groupValues[2].toIntOrNull()?.takeIf { it > 0 } ?: return null
        val year = YEAR_ANYWHERE.find(m.groupValues[3])?.groupValues?.get(1)?.takeIf { validYear(it) }?.toInt()
        return Guess.Episode(show, 1, ep, year)
    }

    private fun parseMovie(input: String): Guess.Movie? {
        var name = VIDEO_EXT.replace(input, "")
        name = LEADING_NUMBERING.replace(name, "")
        var year: String? = null
        val p = twoPattern(name, PAREN_YEAR, 0)
        if (p.second != null && p.first.trim().length >= 2 && validYear(p.second!!)) {
            name = removeAfterEmptyParenthesis(p.first); year = p.second
        }
        name = BRACKETS.replace(name, "")
        if (year == null) {
            val a = extractYearAnywhere(name)
            if (a.second != null) { name = a.first; year = a.second }
        }
        name = cutOffBeforeFirstMatch(name, GARBAGE_CASE)
        name = removeSeparatorJunk(name)
        name = cutOffBeforeFirstLower("$name ").trim()
        if (name.length < 2 || (year == null && name.all { it.isDigit() || it == ' ' })) return null
        return Guess.Movie(name, year?.toInt())
    }

    // ---- utilidades (ParseUtils de NOVA) ----

    private fun validYear(y: String) = y.toIntOrNull()?.let { it in 1906..(currentYear + 1) } ?: false

    private fun removeSeparatorJunk(s: String): String =
        MULTI_SEP.replace(ACRONYM_DOTS.replace(s.replace('’', '\'').replace('‘', '\''), ""), " ").trim()

    private fun cleanUpName(s: String): String {
        var n = s.replace('’', '\'').replace('‘', '\'')
        n = LEADING_NUMBERING.replace(n, "")
        n = ACRONYM_DOTS.replace(n, "")
        n = n.replace('.', ' ').replace('_', ' ')
        n = BRACKETS.replace(n, "")
        return n.replace(Regex("\\s+"), " ").trim().trim('-', ' ')
    }

    private fun removeAfterEmptyParenthesis(s: String): String = EMPTY_PAREN.find(s)?.groupValues?.get(1) ?: s

    private fun twoPattern(input: String, re: Regex, after: Int): Pair<String, String?> {
        val m = re.find(input) ?: return input to null
        val rest = if (after > 0) m.groupValues.getOrElse(after) { "" } else ""
        return (m.groupValues[1] + rest) to m.groupValues[2]
    }

    private fun extractYearAnywhere(input: String): Pair<String, String?> {
        val reversed = input.reversed()
        for (m in YEAR_ANYWHERE.findAll(reversed)) {
            val y = m.groupValues[1].reversed()
            val cut = input.length - m.range.first - 4
            if (validYear(y)) {
                if (cut >= 2) return input.substring(0, cut).trim() to y
                if (cut == 0) {
                    val rest = removeSeparatorJunk(input.substring(4))
                    if (rest.length >= 2) return rest to y
                }
                break
            }
        }
        return input to null
    }

    private fun cutOffBeforeFirstMatch(input: String, patterns: List<Regex>): String {
        var s = input
        for (p in patterns) { if (s.isEmpty()) return ""; p.find(s)?.let { s = s.substring(0, it.range.first) } }
        return s
    }

    private fun cutOffBeforeFirstLower(input: String): String {
        val lc = input.lowercase(Locale.US)
        var first = input.length
        for (g in GARBAGE_LOWER) { val i = lc.indexOf(" $g "); if (i in 0 until first) first = i }
        return input.substring(0, first)
    }

    private fun cutOffBeforeFirstGarbage(input: String): String {
        var first = input.length
        GARBAGE_CASE.forEach { p -> p.find(input)?.let { if (it.range.first < first) first = it.range.first } }
        GARBAGE_LOWER_PATTERNS.forEach { p -> p.find(input)?.let { m -> m.groups[2]?.range?.first?.let { if (it < first) first = it } } }
        return input.substring(0, first).trim()
    }

    private fun removeGarbage(input: String): String {
        var r = " $input "
        GARBAGE_LOWER_PATTERNS.forEach { r = it.replace(r, "$1 ") }
        GARBAGE_CASE.forEach { p -> while (p.containsMatchIn(r)) r = p.replace(r, " ") }
        return r.replace(Regex("\\s+"), " ").trim()
    }

    /** Para comparar títulos: minúsculas, sin tildes ni puntuación. */
    fun normalize(s: String): String =
        java.text.Normalizer.normalize(s.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace("&", " and ")
            .replace(Regex("['’‘`´]"), "") // Beta 58: «Mandy's» = «Mandys», no «mandy s»
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    /**
     * Cuánto se parece lo buscado a un título de TMDb (0 a 1).
     * Las palabras sueltas como "the", "el" o "la" cuentan, pero que estén todas las palabras buscadas pesa mucho.
     */
    fun similarity(query: String, title: String): Double {
        // Beta 54: «SpiderMan» = «Spider-Man», «X Men» = «X-Men»: pegado o con guion es lo mismo.
        if (normalize(query).replace(" ", "") == normalize(title).replace(" ", "")) return 1.0
        val glued = { s: String -> s.replace(Regex("""(?<=\p{L})-(?=\p{L})"""), "") }
        return maxOf(words(query, title), words(glued(query), glued(title)))
    }

    private fun words(query: String, title: String): Double {
        val q = normalize(query).split(' ').filter { it.isNotEmpty() }.toSet()
        val t = normalize(title).split(' ').filter { it.isNotEmpty() }.toSet()
        if (q.isEmpty() || t.isEmpty()) return 0.0
        if (q == t) return 1.0
        val inter = q.intersect(t).size.toDouble()
        val jaccard = inter / q.union(t).size
        val containment = inter / q.size
        return maxOf(jaccard, 0.8 * containment * (if (containment == 1.0) 1.0 else 0.0), 0.6 * containment)
    }
}
