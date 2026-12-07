package app.flarebelt.scan

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

/**
 * Beta 55: idiomas de los subtítulos externos (.srt y compañía) de cada huella, para el filtro de subtítulos.
 * Se llena en segundo plano, una lectura por carpeta. Sin entrada = todavía no se miró.
 */
object ExtSubsRepo {
    private lateinit var app: Context
    private val prefs get() = app.getSharedPreferences("subs_externos", Context.MODE_PRIVATE)

    var items by mutableStateOf<Map<String, Set<String>>>(emptyMap()); private set

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        items = runCatching {
            val j = JSONObject(prefs.getString("items", "{}") ?: "{}")
            j.keys().asSequence().associateWith { k -> j.getString(k).split(',').filter { it.isNotBlank() }.toSet() }
        }.getOrDefault(emptyMap())
    }

    fun langs(fp: String): Set<String>? = items[fp]

    /**
     * Beta 59: huellas para volver a mirar (un .srt agregado o borrado después de escanear). Lo que ya se sabía se
     * sigue usando hasta que se relea, así el filtro no las esconde mientras tanto.
     */
    private val stale = HashSet<String>()
    private val refreshed = HashMap<Long, Long>()

    @Synchronized fun isStale(fp: String) = fp in stale

    /** Marca para releer; con [sourceId], como mucho una vez por día por fuente (el escaneo periódico es cada unas horas). */
    @Synchronized fun refresh(fps: Collection<String>, sourceId: Long? = null) {
        val now = System.currentTimeMillis()
        if (sourceId != null) {
            if (now - (refreshed[sourceId] ?: 0L) < 24 * 3600_000L) return
            refreshed[sourceId] = now
        }
        stale += fps.filter { it in items }
    }

    @Synchronized fun putAll(m: Map<String, Set<String>>) {
        if (m.isEmpty()) return
        stale -= m.keys
        items = items + m
        if (!::app.isInitialized) return
        val j = JSONObject(); items.forEach { (k, v) -> j.put(k, v.joinToString(",")) }
        prefs.edit().putString("items", j.toString()).apply()
    }
}
