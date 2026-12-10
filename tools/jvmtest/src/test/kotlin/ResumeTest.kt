import app.flarebelt.data.WatchRow
import app.flarebelt.scan.afterPlay
import kotlin.test.Test
import kotlin.test.assertEquals

/** Beta 126: vista y posición por carriles separados. */
class ResumeTest {
    private val h = 3_600_000L

    @Test fun rewatchKeepsPositionAndWatched() {
        val seen = WatchRow("m1", duration = h, watched = true, watchedAt = 1)
        val w = afterPlay("m1", seen, "user", 600_000, h, 90, 2)
        assertEquals(true, w.watched)
        assertEquals(600_000, w.position)
        assertEquals(true, w.resumable)
        assertEquals(false, w.started)
    }

    @Test fun unwatchedWithPositionIsStarted() {
        val w = WatchRow("m1", position = 600_000, duration = h)
        assertEquals(true, w.started)
        assertEquals(true, w.resumable)
    }

    @Test fun finishingClearsPosition() {
        val w = afterPlay("m1", WatchRow("m1", position = 600_000, duration = h, watched = true), "playback_completion", null, h, 90, 2)
        assertEquals(0, w.position)
        assertEquals(false, w.resumable)
    }
}
