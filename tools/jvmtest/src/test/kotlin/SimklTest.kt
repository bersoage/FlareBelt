import app.flarebelt.data.WatchRow
import app.flarebelt.simkl.*
import org.json.JSONObject
import kotlin.test.*

class SimklTest {
    private val all = JSONObject("""
    {"movies":[
      {"status":"completed","last_watched_at":"2026-05-14T20:00:00Z","movie":{"title":"Oppenheimer","ids":{"simkl":1,"imdb":"tt15398776","tmdb":"872585"}}},
      {"status":"completed","last_watched_at":null,"movie":{"title":"Pulp","ids":{"simkl":2,"imdb":"tt0110912"}}},
      {"status":"plantowatch","movie":{"title":"Dune","ids":{"simkl":3,"tmdb":693134}}}
     ],
     "shows":[{"status":"watching","show":{"title":"TWD","ids":{"simkl":2090,"tmdb":"1402"}},
       "seasons":[{"number":1,"episodes":[{"number":1,"watched_at":"2026-05-15T00:35:15Z"},{"number":2,"watched_at":"2026-05-16T00:00:00Z"}]}]}]}
    """)

    @Test fun lee() {
        val r = parseAllItems(all, mapOf("tt0110912" to 680L), emptyMap())
        assertEquals(isoToMs("2026-05-14T20:00:00Z"), r.watched["m872585"])
        assertEquals(1L, r.watched["m680"])
        assertTrue("m693134" in r.notWatched)
        assertEquals(setOf("t1402"), r.shows)
        assertTrue("t1402:1:2" in r.watched)
    }

    @Test fun mezcla() {
        val r = parseAllItems(all, emptyMap(), emptyMap())
        val local = mapOf(
            "m693134" to WatchRow("m693134", watched = true, watchedAt = 5),   // Simkl dice no vista → se desmarca
            "t1402:1:3" to WatchRow("t1402:1:3", watched = true, watchedAt = 5), // no está en Simkl → se desmarca
            "t1402:1:4" to WatchRow("t1402:1:4", watched = true, watchedAt = 5), // pendiente de subir → gana lo local
            "m999" to WatchRow("m999", watched = true, watchedAt = 5),          // Simkl no la conoce → queda
        )
        val out = merge(r, local, pending = setOf("t1402:1:4"), first = false).associateBy { it.key }
        assertTrue(out["m872585"]!!.watched)
        assertFalse(out["m693134"]!!.watched)
        assertFalse(out["t1402:1:3"]!!.watched)
        assertNull(out["t1402:1:4"]); assertNull(out["m999"])
        // La primera vez no se desmarca nada y lo de acá se sube.
        val first = merge(r, local, emptySet(), first = true).associateBy { it.key }
        assertNull(first["m693134"])
        assertEquals(setOf("m693134", "t1402:1:3", "t1402:1:4", "m999"), toUpload(r, local.values).map { it.key }.toSet())
        // Sacada de las listas de Simkl → se desmarca.
        val gone = merge(Remote(), mapOf("m999" to WatchRow("m999", watched = true)), emptySet(), false, present = setOf("m1")).single()
        assertFalse(gone.watched)
    }

    @Test fun cuerpos() {
        val ids = { k: String -> when (k) { "m10" -> TitleIds(10, "tt1"); "t55" -> TitleIds(55); else -> null } }
        val (add, rem) = historyBodies(listOf(
            Pending("m10", true, 0), Pending("t55:1:3", true, 1000), Pending("t55:1:4", false, 1000),
            Pending("t55:2:1", true, 1000), Pending("t55:2:1", false, 2000), Pending("f123", true, 0),
        ), ids)
        assertEquals("""{"movies":[{"watched_at":"1970-01-01T00:00:00Z","ids":{"imdb":"tt1","tmdb":10}}],"shows":[{"ids":{"tmdb":55},"seasons":[{"number":1,"episodes":[{"number":3,"watched_at":"1970-01-01T00:00:01Z"}]}]}]}""".let { JSONObject(it).similar(add) }, true)
        assertTrue(JSONObject("""{"shows":[{"ids":{"tmdb":55},"seasons":[{"number":1,"episodes":[{"number":4}]},{"number":2,"episodes":[{"number":1}]}]}]}""").similar(rem))
        val s = scrobbleBody("t55:2:7", 42.123, ids)!!
        assertEquals(42.12, s.getDouble("progress")); assertEquals(7, s.getJSONObject("episode").getInt("number"))
        assertNull(scrobbleBody("f1", 5.0, ids))
    }
}

