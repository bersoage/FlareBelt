package app.flarebelt.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.flarebelt.scan.FormatFilter
import app.flarebelt.scan.HdrFilter
import app.flarebelt.scan.MovieSort
import app.flarebelt.scan.QualityFilter
import app.flarebelt.scan.ShowSort
import app.flarebelt.scan.SubFilter
import app.flarebelt.scan.WatchFilter

/** Orden y filtro de Pelis y Series: se guardan y no se pierden al reiniciar (docs/REQUISITOS.md §6). */
object ViewPrefs {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    var movieSort by mutableStateOf(MovieSort.ESTRENO); private set
    var movieAsc by mutableStateOf(false); private set
    var showSort by mutableStateOf(ShowSort.NOMBRE); private set
    var showAsc by mutableStateOf(true); private set
    var movieFilter by mutableStateOf(WatchFilter.TODAS); private set
    var showFilter by mutableStateOf(WatchFilter.TODAS); private set
    /** Beta 66: Calidad, HDR y Formato (reemplazan a «Solo 4K» y «Dolby Vision»). */
    var movieQ by mutableStateOf(QualityFilter.TODAS); private set
    var showQ by mutableStateOf(QualityFilter.TODAS); private set
    var movieHdr by mutableStateOf(HdrFilter.TODOS); private set
    var showHdr by mutableStateOf(HdrFilter.TODOS); private set
    var movieFmt by mutableStateOf(FormatFilter.TODOS); private set
    var showFmt by mutableStateOf(FormatFilter.TODOS); private set
    var movieEsp by mutableStateOf(false); private set
    var showEsp by mutableStateOf(false); private set
    /** Beta 108: «Mis favoritos» (tu puntaje desde lo elegido en Ajustes). Beta 116: 0 = todo, 1 = favoritos, 2 = sin puntaje. */
    var movieFav by mutableStateOf(0); private set
    var showFav by mutableStateOf(0); private set
    /** Beta 55: subtítulos en el idioma de la tele: todas, con o sin. */
    var movieSubs by mutableStateOf(SubFilter.TODAS); private set
    var showSubs by mutableStateOf(SubFilter.TODAS); private set
    /** Capítulos en la ficha de la serie: del más nuevo arriba (beta 26). Vale para todas las series. */
    var episodesNewest by mutableStateOf(false); private set

    fun load(ctx: Context) {
        app = ctx.applicationContext
        val p = prefs
        movieSort = MovieSort.entries.firstOrNull { it.name == p.getString("orden.pelis", null) } ?: MovieSort.ESTRENO
        movieAsc = p.getBoolean("asc.pelis", false)
        showSort = ShowSort.entries.firstOrNull { it.name == p.getString("orden.series", null) } ?: ShowSort.NOMBRE
        showAsc = p.getBoolean("asc.series", true)
        movieFilter = WatchFilter.entries.firstOrNull { it.name == p.getString("filtro.pelis", null) } ?: WatchFilter.TODAS
        showFilter = WatchFilter.entries.firstOrNull { it.name == p.getString("filtro.series", null) } ?: WatchFilter.TODAS
        // Lo que estaba prendido en «Solo 4K» y «Dolby Vision» pasa a los botones nuevos.
        movieQ = QualityFilter.entries.firstOrNull { it.name == p.getString("calidad.pelis", null) } ?: if (p.getBoolean("4k.pelis", false)) QualityFilter.K4 else QualityFilter.TODAS
        showQ = QualityFilter.entries.firstOrNull { it.name == p.getString("calidad.series", null) } ?: if (p.getBoolean("4k.series", false)) QualityFilter.K4 else QualityFilter.TODAS
        movieHdr = HdrFilter.entries.firstOrNull { it.name == p.getString("hdr.pelis", null) } ?: if (p.getBoolean("dv.pelis", false)) HdrFilter.DV else HdrFilter.TODOS
        showHdr = HdrFilter.entries.firstOrNull { it.name == p.getString("hdr.series", null) } ?: if (p.getBoolean("dv.series", false)) HdrFilter.DV else HdrFilter.TODOS
        movieFmt = FormatFilter.entries.firstOrNull { it.name == p.getString("formato.pelis", null) } ?: FormatFilter.TODOS
        showFmt = FormatFilter.entries.firstOrNull { it.name == p.getString("formato.series", null) } ?: FormatFilter.TODOS
        movieEsp = p.getBoolean("esp.pelis", false); showEsp = p.getBoolean("esp.series", false)
        movieFav = p.getInt("fav3.pelis", if (p.getBoolean("fav.pelis", false)) 1 else 0).coerceIn(0, 2)
        showFav = p.getInt("fav3.series", if (p.getBoolean("fav.series", false)) 1 else 0).coerceIn(0, 2)
        episodesNewest = p.getBoolean("capitulos.nuevos", false)
        movieSubs = SubFilter.entries.firstOrNull { it.name == p.getString("subs.pelis", null) } ?: SubFilter.TODAS
        showSubs = SubFilter.entries.firstOrNull { it.name == p.getString("subs.series", null) } ?: SubFilter.TODAS
        // Beta 91: se sacó el filtro «Género»; lo que quedó elegido no filtra más.
        p.edit().remove("genero.pelis").remove("genero.series").apply()
    }

