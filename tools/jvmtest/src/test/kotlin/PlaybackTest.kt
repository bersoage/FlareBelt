import app.flarebelt.data.WatchRow
import app.flarebelt.simkl.Paused
import app.flarebelt.simkl.applyPlayback
import app.flarebelt.simkl.isoToMs
import app.flarebelt.simkl.parsePlayback
import org.json.JSONArray
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaybackTest {
    // Ejemplo de la documentación de Simkl (api.simkl.org), recortado.
    private val sample = """[
      {"id":61873794,"progress":63,"paused_at":"2026-10-28T05:22:13Z","type":"episode","episode":{"season":1,"number":3},
       "anime":{"title":"Frieren","ids":{"simkl":1990194,"tmdb":"209867"}}},
      {"id":61873788,"progress":22.25,"paused_at":"2026-10-28T05:22:12Z","type":"episode","episode":{"season":1,"number":2},
       "show":{"title":"Coven Academy","ids":{"imdb":"tt36064406"}}},
      {"id":61873782,"progress":41.5,"paused_at":"2026-10-28T05:22:11Z","type":"movie","movie":{"title":"Parasite","ids":{"tmdb":"496243"}}}
    ]"""

    @Test fun lee() {
        val l = parsePlayback(JSONArray(sample), emptyMap(), mapOf("tt36064406" to 298505L))
        assertEquals(listOf("t209867:1:3", "t298505:1:2", "m496243"), l.map { it.key })
        assertEquals(41.5, l[2].progress)
        assertEquals(isoToMs("2026-10-28T05:22:11Z"), l[2].at)
    }

    @Test fun aplica() {
        val at = 1_000_000_000L
        val list = listOf(Paused("m1", 50.0, at), Paused("m2", 50.0, at), Paused("m3", 50.0, at), Paused("m4", 50.0, at), Paused("m5", 50.0, at))
        val local = mapOf(
            "m2" to WatchRow("m2", position = 10, duration = 7_200_000, lastPlayed = at - 30_000), // la pausa es la nuestra
            "m3" to WatchRow("m3", watched = true, watchedAt = at + 1),                            // se terminó después
            "m4" to WatchRow("m4", position = 10, duration = 3_600_000, lastPlayed = at - 3_600_000),
        )
        val out = applyPlayback(list, local, mapOf("m1" to 6_000_000L, "m3" to 1L))
        assertEquals(listOf("m1", "m4"), out.map { it.key })
        assertEquals(3_000_000, out[0].position)
        assertEquals(1_800_000, out[1].position)
        assertEquals(at, out[1].lastPlayed)
    }
}
