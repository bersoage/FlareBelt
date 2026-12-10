package app.flarebelt.tmdb

import app.flarebelt.R
import app.flarebelt.t

import app.flarebelt.BuildConfig
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * TMDb, API v3 (docs/ARQUITECTURA.md, "TMDb"). La clave entra al compilar (secreto TMDB_API_KEY del repo).
 * Idioma (2026-12-10): el de la app ([TmdbLang]). En español: es-AR, si no hay traducción es-MX (latino),
 * después es-ES; en todos, por último inglés y el original.
 * Estreno: siempre la fecha mundial (`release_date`).
 */
object Tmdb {
    private const val API = "https://api.themoviedb.org/3"
    private const val IMG = "https://image.tmdb.org/t/p/"

    /** Etiquetas de idioma a probar, en orden, según el idioma de la app. */
    fun langs(): List<String> {
        // Beta 127: el idioma que muestra la pantalla (strings.xml), no el elegido: si se elige uno sin textos
        // propios, la pantalla cae a otro y TMDb tiene que seguirla (si no, resúmenes en alemán con la app en español).
        val shown = t(R.string.ui_lang)
        val l = app.flarebelt.Lang.locale()
        return TmdbLang.chain(shown, if (l.language == shown) l.country else "")
    }
    /** La que se pide a TMDb (la primera). También sirve para saber si cambió el idioma. */
    fun lang(): String = langs().first()

    val hasKey get() = BuildConfig.TMDB_API_KEY.isNotBlank()

    /** La clave no sirve (TMDb contestó 401). */
    class BadKey : IOException(t(R.string.tmdb_key_rejected))

    data class Hit(val id: Long, val title: String, val original: String, val date: String, val popularity: Double, val poster: String = "", val overview: String = "")

    data class Details(
        val id: Long,
        val title: String,
        val original: String,
        val overview: String,
        val date: String,
        val poster: String,
        val backdrop: String,
        val rating: Double,
        val imdbId: String,
        /** Saga (solo pelis, beta 35): 0 = ninguna. */
        val collectionId: Long = 0,
        val collection: String = "",
    )

    /** Una saga de TMDb (beta 35): nombre, imágenes y cuántas pelis ya se estrenaron. */
    data class Collection(val id: Long, val name: String, val poster: String, val backdrop: String, val released: Int)

    /** Beta 45: las pelis de TMDb con alguna de estas palabras clave (todas las páginas, como mucho 10). */
    fun moviesWithKeywords(keywords: List<Long>): Set<Long> {
        val out = HashSet<Long>()
        var page = 1
        var pages = 1
        while (page <= pages && page <= 10) {
            val j = get("/discover/movie", mapOf("with_keywords" to keywords.joinToString("|"), "include_adult" to "false", "page" to page.toString()))
            pages = j.optInt("total_pages", 1)
            val r = j.optJSONArray("results")
            if (r != null) for (i in 0 until r.length()) r.optJSONObject(i)?.optLong("id")?.takeIf { it > 0 }?.let { out += it }
            page++
        }
        return out
    }

    fun collection(id: Long): Collection {
        val j = get("/collection/$id", mapOf("language" to lang()))
        fun s(k: String) = j.optString(k).takeIf { it != "null" }.orEmpty()
        val today = java.time.LocalDate.now().toString()
        val parts = j.optJSONArray("parts")
        var released = 0
        if (parts != null) for (i in 0 until parts.length()) {
            val d = parts.optJSONObject(i)?.optString("release_date").orEmpty()
            if (d.isNotBlank() && d != "null" && d <= today) released++
        }
        return Collection(id, s("name"), s("poster_path"), s("backdrop_path"), released)
    }

    fun poster(path: String, width: Int = 342) = if (path.isBlank()) "" else "${IMG}w$width$path"
    fun backdrop(path: String) = if (path.isBlank()) "" else "${IMG}w1280$path"
    /** Beta 76: fondo chico, para las tarjetas de géneros. */
    fun backdropSmall(path: String) = if (path.isBlank()) "" else "${IMG}w300$path"