    /** Tocar el orden que ya está elegido lo da vuelta; uno nuevo arranca en su dirección natural. */
    fun pickMovie(s: MovieSort) {
        movieAsc = if (s == movieSort) !movieAsc else s == MovieSort.NOMBRE
        movieSort = s
        prefs.edit().putString("orden.pelis", s.name).putBoolean("asc.pelis", movieAsc).apply()
    }

    fun pickShow(s: ShowSort) {
        showAsc = if (s == showSort) !showAsc else s == ShowSort.NOMBRE
        showSort = s
        prefs.edit().putString("orden.series", s.name).putBoolean("asc.series", showAsc).apply()
    }

    fun toggleEpisodeOrder() { episodesNewest = !episodesNewest; prefs.edit().putBoolean("capitulos.nuevos", episodesNewest).apply() }

    /** El "ojito": Todas, No vistas o Empezadas. */
    fun pickFilter(series: Boolean, f: WatchFilter) {
        if (series) { showFilter = f; prefs.edit().putString("filtro.series", f.name).apply() }
        else { movieFilter = f; prefs.edit().putString("filtro.pelis", f.name).apply() }
    }

    /** "Audio en español" (beta 18, con el análisis técnico). */
    fun toggleEsp(series: Boolean) {
        if (series) { showEsp = !showEsp; prefs.edit().putBoolean("esp.series", showEsp).apply() }
        else { movieEsp = !movieEsp; prefs.edit().putBoolean("esp.pelis", movieEsp).apply() }
    }

    fun toggleFav(series: Boolean) {
        // Beta 116 (Ber): un click favoritos, dos sin puntaje, tres todo.
        if (series) { showFav = (showFav + 1) % 3; prefs.edit().putInt("fav3.series", showFav).apply() }
        else { movieFav = (movieFav + 1) % 3; prefs.edit().putInt("fav3.pelis", movieFav).apply() }
    }

    /** Un solo botón que pasa por todas → con → sin (siempre el mismo botón: el foco no se mueve). */
    fun cycleSubs(series: Boolean) {
        fun next(f: SubFilter) = SubFilter.entries[(f.ordinal + 1) % SubFilter.entries.size]
        if (series) { showSubs = next(showSubs); prefs.edit().putString("subs.series", showSubs.name).apply() }
        else { movieSubs = next(movieSubs); prefs.edit().putString("subs.pelis", movieSubs.name).apply() }
    }

    private fun <E : Enum<E>> next(e: E, all: List<E>) = all[(e.ordinal + 1) % all.size]

    fun cycleQuality(series: Boolean) {
        if (series) { showQ = next(showQ, QualityFilter.entries); prefs.edit().putString("calidad.series", showQ.name).apply() }
        else { movieQ = next(movieQ, QualityFilter.entries); prefs.edit().putString("calidad.pelis", movieQ.name).apply() }
    }

