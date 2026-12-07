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
    private val lock = Mutex()

    fun init(ctx: Context) {
        app = ctx.applicationContext
        prefs.all.forEach { (k, v) ->
            val id = k.toLongOrNull() ?: return@forEach
            runCatching {
                val o = JSONObject(v as String)
                info[id] = Tmdb.Collection(id, o.optString("n"), o.optString("p"), o.optString("b"), o.optInt("r"))
            }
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