    /** Beta 76: los géneros de una peli (ids de TMDb). Si TMDb no contesta, tira la excepción. */
    fun movieGenres(id: Long, tv: Boolean = false): List<Int> {
        val j = get(if (tv) "/tv/$id" else "/movie/$id", emptyMap())
        val a = j.optJSONArray("genres") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it).optInt("id") }.filter { it > 0 }
    }

    fun searchMovie(query: String, year: Int?, lang: String = "es-AR"): List<Hit> {
        val q = mutableMapOf("query" to query, "language" to lang, "include_adult" to "false")
        if (year != null) q["year"] = year.toString()
        return get("/search/movie", q).optJSONArray("results").hits("title", "original_title", "release_date")
    }

    fun searchTv(query: String, year: Int?, lang: String = "es-AR"): List<Hit> {
        val q = mutableMapOf("query" to query, "language" to lang, "include_adult" to "false")
        if (year != null) q["first_air_date_year"] = year.toString()
        return get("/search/tv", q).optJSONArray("results").hits("name", "original_name", "first_air_date")
    }

    /**
     * Beta 110: todos los nombres que TMDb conoce de una peli o serie: títulos alternativos y traducciones
     * («La teoría del Big Bang» en México, aunque en castellano figure «Big Bang»). Una sola consulta.
     */
    fun altTitles(id: Long, tv: Boolean): List<String> {
        val j = get(if (tv) "/tv/$id" else "/movie/$id", mapOf("append_to_response" to "alternative_titles,translations"))
        val out = LinkedHashSet<String>()
        j.optJSONObject("alternative_titles")?.optJSONArray(if (tv) "results" else "titles")?.let { a ->
            for (i in 0 until a.length()) a.optJSONObject(i)?.optString("title")?.takeIf { it.isNotBlank() }?.let { out += it }
        }
        j.optJSONObject("translations")?.optJSONArray("translations")?.let { a ->
            for (i in 0 until a.length()) a.optJSONObject(i)?.optJSONObject("data")?.optString(if (tv) "name" else "title")?.takeIf { it.isNotBlank() }?.let { out += it }
        }
        return out.toList()
    }

    fun movie(id: Long): Details = details("/movie/$id", "title", "original_title", "release_date")
    fun tv(id: Long): Details = details("/tv/$id", "name", "original_name", "first_air_date")

    /** Próximamente (beta 32): nombre, póster, si terminó y el próximo capítulo a emitirse (temporada 0 = ninguno anunciado). */
    data class Next(val id: Long, val title: String, val poster: String, val ended: Boolean, val season: Int, val episode: Int, val name: String, val date: String)

    fun next(id: Long): Next {
        val j = get("/tv/$id", mapOf("language" to lang()))
        val n = j.optJSONObject("next_episode_to_air")
        val status = j.optString("status")
        fun s(o: org.json.JSONObject, k: String) = o.optString(k).takeIf { it != "null" }.orEmpty()
        return Next(
            id = id,
            title = s(j, "name").ifBlank { s(j, "original_name") },
            poster = s(j, "poster_path"),
            ended = status == "Ended" || status == "Canceled",
            season = n?.optInt("season_number") ?: 0,
            episode = n?.optInt("episode_number") ?: 0,
            name = n?.let { s(it, "name") }.orEmpty(),
            date = n?.let { s(it, "air_date") }.orEmpty(),
        )
    }

    /** Números de temporada de una serie (beta 26, para "Al día"): sin especiales. */
    fun seasonNumbers(id: Long): List<Int> {
        val a = get("/tv/$id", emptyMap()).optJSONArray("seasons") ?: return emptyList()
        return (0 until a.length()).map { a.getJSONObject(it).optInt("season_number") }.filter { it > 0 }.distinct().sorted()
    }

    /** Una temporada según TMDb (beta 49): nombre, resumen, póster y estreno. */
    data class SeasonInfo(val number: Int, val name: String, val overview: String, val poster: String, val airDate: String)

    /** Todas las temporadas de una serie en una consulta. Resumen en el idioma de la app; si falta, otra variante del mismo idioma. */
    fun seasonsInfo(id: Long): List<SeasonInfo> {
        fun fetch(lang: String) = get("/tv/$id", mapOf("language" to lang)).optJSONArray("seasons")
        fun parse(a: org.json.JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            SeasonInfo(
                o.optInt("season_number"), o.optString("name").takeIf { it != "null" }.orEmpty(), o.optString("overview").takeIf { it != "null" }.orEmpty(),
                o.optString("poster_path").takeIf { it != "null" }.orEmpty(), o.optString("air_date").takeIf { it != "null" }.orEmpty(),
            )
        }
        val tags = langs()
        val base = parse(fetch(tags[0]))
        if (base.none { it.overview.isBlank() }) return base
        val other = tags.drop(1).firstOrNull { TmdbLang.sameLanguage(it, tags[0]) } ?: return base
        val es = parse(fetch(other)).associateBy { it.number }
        return base.map { b -> if (b.overview.isBlank()) b.copy(overview = es[b.number]?.overview.orEmpty()) else b }
    }

    data class Ep(val number: Int, val name: String, val airDate: String, val still: String, val overview: String)

    /**
     * Capítulos de una temporada (beta 21). Nombre y argumento en el idioma de la app; si no hay traducción ("Episodio 5", sin
     * argumento), las otras variantes ([TmdbLang]) y por último el nombre en inglés. La fecha es la de estreno mundial.
     */
    fun season(id: Long, season: Int): List<Ep> {
        fun fetch(lang: String) = get("/tv/$id/season/$season", mapOf("language" to lang)).optJSONArray("episodes")
        val generic = Regex("^(Episodio|Episode|Capítulo|Épisode|Episódio|Folge|Bölüm|Эпизод|Episod)\\d+$")
        val tags = langs()
        val base = fetch(tags[0]) ?: return emptyList()
        val eps = (0 until base.length()).map { i ->
            val e = base.getJSONObject(i)
            Ep(
                e.optInt("episode_number"), e.optString("name"), e.optString("air_date").takeIf { it != "null" }.orEmpty(),
                e.optString("still_path").takeIf { it != "null" }.orEmpty(), e.optString("overview"),
            )
        }.toMutableList()
        for (lang in tags.drop(1)) {
            if (eps.none { generic.matches(it.name) || it.name.isBlank() || it.overview.isBlank() }) break
            val more = fetch(lang) ?: continue
            val byNum = (0 until more.length()).associate { i -> more.getJSONObject(i).let { it.optInt("episode_number") to it } }
            for (i in eps.indices) {
                val o = byNum[eps[i].number] ?: continue
                val name = o.optString("name")
                if ((generic.matches(eps[i].name) || eps[i].name.isBlank()) && name.isNotBlank() && !generic.matches(name)) eps[i] = eps[i].copy(name = name)
                // El argumento solo en el mismo idioma (en castellano, no el de inglés).
                if (eps[i].overview.isBlank() && TmdbLang.sameLanguage(lang, tags[0])) eps[i] = eps[i].copy(overview = o.optString("overview"))
            }
        }
        return eps.map { if (generic.matches(it.name)) it.copy(name = "") else it }
    }

    // ---------------- Ficha completa (beta 61) ----------------

    /** Imágenes para elegir: pósters primero en castellano, después en inglés y sin texto; fondos sin texto primero. */
    data class Images(val posters: List<String>, val backdrops: List<String>)

    fun images(id: Long, movie: Boolean): Images {
        val l = lang().substringBefore('-')
        val j = get(if (movie) "/movie/$id/images" else "/tv/$id/images", mapOf("include_image_language" to listOf(l, "en", "null").distinct().joinToString(",")))
        fun list(k: String, order: List<String?>): List<String> {
            val a = j.optJSONArray(k) ?: return emptyList()
            val all = (0 until a.length()).map { a.getJSONObject(it) }
            fun lang(o: JSONObject) = o.optString("iso_639_1").takeIf { it.isNotBlank() && it != "null" }
            return all.sortedWith(compareBy<JSONObject> { order.indexOf(lang(it)).let { i -> if (i < 0) 99 else i } }
                .thenByDescending { it.optDouble("vote_average", 0.0) })
                .map { it.optString("file_path") }.filter { it.isNotBlank() && it != "null" }.distinct().take(40)
        }
        return Images(list("posters", listOf(l, "en", null).distinct()), list("backdrops", listOf(null, l, "en").distinct()))
    }

    /** Una persona del reparto: foto (ruta), nombre y personaje. */
    data class Person(val id: Long, val name: String, val character: String, val photo: String)

    fun cast(id: Long, movie: Boolean): List<Person> {
        val j = get(if (movie) "/movie/$id/credits" else "/tv/$id/aggregate_credits", mapOf("language" to lang()))
        val a = j.optJSONArray("cast") ?: return emptyList()
        return (0 until minOf(a.length(), 30)).map { i ->
            val o = a.getJSONObject(i)
            val character = o.optString("character").takeIf { it.isNotBlank() && it != "null" }
                ?: o.optJSONArray("roles")?.optJSONObject(0)?.optString("character")?.takeIf { it != "null" }.orEmpty()
            Person(o.optLong("id"), o.optString("name"), character, o.optString("profile_path").takeIf { it != "null" }.orEmpty())
        }.filter { it.id > 0 }
    }

    /** Todo lo que hizo una persona: IDs de pelis y de series. */
    fun credits(person: Long): Pair<Set<Long>, Set<Long>> {
        val j = get("/person/$person/combined_credits", emptyMap())
        val movies = HashSet<Long>(); val tv = HashSet<Long>()
        for (k in listOf("cast", "crew")) {
            val a = j.optJSONArray(k) ?: continue
            for (i in 0 until a.length()) {
                val o = a.getJSONObject(i)
                val id = o.optLong("id").takeIf { it > 0 } ?: continue
                if (o.optString("media_type") == "tv") tv += id else movies += id
            }
        }
        return movies to tv
    }

    /** Un solo pedido con todas las traducciones: elige título y argumento según el orden de idiomas. */
    private fun details(path: String, titleKey: String, originalKey: String, dateKey: String): Details {
        val tags = langs()
        val j = get(path, mapOf("language" to tags[0], "append_to_response" to "translations,external_ids"))
        val tr = j.optJSONObject("translations")?.optJSONArray("translations")
        fun pick(field: String): String {
            if (tr != null) for ((country, lang) in tags.map(TmdbLang::split)) {
                for (i in 0 until tr.length()) {
                    val t = tr.getJSONObject(i)
                    if (t.optString("iso_3166_1") == country && t.optString("iso_639_1") == lang) {
                        val v = t.optJSONObject("data")?.optString(field).orEmpty()
                        if (v.isNotBlank()) return v
                    }
                }
            }
            return ""
        }
        val original = j.optString(originalKey)
        return Details(
            id = j.getLong("id"),
            title = pick(titleKey).ifBlank { j.optString(titleKey) }.ifBlank { original },
            original = original,
            overview = pick("overview").ifBlank { j.optString("overview") },
            date = j.optString(dateKey),
            poster = j.optString("poster_path").takeIf { it != "null" }.orEmpty(),
            backdrop = j.optString("backdrop_path").takeIf { it != "null" }.orEmpty(),
            rating = j.optDouble("vote_average", 0.0).takeIf { !it.isNaN() } ?: 0.0,
            imdbId = (j.optString("imdb_id").ifBlank { j.optJSONObject("external_ids")?.optString("imdb_id").orEmpty() })
                .takeIf { it != "null" }.orEmpty(),
            collectionId = j.optJSONObject("belongs_to_collection")?.optLong("id") ?: 0,
            collection = j.optJSONObject("belongs_to_collection")?.optString("name")?.takeIf { it != "null" }.orEmpty(),
        )
    }

    private fun org.json.JSONArray?.hits(t: String, o: String, d: String): List<Hit> {
        if (this == null) return emptyList()
        return (0 until length()).map { i ->
            val r = getJSONObject(i)
            Hit(r.getLong("id"), r.optString(t), r.optString(o), r.optString(d), r.optDouble("popularity", 0.0),
                r.optString("poster_path").takeIf { it != "null" }.orEmpty(), r.optString("overview"))
        }
    }

    private fun get(path: String, query: Map<String, String>): JSONObject {
        val params = (query + ("api_key" to BuildConfig.TMDB_API_KEY))
            .entries.joinToString("&") { (k, v) -> k + "=" + URLEncoder.encode(v, "UTF-8") }
        // Hasta 3 intentos si TMDb pide esperar (429) o se corta.
        var last: IOException? = null
        repeat(3) { attempt ->
            val c = URL("$API$path?$params").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.setRequestProperty("Accept", "application/json")
                when (val code = c.responseCode) {
                    200 -> return JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                    401 -> throw BadKey()
                    404 -> return JSONObject()
                    429, in 500..599 -> {
                        last = IOException(t(R.string.tmdb_replied, code))
                        Thread.sleep((c.getHeaderField("Retry-After")?.toLongOrNull() ?: (attempt + 1L)) * 1000)
                    }
                    else -> throw IOException(t(R.string.tmdb_replied, code))
                }
            } catch (e: BadKey) {
                throw e
            } catch (e: IOException) {
                last = e
            } finally {
                c.disconnect()
            }
        }
        throw last ?: IOException(t(R.string.tmdb_noresp))
    }
}