class SimklWatchingTest {
    @Test fun viendo() {
        val j = org.json.JSONObject("""{"shows":[{"status":"watching","show":{"ids":{"tmdb":"100"}}},{"status":"completed","show":{"ids":{"tmdb":"200"}}},{"show":{"ids":{"imdb":"tt1"}}}]}""")
        kotlin.test.assertEquals(setOf(100L, 300L), app.flarebelt.simkl.parseWatching(j, mapOf("tt1" to 300L)))
    }
}

class SimklMissingTest {
    @Test fun faltan() {
        val disk = setOf("m1", "m2", "t3", "t4", "t5")
        val missing = app.flarebelt.simkl.missingInSimkl(disk, inSimkl = setOf("m1"), watchedLocal = setOf("t4"), sent = setOf("t5"))
        kotlin.test.assertEquals(listOf("m2", "t3"), missing)
        val body = app.flarebelt.simkl.addToListBody(missing, { app.flarebelt.simkl.TitleIds(it.drop(1).toLong(), if (it == "m2") "tt2" else "") })!!
        kotlin.test.assertEquals("plantowatch", body.getJSONArray("movies").getJSONObject(0).getString("to"))
        kotlin.test.assertEquals("tt2", body.getJSONArray("movies").getJSONObject(0).getJSONObject("ids").getString("imdb"))
        kotlin.test.assertEquals(3L, body.getJSONArray("shows").getJSONObject(0).getJSONObject("ids").getLong("tmdb"))
        kotlin.test.assertEquals(null, app.flarebelt.simkl.addToListBody(listOf("m9"), { null }))
    }

    /** Beta 108: puntajes personales. Por TMDb (texto o número) o por IMDb; lo que no está en la biblioteca, afuera. */
    @Test fun puntajes() {
        val j = JSONObject("""
        {"movies":[
          {"user_rating":9,"user_rated_at":"2026-05-14T06:43:20Z","movie":{"title":"A","ids":{"simkl":1,"imdb":"tt1","tmdb":"101"}}},
          {"user_rating":6,"movie":{"title":"B","ids":{"simkl":2,"imdb":"tt2"}}},
          {"user_rating":7,"movie":{"title":"C","ids":{"simkl":3,"imdb":"tt3"}}},
          {"user_rating":null,"movie":{"title":"D","ids":{"simkl":4,"tmdb":104}}}
         ],
         "shows":[{"user_rating":10,"show":{"title":"S","ids":{"simkl":5,"imdb":"tt5","tvdb":"9"}}}],
         "anime":[{"user_rating":3,"show":{"title":"N","ids":{"simkl":6,"tmdb":"206","mal":"1"}}}]}
        """)
        val r = parseRatings(j, mapOf("tt2" to 102L), mapOf("tt5" to 205L))
        assertEquals(mapOf("m101" to 9, "m102" to 6, "t205" to 10, "t206" to 3), r)
    }
}

/** Beta 115: subir puntajes puestos en FlareBelt. */
class RatingBodiesTest {
    @Test fun poneYSaca() {
        val ids = mapOf("m603" to app.flarebelt.simkl.TitleIds(603, "tt0133093"), "t1418" to app.flarebelt.simkl.TitleIds(1418))
        val (add, remove) = app.flarebelt.simkl.ratingBodies(mapOf("m603" to 9, "t1418" to 0, "m999" to 5, "t1:1:1" to 3)) { ids[it] }
        val m = add!!.getJSONArray("movies").getJSONObject(0)
        kotlin.test.assertEquals(9, m.getInt("rating"))
        kotlin.test.assertEquals(603L, m.getJSONObject("ids").getLong("tmdb"))
        kotlin.test.assertEquals("tt0133093", m.getJSONObject("ids").getString("imdb"))
        kotlin.test.assertFalse(add.has("shows"))
        val s = remove!!.getJSONArray("shows").getJSONObject(0)
        kotlin.test.assertEquals(1418L, s.getJSONObject("ids").getLong("tmdb"))
        kotlin.test.assertFalse(s.has("rating"))
        kotlin.test.assertFalse(remove.has("movies"))
    }

    @Test fun nadaQueSubir() {
        val (add, remove) = app.flarebelt.simkl.ratingBodies(emptyMap()) { null }
        kotlin.test.assertNull(add); kotlin.test.assertNull(remove)
    }
}
