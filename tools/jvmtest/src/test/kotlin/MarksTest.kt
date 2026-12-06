import app.flarebelt.data.EpisodeInfoRow
import app.flarebelt.data.WatchRow
import app.flarebelt.scan.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class MarksTest {
    private val today = "2026-12-06"
    private val infos = listOf(
        EpisodeInfoRow(9, 1, 1, airDate = "2024-01-01"), EpisodeInfoRow(9, 1, 2, airDate = "2024-01-08"),
        EpisodeInfoRow(9, 2, 1, airDate = "2026-11-01"), EpisodeInfoRow(9, 2, 2, airDate = "2026-12-05"),
        EpisodeInfoRow(9, 2, 3, airDate = "2026-12-12"), EpisodeInfoRow(9, 2, 4, airDate = ""),
        EpisodeInfoRow(9, 0, 1, airDate = "2023-01-01"),
    )
    private fun w(vararg keys: String) = keys.associateWith { WatchRow(it, watched = true) }

    @Test fun knownMixesDiskAndAired() {
        val k = knownEpisodes(listOf(2 to 1, 0 to 5), infos, today)
        assertEquals(listOf(0 to 5, 1 to 1, 1 to 2, 2 to 1, 2 to 2), k)
    }

    @Test fun beforeIncludesEarlierSeasonsSkipsWatchedAndSpecials() {
        val k = knownEpisodes(listOf(0 to 5), infos, today)
        assertEquals(listOf("t9:1:2", "t9:2:1"), unwatchedBefore("t9", 2, 2, k, w("t9:1:1")))
        assertEquals(emptyList(), unwatchedBefore("t9", 1, 1, k, emptyMap()))
        assertEquals(emptyList(), unwatchedBefore("t9", 0, 5, k, emptyMap()))
    }

    @Test fun afterOnlyWatchedLaterSameShow() {
        val ws = listOf(
            WatchRow("t9:1:2", watched = true), WatchRow("t9:2:1", watched = true), WatchRow("t9:2:2", watched = false),
            WatchRow("t9:0:1", watched = true), WatchRow("t90:3:1", watched = true), WatchRow("t9:10:1", watched = true),
        )
        assertEquals(listOf("t9:2:1", "t9:10:1"), watchedAfter("t9", 1, 2, ws))
    }

    @Test fun seasonAndUpToDate() {
        val k = knownEpisodes(emptyList(), infos, today)
        assertEquals(listOf("t9:2:2"), unwatchedInSeason("t9", 2, k, w("t9:2:1")))
        assertEquals(listOf("t9:2:1"), watchedInSeason("t9", 2, listOf(WatchRow("t9:2:1", watched = true), WatchRow("t9:1:1", watched = true))))
        assertEquals(listOf("t9:1:1", "t9:1:2", "t9:2:2"), unwatchedAired("t9", k, w("t9:2:1")))
        assertFalse(upToDate("t9", k, w("t9:1:1", "t9:1:2", "t9:2:1")))
        assertTrue(upToDate("t9", k, w("t9:1:1", "t9:1:2", "t9:2:1", "t9:2:2")))
        assertEquals(null, parseEpisodeKey("t9", "t90:1:1"))
    }
}
