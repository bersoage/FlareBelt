import app.flarebelt.scan.Upcoming
import app.flarebelt.scan.calendarTimes
import app.flarebelt.scan.countdown
import app.flarebelt.scan.soonGroup
import app.flarebelt.scan.soonKey
import app.flarebelt.scan.soonLine
import app.flarebelt.scan.soonList
import org.json.JSONArray
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class SoonTest {
    private val ar = ZoneId.of("America/Argentina/Buenos_Aires")
    // Domingo 6 de diciembre de 2026, 20:00 en Corrientes.
    private val now = ZonedDateTime.of(2026, 12, 6, 20, 0, 0, 0, ar).toInstant().toEpochMilli()

    @Test fun calendario() {
        val a = JSONArray("""[{"title":"The Simpsons","date":"2026-12-06T20:00:00-05:00","ids":{"tmdb":"456"},"episode":{"season":38,"episode":10}},
            {"title":"Sin ids","date":"2026-12-06T20:00:00-05:00","ids":{},"episode":{"season":1,"episode":1}}]""")
        val t = calendarTimes(a)
        assertEquals(1, t.size)
        // 20:00 de Nueva York = 22:00 de Argentina.
        val at = t.getValue(soonKey(456, 38, 10))
        val u = Upcoming(456, "Los Simpson", "", 38, 10, "", "2026-12-07", at)
        assertEquals("T38 E10 · hoy 22:00", soonLine(u, now, ar))
        assertEquals("2" to "horas", countdown(u, now, ar))
        assertEquals(0, soonGroup(u, now, ar))
    }

    @Test fun soloDia() {
        val jueves = Upcoming(1, "Georgie", "", 3, 9, "", "2026-12-10")
        assertEquals("4" to "días", countdown(jueves, now, ar))
        assertEquals("T3 E9 · jueves", soonLine(jueves, now, ar))
        assertEquals(1, soonGroup(jueves, now, ar))
        val enero = Upcoming(2, "3 Body Problem", "", 2, 1, "", "2027-01-14")
        assertEquals("39" to "días", countdown(enero, now, ar))
        assertEquals(2, soonGroup(enero, now, ar))
        assertEquals("T2 E1 · 14 ene 2027", soonLine(enero, now, ar))
        val manana = Upcoming(3, "X", "", 1, 2, "", "2026-12-07")
        assertEquals("1" to "día", countdown(manana, now, ar))
        assertEquals("T1 E2 · mañana", soonLine(manana, now, ar))
    }

    @Test fun orden() {
        val sinFecha = Upcoming(9, "Silo", "", 0, 0, "", "")
        val viejo = Upcoming(8, "Vieja", "", 1, 1, "", "2026-11-01")
        val a = Upcoming(1, "B", "", 1, 1, "", "2026-12-10")
        val b = Upcoming(2, "A", "", 1, 1, "", "2026-12-10")
        val hoy = Upcoming(3, "Z", "", 1, 1, "", "2026-12-06")
        val l = soonList(listOf(sinFecha, viejo, a, b, hoy), now, ar)
        assertEquals(listOf(3L, 2L, 1L, 9L), l.map { it.tmdbId })
        assertEquals("Sin capítulo anunciado todavía", soonLine(sinFecha, now, ar))
        assertEquals(2, soonGroup(sinFecha, now, ar))
    }
}
