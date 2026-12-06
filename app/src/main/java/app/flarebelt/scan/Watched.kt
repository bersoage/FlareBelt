package app.flarebelt.scan

import app.flarebelt.data.WatchRow

/**
 * Cómo terminó la reproducción (docs/REQUISITOS.md §10). API de MX Player, que JustAnotherPlayer respeta:
 * `end_by` = `playback_completion` o `user`, `position` y `duration` en ms (al terminar solo, no manda posición).
 * - Terminó solo, o llegó al umbral (90% por defecto): **vista**, sin posición.
 * - Si no: **empezada**, con la posición para retomar.
 * - Si el reproductor no devolvió nada: solo se anota que se abrió (null en [answered]).
 */
fun afterPlay(key: String, old: WatchRow?, endBy: String?, position: Long?, duration: Long?, threshold: Int, now: Long): WatchRow {
    val base = old ?: WatchRow(key)
    val dur = duration?.takeIf { it > 0 } ?: base.duration
    val done = endBy == "playback_completion" || (position != null && dur > 0 && position * 100 >= dur * threshold)
    return when {
        done -> base.copy(position = 0, duration = dur, watched = true, watchedAt = now, lastPlayed = now)
        position != null -> base.copy(position = position, duration = dur, lastPlayed = now)
        else -> base.copy(lastPlayed = now)
    }
}

/** ¿Devolvió algo útil el reproductor? */
fun answered(endBy: String?, position: Long?) = endBy != null || position != null

/** "1:02:05" o "12:05". */
fun clock(ms: Long): String {
    val s = ms / 1000
    val h = s / 3600; val m = s % 3600 / 60; val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
