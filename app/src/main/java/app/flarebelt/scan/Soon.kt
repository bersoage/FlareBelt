package app.flarebelt.scan

import app.flarebelt.R
import app.flarebelt.t
import app.flarebelt.tp

import org.json.JSONArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/*
 * Próximamente (beta 32, docs/REQUISITOS.md §9): el próximo capítulo de cada serie que se sigue,
 * con la cuenta regresiva como en la app de Simkl. Acá va lo puro (se prueba en JVM).
 */

/** El próximo capítulo de una serie. [at] = momento exacto (del calendario de Simkl) o 0 si solo se sabe el día ([airDate]). */
data class Upcoming(
    val tmdbId: Long,
    val title: String,
    val poster: String,
    val season: Int,
    val episode: Int,
    val name: String,
    val airDate: String,
    val at: Long = 0,
)

/** Clave para cruzar con el calendario. */
fun soonKey(tmdbId: Long, season: Int, episode: Int) = "$tmdbId:$season:$episode"

/** Calendario público de Simkl (`data.simkl.in/calendar/tv.json`): clave → momento del estreno en ms. */
fun calendarTimes(a: JSONArray): Map<String, Long> {
    val out = HashMap<String, Long>()
    for (i in 0 until a.length()) {
        val o = a.optJSONObject(i) ?: continue
        val tmdb = o.optJSONObject("ids")?.opt("tmdb")?.toString()?.toLongOrNull() ?: continue
        val ep = o.optJSONObject("episode") ?: continue
        val at = runCatching { ZonedDateTime.parse(o.optString("date")).toInstant().toEpochMilli() }.getOrNull() ?: continue
        out[soonKey(tmdb, ep.optInt("season"), ep.optInt("episode"))] = at
    }
    return out
}

/** El día del estreno en la zona de la tele. */
fun soonDay(u: Upcoming, zone: ZoneId): LocalDate? =
    if (u.at > 0) Instant.ofEpochMilli(u.at).atZone(zone).toLocalDate()
    else runCatching { LocalDate.parse(u.airDate) }.getOrNull()

/** Ordena por lo que sale primero; los que ya salieron hace más de un día no van. Sin fecha, al final. */
fun soonList(list: List<Upcoming>, now: Long, zone: ZoneId): List<Upcoming> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return list.filter { u -> soonDay(u, zone)?.let { !it.isBefore(today.minusDays(1)) } ?: true }
        .sortedWith(compareBy({ soonDay(it, zone) ?: LocalDate.MAX }, { if (it.at > 0) it.at else Long.MAX_VALUE }, { it.title.lowercase() }))
}

/** 0 = Hoy, 1 = Esta semana (los próximos 7 días), 2 = Más adelante (o sin fecha). */
fun soonGroup(u: Upcoming, now: Long, zone: ZoneId): Int {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val d = soonDay(u, zone) ?: return 2
    val days = ChronoUnit.DAYS.between(today, d)
    return when {
        days <= 0 -> 0
        days <= 7 -> 1
        else -> 2
    }
}

/** La cuenta de la derecha, en dos renglones: ("2", "horas"), ("5", "días"), ("Hoy", ""), ("Ya salió", ""). */
fun countdown(u: Upcoming, now: Long, zone: ZoneId): Pair<String, String> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val d = soonDay(u, zone) ?: return "?" to t(R.string.cd_no_date)
    if (u.at > 0) {
        val mins = (u.at - now) / 60_000
        if (mins < 0) return t(R.string.cd_out1) to t(R.string.cd_out2)
        if (mins < 60) { val m = maxOf(mins, 1).toInt(); return "$m" to tp(R.plurals.cd_minutes, m) }
        if (mins < 24 * 60) { val h = (mins / 60).toInt(); return "$h" to tp(R.plurals.cd_hours, h) }
    }
    val days = ChronoUnit.DAYS.between(today, d)
    return when {
        days < 0 -> t(R.string.cd_out1) to t(R.string.cd_out2)
        days == 0L -> t(R.string.today_cap) to ""
        else -> "$days" to tp(R.plurals.cd_days, days.toInt())
    }
}

private val weekday get() = DateTimeFormatter.ofPattern("EEEE", app.flarebelt.Lang.locale())
private val dayMonth get() = DateTimeFormatter.ofPattern("d MMM yyyy", app.flarebelt.Lang.locale())
private val hour get() = DateTimeFormatter.ofPattern("HH:mm", app.flarebelt.Lang.locale())

/** "T3 E9 · jueves 22:00", "T2 E1 · 14 ene 2027", "T5 E1 · Fecha a confirmar". */
fun soonLine(u: Upcoming, now: Long, zone: ZoneId): String {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val d = soonDay(u, zone)
    if (u.season == 0) return t(R.string.no_ep_announced)
    val ep = t(R.string.se_short, u.season, u.episode)
    val time = if (u.at > 0) " " + Instant.ofEpochMilli(u.at).atZone(zone).format(hour) else ""
    val day = when {
        d == null -> t(R.string.date_tbc)
        d == today -> t(R.string.today_time, time)
        d == today.plusDays(1) -> t(R.string.tomorrow_time, time)
        ChronoUnit.DAYS.between(today, d) in 2..6 -> d.format(weekday) + time
        else -> d.format(dayMonth).replace(".", "") + time
    }
    return "$ep · $day"
}

// ---------------- Próximamente en la ficha de la serie (beta 41, REQUISITOS §9) ----------------

/**
 * Los capítulos que todavía no salieron (sin fecha o con fecha después de [today]) y no están en el disco,
 * en orden. Sin especiales. Como mucho [max].
 */
fun upcomingEpisodes(infos: List<app.flarebelt.data.EpisodeInfoRow>, onDisk: Set<Pair<Int, Int>>, today: String, max: Int = 30) =
    infos.filter { it.season > 0 && (it.airDate.isBlank() || it.airDate > today) && (it.season to it.episode) !in onDisk }
        .distinctBy { it.season to it.episode }
        .sortedWith(compareBy({ it.season }, { it.episode }))
        .take(max)

/** «T3 E10 · La tormenta · 11 dic 2026 · en 7 días», «T3 E11 · 18 dic 2026» o «T3 E12 · Fecha a confirmar». */
fun upcomingLine(e: app.flarebelt.data.EpisodeInfoRow, today: LocalDate): String {
    val parts = arrayListOf(t(R.string.se_short, e.season, e.episode))
    if (e.name.isNotBlank()) parts += e.name
    val d = runCatching { LocalDate.parse(e.airDate) }.getOrNull()
    if (d == null) parts += t(R.string.date_tbc)
    else {
        parts += d.format(dayMonth).replace(".", "")
        val n = java.time.temporal.ChronoUnit.DAYS.between(today, d)
        parts += when {
            n <= 0L -> t(R.string.today_low)
            n == 1L -> t(R.string.tomorrow)
            else -> tp(R.plurals.in_n_days, n.toInt(), n)
        }
    }
    return parts.joinToString(" · ")
}
