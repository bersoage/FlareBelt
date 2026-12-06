package app.flarebelt.scan

import app.flarebelt.data.EpisodeInfoRow
import app.flarebelt.data.WatchRow

/*
 * Marcar en bloque (beta 26, docs/REQUISITOS.md §9). Sin Android: se prueba en JVM.
 * Cuentan los capítulos del disco y también los ya emitidos según TMDb aunque no estén (así Simkl queda completo).
 * Los especiales (temporada 0) solo cuentan si están en el disco, y nunca se mezclan con las temporadas normales.
 */

/** (temporada, capítulo) ordenados: los del disco más los emitidos hasta [today] ("aaaa-mm-dd") según TMDb. */
fun knownEpisodes(onDisk: Collection<Pair<Int, Int>>, infos: List<EpisodeInfoRow>, today: String): List<Pair<Int, Int>> =
    (onDisk + infos.filter { it.season > 0 && it.airDate.isNotBlank() && it.airDate <= today }.map { it.season to it.episode })
        .distinct().sortedWith(compareBy({ it.first }, { it.second }))

private fun sameGroup(a: Int, b: Int) = (a == 0) == (b == 0)

private fun lt(a: Pair<Int, Int>, b: Pair<Int, Int>) = a.first < b.first || (a.first == b.first && a.second < b.second)

/** Los anteriores a T[season] E[number] (temporadas de antes incluidas) que todavía no están vistos. */
fun unwatchedBefore(showKey: String, season: Int, number: Int, known: List<Pair<Int, Int>>, watches: Map<String, WatchRow>): List<String> =
    known.filter { sameGroup(it.first, season) && lt(it, season to number) }
        .map { episodeKey(showKey, it.first, it.second) }.filter { watches[it]?.watched != true }

/** Los posteriores a T[season] E[number] que están vistos (de [watches], estén o no en el disco). */
fun watchedAfter(showKey: String, season: Int, number: Int, watches: Collection<WatchRow>): List<String> =
    watches.filter { it.watched }.mapNotNull { w -> parseEpisodeKey(showKey, w.key)?.let { it to w.key } }
        .filter { (se, _) -> sameGroup(se.first, season) && lt(season to number, se) }
        .sortedWith(compareBy({ it.first.first }, { it.first.second })).map { it.second }

/** Los de una temporada que faltan marcar como vistos. */
fun unwatchedInSeason(showKey: String, season: Int, known: List<Pair<Int, Int>>, watches: Map<String, WatchRow>): List<String> =
    known.filter { it.first == season }.map { episodeKey(showKey, it.first, it.second) }.filter { watches[it]?.watched != true }

/** Los vistos de una temporada (para desmarcarla). */
fun watchedInSeason(showKey: String, season: Int, watches: Collection<WatchRow>): List<String> =
    watches.filter { it.watched && parseEpisodeKey(showKey, it.key)?.first == season }.map { it.key }

/** "Al día": todo lo emitido (sin especiales) que falta marcar. */
fun unwatchedAired(showKey: String, known: List<Pair<Int, Int>>, watches: Map<String, WatchRow>): List<String> =
    known.filter { it.first > 0 }.map { episodeKey(showKey, it.first, it.second) }.filter { watches[it]?.watched != true }

/** "t123:2:5" de la serie "t123" → (2, 5). */
fun parseEpisodeKey(showKey: String, key: String): Pair<Int, Int>? {
    if (!key.startsWith("$showKey:")) return null
    val p = key.removePrefix("$showKey:").split(':')
    if (p.size != 2) return null
    val s = p[0].toIntOrNull() ?: return null
    val e = p[1].toIntOrNull() ?: return null
    return s to e
}

/** Lo que muestra la ficha: al día si todo lo conocido (disco + emitido según TMDb, sin especiales) está visto. */
fun upToDate(showKey: String, known: List<Pair<Int, Int>>, watches: Map<String, WatchRow>): Boolean {
    val normal = known.filter { it.first > 0 }
    return normal.isNotEmpty() && normal.all { watches[episodeKey(showKey, it.first, it.second)]?.watched == true }
}
