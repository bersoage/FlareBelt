package app.flarebelt.scan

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
    private val lock = Mutex()
    private var tried = 0L

    /** Nombres como se dicen acá (los ids son fijos en TMDb). */
    val names = linkedMapOf(
        28 to "Acción", 12 to "Aventura", 16 to "Animación", 35 to "Comedia", 80 to "Crimen", 99 to "Documental",
        18 to "Drama", 10751 to "Familia", 14 to "Fantasía", 36 to "Historia", 27 to "Terror", 10402 to "Música",
        9648 to "Misterio", 10749 to "Romance", 878 to "Ciencia ficción", 10770 to "Película de TV", 53 to "Suspenso",
        10752 to "Bélica", 37 to "Western",
    )

    fun init(ctx: Context) {
        app = ctx.applicationContext
        prefs.all.forEach { (k, v) ->
            val id = k.toLongOrNull() ?: return@forEach
            byMovie[id] = (v as? String).orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        }
    }

    /** Pide los géneros de las pelis [ids] que todavía no los tienen. Si TMDb no contesta, espera una hora. */
    suspend fun fill(ids: Collection<Long>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (!Tmdb.hasKey || now - tried < 3600_000L || !lock.tryLock()) return@withContext
        try {
            val missing = ids.filter { it > 0 && it !in byMovie }
            if (missing.isEmpty()) return@withContext
            // Si se corta (cambió la biblioteca), la próxima vez sigue con las que falten.
            for (id in missing) {
                val g = try { Tmdb.movieGenres(id) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { null }
                if (g == null) { tried = now; break }
                byMovie[id] = g
                prefs.edit().putString(id.toString(), g.joinToString(",")).apply()
                delay(120)
            }
        } finally {
            lock.unlock()
        }
    }
}
