package dev.fazepod.media

import android.view.KeyEvent.KEYCODE_MEDIA_PAUSE
import android.view.KeyEvent.KEYCODE_MEDIA_PLAY
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoPauseTest {
    private class FakePlayer : Player {
        var playing = true
        val keys = mutableListOf<Int>()
        override fun isPlaying() = playing
        override fun isRoutedTo(address: String) = true
        override fun press(key: Int) { keys += key }
    }

    private val player = FakePlayer()
    private var now = 0L
    private val pause = AutoPause(player) { now }

    private fun at(time: Long, count: Int?, playing: Boolean) {
        now = time
        player.playing = playing
        pause.update(count, resume = true)
    }

    @Test fun reportsDuringPlayerLatencyKeepTheResume() {
        at(0, 2, true)
        at(1_000, 1, true)
        at(1_200, 1, true)
        at(1_900, 1, true)
        at(4_000, 1, false)
        at(5_000, 2, false)
        assertEquals(listOf(KEYCODE_MEDIA_PAUSE, KEYCODE_MEDIA_PLAY), player.keys)
    }

    @Test fun playbackAfterTheGracePeriodBelongsToTheUser() {
        at(0, 2, true)
        at(1_000, 1, true)
        at(1_000 + PausePolicy.SETTLE, 1, true)
        at(6_000, 1, false)
        at(7_000, 2, false)
        assertEquals(listOf(KEYCODE_MEDIA_PAUSE), player.keys)
    }

    @Test fun manualPauseIsNeverResumed() {
        at(0, 2, true)
        at(1_000, 2, false)
        at(2_000, 1, false)
        at(4_000, 2, false)
        assertEquals(emptyList<Int>(), player.keys)
    }

    @Test fun resumeWindowIsBounded() {
        for ((delay, resumed) in listOf(499L to false, 500L to true, 30_000L to true, 30_001L to false)) {
            val player = FakePlayer()
            var time = 0L
            val pause = AutoPause(player) { time }
            pause.update(2, true)
            pause.update(1, true)
            player.playing = false
            time = delay
            pause.update(2, true)
            assertEquals("$delay", resumed, KEYCODE_MEDIA_PLAY in player.keys)
        }
    }

    @Test fun lostRouteForgetsThePause() {
        at(0, 2, true)
        at(1_000, 1, true)
        at(1_100, null, true)
        at(1_200, 1, false)
        at(3_000, 2, false)
        assertEquals(listOf(KEYCODE_MEDIA_PAUSE), player.keys)
    }

    /** AirPods Max may count one cup, both cups, or pass through one of two on the way. */
    @Test fun headphonesPauseWithAnyCount() {
        for ((on, off) in listOf(listOf(1) to listOf(0), listOf(2) to listOf(0), listOf(2) to listOf(1, 0))) {
            player.keys.clear()
            val worn = on.single()
            at(now + 60_000, null, false) // A new session.
            at(now + 1_000, worn, true)
            off.forEach { at(now + 100, it, player.keys.isEmpty()) }
            at(now + 3_000, worn, false)
            assertEquals("$on $off", listOf(KEYCODE_MEDIA_PAUSE, KEYCODE_MEDIA_PLAY), player.keys)
        }
    }
}
