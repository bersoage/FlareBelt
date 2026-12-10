package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import app.flarebelt.tmdb.Tmdb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Beta 76: géneros de cada peli (ids de TMDb), para la fila «Géneros» de Pelis.
 * Se piden de a una a TMDb en segundo plano y quedan guardados (no cambian). Si TMDb no contesta, se reintenta otro día.
 */
object GenreRepo {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("generos", Context.MODE_PRIVATE)
    /** tmdbId de la peli → sus géneros. */
    val byMovie = mutableStateMapOf<Long, List<Int>>()
    /** Beta 82: tmdbId de la serie → sus géneros (se guardan como "t<id>"). */
    val byShow = mutableStateMapOf<Long, List<Int>>()
    private val lock = Mutex()
    private var tried = 0L

    /** Nombres como se dicen acá (los ids son fijos en TMDb). */
    private val ids = linkedMapOf(
        28 to R.string.g_action, 12 to R.string.g_adventure, 16 to R.string.g_animation, 35 to R.string.g_comedy, 80 to R.string.g_crime,
        99 to R.string.g_documentary, 18 to R.string.g_drama, 10751 to R.string.g_family, 14 to R.string.g_fantasy, 36 to R.string.g_history,
        27 to R.string.g_horror, 10402 to R.string.g_music, 9648 to R.string.g_mystery, 10749 to R.string.g_romance, 878 to R.string.g_scifi,
        10770 to R.string.g_tv_movie, 53 to R.string.g_thriller, 10752 to R.string.g_war, 37 to R.string.g_western,
        // Los de series (TMDb usa otros ids).
        10759 to R.string.g_action_adventure, 10765 to R.string.g_scifi_fantasy, 10762 to R.string.g_kids, 10763 to R.string.g_news,
        10764 to R.string.g_reality, 10766 to R.string.g_soap, 10767 to R.string.g_talk, 10768 to R.string.g_war_politics,
    )
    /** Beta 124: en el idioma de la app (los ids son los de TMDb). */
    val names: Map<Int, String> get() = ids.mapValuesTo(LinkedHashMap()) { t(it.value) }

    fun init(ctx: Context) {
        app = ctx.applicationContext
        prefs.all.forEach { (k, v) ->
            val g = (v as? String).orEmpty().split(',').mapNotNull { it.toIntOrNull() }
            if (k.startsWith("t")) k.drop(1).toLongOrNull()?.let { byShow[it] = g }
            else k.toLongOrNull()?.let { byMovie[it] = g }
        }
    }

    /** Pide los géneros de las pelis [ids] que todavía no los tienen. Si TMDb no contesta, espera una hora. */
    suspend fun fill(ids: Collection<Long>, showIds: Collection<Long> = emptyList()) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!Tmdb.hasKey || now - tried < 3600_000L || !lock.tryLock()) return@withContext
        try {
            val missing = ids.filter { it > 0 && it !in byMovie }.map { it to false } +
                showIds.filter { it > 0 && it !in byShow }.map { it to true }
            if (missing.isEmpty()) return@withContext
            // Si se corta (cambió la biblioteca), la próxima vez sigue con las que falten.
            for ((id, tv) in missing) {
                val g = try { Tmdb.movieGenres(id, tv) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
                if (g == null) { tried = now; break }
                if (tv) byShow[id] = g else byMovie[id] = g
                prefs.edit().putString(if (tv) "t$id" else id.toString(), g.joinToString(",")).apply()
                delay(120)
            }
        } finally {
            lock.unlock()
        }
    }
}