    fun cycleHdr(series: Boolean) {
        if (series) { showHdr = next(showHdr, HdrFilter.entries); prefs.edit().putString("hdr.series", showHdr.name).apply() }
        else { movieHdr = next(movieHdr, HdrFilter.entries); prefs.edit().putString("hdr.pelis", movieHdr.name).apply() }
    }

    fun cycleFormat(series: Boolean) {
        if (series) { showFmt = next(showFmt, FormatFilter.entries); prefs.edit().putString("formato.series", showFmt.name).apply() }
        else { movieFmt = next(movieFmt, FormatFilter.entries); prefs.edit().putString("formato.pelis", movieFmt.name).apply() }
    }
}

/** Beta 61: idiomas preferidos de subtítulos (Ajustes): van primero en la ficha. Por defecto el de la tele, español e inglés. */
object SubsPref {
    val options = listOf("es" to "Español", "en" to "Inglés", "pt" to "Portugués", "fr" to "Francés", "it" to "Italiano", "de" to "Alemán", "ja" to "Japonés", "ko" to "Coreano")
    var langs by androidx.compose.runtime.mutableStateOf(listOf("es", "en")); private set
    private var ctx: android.content.Context? = null

    fun load(c: android.content.Context) {
        ctx = c.applicationContext
        val tv = java.util.Locale.getDefault().language
        val saved = c.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE).getString("subsPref", null)
        langs = saved?.split(',')?.filter { it.isNotBlank() } ?: (listOf(tv, "es", "en").filter { it.isNotBlank() }.distinct())
    }

    fun toggle(code: String) {
        langs = if (code in langs) langs - code else langs + code
        ctx?.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)?.edit()?.putString("subsPref", langs.joinToString(","))?.apply()
    }
}

/** Beta 85: cada cuántos segundos cambia el destacado (0 = no cambia). Ajustes › Destacado. */
object HeroPref {
    val options = listOf(5 to "5 segundos", 8 to "8 segundos", 15 to "15 segundos", 30 to "30 segundos", 0 to "No cambiar")
    var seconds by androidx.compose.runtime.mutableIntStateOf(5); private set
    private var ctx: android.content.Context? = null
    private val prefs get() = ctx!!.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)

    fun load(c: android.content.Context) { ctx = c.applicationContext; seconds = prefs.getInt("destacado.segundos", 5) }

    fun pick(s: Int) { seconds = s; prefs.edit().putInt("destacado.segundos", s).apply() }
}

/** Beta 108: filtros de Rankings personales. [stars] vacío = todas; varias a la vez. [kind]: 0 todo, 1 pelis, 2 series. */
object RankPrefs {
    var stars by androidx.compose.runtime.mutableStateOf<Set<Int>>(emptySet()); private set
    var kind by androidx.compose.runtime.mutableIntStateOf(0); private set
    /** Beta 115: género elegido en la fila de géneros ("" = todos). */
    var genre by androidx.compose.runtime.mutableStateOf(""); private set
    private var ctx: android.content.Context? = null
    private val prefs get() = ctx!!.getSharedPreferences("ajustes", android.content.Context.MODE_PRIVATE)

    fun load(c: android.content.Context) {
        ctx = c.applicationContext
        stars = prefs.getString("ranking.estrellas", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }.filter { it in 1..10 }.toSet()
        kind = prefs.getInt("ranking.tipo", 0).coerceIn(0, 2)
        genre = prefs.getString("ranking.genero", "").orEmpty()
    }

    fun pickGenre(g: String) { genre = g; prefs.edit().putString("ranking.genero", g).apply() }

    fun toggleStar(n: Int) { stars = if (n in stars) stars - n else stars + n; prefs.edit().putString("ranking.estrellas", stars.joinToString(",")).apply() }
    fun clearStars() { stars = emptySet(); prefs.edit().putString("ranking.estrellas", "").apply() }
    fun pickKind(k: Int) { kind = k; prefs.edit().putInt("ranking.tipo", k).apply() }
}
