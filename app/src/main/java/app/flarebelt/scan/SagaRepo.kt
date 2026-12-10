package app.flarebelt.scan

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import app.flarebelt.tmdb.Tmdb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Datos de cada saga de TMDb (beta 35): carátula, fondo y cuántas pelis se estrenaron. Se guardan; se renuevan cada 30 días. */
object SagaRepo {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("sagas", Context.MODE_PRIVATE)
    val info = mutableStateMapOf<Long, Tmdb.Collection>()
    /** Beta 45: universo (id negativo) → pelis de TMDb que lo forman. Se renueva cada 7 días. */
    val universes = mutableStateMapOf<Long, Set<Long>>()
    private val lock = Mutex()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        prefs.all.forEach { (k, v) ->
            if (k.startsWith("u")) {
                runCatching {
                    val o = JSONObject(v as String)
                    val a = o.getJSONArray("ids")
                    universes[k.drop(1).toLong()] = (0 until a.length()).map { a.getLong(it) }.toSet()
                }
                return@forEach
            }
            val id = k.toLongOrNull() ?: return@forEach
            runCatching {
                val o = JSONObject(v as String)
                info[id] = Tmdb.Collection(id, o.optString("n"), o.optString("p"), o.optString("b"), o.optInt("r"))
            }
        }
    }

    /**
     * Cambió el idioma (2026-12-10): los nombres guardados quedan viejos y se vuelven a pedir en el próximo [fill].
     * Mientras tanto se siguen mostrando los de antes.
     */
    fun forgetNames() {
        val e = prefs.edit()
        prefs.all.keys.filter { it.toLongOrNull() != null }.forEach { e.remove(it) }
        e.apply()
    }

    /** Beta 45: qué pelis forman cada universo (Marvel, DC). Una vez cada 7 días; si TMDb no responde, queda lo guardado. */
    private var universesTried = 0L

    suspend fun fillUniverses() = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        // Se llama con cada cambio de la biblioteca: como mucho un intento por hora (si TMDb falla, no insiste).
        if (!Tmdb.hasKey || now - universesTried < 3600_000L) return@withContext
        universesTried = now
        for (u in UNIVERSES) {
            val key = "u${u.id}"
            val old = prefs.getString(key, null)?.let { runCatching { JSONObject(it) }.getOrNull() }
            if (old != null && now - old.optLong("at") < 7L * 24 * 3600_000) continue
            val ids = runCatching { Tmdb.moviesWithKeywords(u.keywords) }.getOrNull()?.takeIf { it.isNotEmpty() } ?: continue
            universes[u.id] = ids
            prefs.edit().putString(key, JSONObject().put("ids", org.json.JSONArray(ids.toList())).put("at", now).toString()).apply()
        }
    }

    /** Trae lo que falte (o tenga más de 30 días) de las sagas [ids]. */
    suspend fun fill(ids: Collection<Long>) = withContext(Dispatchers.IO) {
        if (!Tmdb.hasKey || !lock.tryLock()) return@withContext
        try {
            val now = System.currentTimeMillis()
            for (id in ids) {
                val old = prefs.getString(id.toString(), null)?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (old != null && now - old.optLong("at") < 30L * 24 * 3600_000) continue
                val c = runCatching { Tmdb.collection(id) }.getOrNull() ?: continue
                info[id] = c
                prefs.edit().putString(id.toString(), JSONObject().put("n", c.name).put("p", c.poster).put("b", c.backdrop).put("r", c.released).put("at", now).toString()).apply()
            }
        } finally {
            lock.unlock()
        }
    }
}
