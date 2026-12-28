package dev.fazepod.tools

import dev.fazepod.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeAudio : FinderAudio {
    var route = true
    var routed: Boolean? = true
    var focusGranted = true
    var plays = true
    var tone: Tone? = null
    var gain = 1f
    var focused = false
    var starts = 0
    var onFocusLoss: () -> Unit = {}
    var onRouteLost: () -> Unit = {}

    override fun hasRoute() = route
    override fun requestFocus(onLoss: () -> Unit): Boolean {
        focused = focusGranted
        onFocusLoss = onLoss
        return focusGranted
    }
    override fun abandonFocus() { focused = false }
    override fun play(tone: Tone, onRouteLost: () -> Unit): Boolean {
        if (!plays) return false
        starts++
        gain = 1f
        this.tone = tone
        this.onRouteLost = onRouteLost
        return true
    }
    override fun onRoute() = routed
    override fun gain(value: Float) { gain = value }
    override fun stop() { tone = null }
    override fun volume() = 0.25f
}

@OptIn(ExperimentalCoroutinesApi::class)
class EarbudFinderTest {
    private val audio = FakeAudio()
    private val state = MutableStateFlow(ears(false, false, 0))

    private fun ears(left: Boolean?, right: Boolean?, count: Int?) = AirPodsState(
        phase = ConnectionPhase.CONNECTED, model = AppleAudioModel.PRO_2_USB_C,
        ears = EarDetectionState(left, right, count),
    )

    private fun TestScope.finder() = EarbudFinder(
        audio, state, CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
    )

    private fun EarbudFinder.assertSilent() {
        assertNull(playing.value)
        assertNull(audio.tone)
        assertFalse(audio.focused)
    }

    @Test fun playsAndStops() = runTest {
        val finder = finder()
        assertEquals(FindStart.PLAYING, finder.start(EarSide.LEFT))
        assertEquals(EarSide.LEFT, finder.playing.value)
        assertTrue(audio.focused)
        assertEquals(1f, audio.gain)
        finder.stop()
        finder.assertSilent()
        finder.stop()
        finder.assertSilent()
    }

    @Test fun volumeIsOnlyReported() = runTest {
        assertEquals(0.25f, finder().volumeFraction())
    }

    @Test fun stopsAfterTheMaximumTime() = runTest {
        val finder = finder()
        finder.start(EarSide.BOTH)
        advanceTimeBy(EarbudFinder.SECONDS * 1_000L - 1)
        runCurrent()
        assertEquals(EarSide.BOTH, finder.playing.value)
        advanceTimeBy(2)
        finder.assertSilent()
    }

    @Test fun aNewStartHasItsOwnTime() = runTest {
        val finder = finder()
        finder.start(EarSide.LEFT)
        advanceTimeBy(40_000)
        finder.start(EarSide.RIGHT)
        assertEquals(2, audio.starts)
        advanceTimeBy(40_000)
        assertEquals(EarSide.RIGHT, finder.playing.value)
        advanceTimeBy(20_001)
        finder.assertSilent()
    }

    @Test fun asksWhenWornOrUnknown() = runTest {
        val finder = finder()
        for (now in listOf(ears(true, true, 2), ears(null, null, null), AirPodsState())) {
            state.value = now
            assertEquals(FindStart.NEEDS_CONFIRMATION, finder.start(EarSide.LEFT))
            finder.assertSilent()
            assertEquals(FindStart.PLAYING, finder.start(EarSide.LEFT, confirmed = true))
            finder.stop()
        }
        assertEquals(3, audio.starts)
    }

    @Test fun askingAgainStopsThePreviousTone() = runTest {
        val finder = finder()
        state.value = ears(false, true, 1)
        assertEquals(FindStart.PLAYING, finder.start(EarSide.LEFT))
        assertEquals(FindStart.NEEDS_CONFIRMATION, finder.start(EarSide.RIGHT))
        finder.assertSilent()
    }

    @Test fun missingOutputComesFirst() = runTest {
        audio.route = false
        state.value = AirPodsState()
        val finder = finder()
        assertEquals(FindStart.NO_BLUETOOTH_OUTPUT, finder.start(EarSide.LEFT))
        assertEquals(FindStart.NO_BLUETOOTH_OUTPUT, finder.start(EarSide.LEFT, confirmed = true))
        assertEquals(0, audio.starts)
    }

    @Test fun busyAudio() = runTest {
        val finder = finder()
        audio.focusGranted = false
        assertEquals(FindStart.AUDIO_BUSY, finder.start(EarSide.LEFT))
        finder.assertSilent()
        audio.focusGranted = true
        audio.plays = false
        assertEquals(FindStart.AUDIO_BUSY, finder.start(EarSide.LEFT))
        finder.assertSilent()
    }

    @Test fun neverStaysOnAnotherOutput() = runTest {
        val finder = finder()
        audio.routed = false
        assertEquals(FindStart.NO_BLUETOOTH_OUTPUT, finder.start(EarSide.LEFT))
        finder.assertSilent()
    }

    @Test fun waitsBrieflyForTheOutput() = runTest {
        val finder = finder()
        audio.routed = null
        assertEquals(FindStart.PLAYING, finder.start(EarSide.LEFT))
        advanceTimeBy(EarbudFinder.ROUTE_DELAY + 1)
        assertEquals(EarSide.LEFT, finder.playing.value)
        audio.routed = true
        advanceTimeBy(5_000)
        assertEquals(EarSide.LEFT, finder.playing.value)

        audio.routed = null
        finder.start(EarSide.LEFT)
        advanceTimeBy(EarbudFinder.ROUTE_DELAY * EarbudFinder.ROUTE_CHECKS + 1)
        finder.assertSilent()
    }

    @Test fun routeAndFocusLossStop() = runTest {
        val finder = finder()
        finder.start(EarSide.LEFT)
        audio.onRouteLost()
        finder.assertSilent()
        finder.start(EarSide.LEFT)
        audio.onFocusLoss()
        finder.assertSilent()
    }

    @Test fun lateCallbacksDoNotStopTheNextTone() = runTest {
        val finder = finder()
        finder.start(EarSide.LEFT)
        val route = audio.onRouteLost
        val focus = audio.onFocusLoss
        finder.start(EarSide.RIGHT)
        route()
        focus()
        assertEquals(EarSide.RIGHT, finder.playing.value)
    }

    @Test fun stopsWhenTheSideIsPutOn() = runTest {
        val finder = finder()
        finder.start(EarSide.LEFT)
        state.value = ears(true, false, 1)
        finder.assertSilent()
    }

    @Test fun confirmingUnknownDoesNotCoverWorn() = runTest {
        val finder = finder()
        state.value = ears(null, null, null)
        finder.start(EarSide.LEFT, confirmed = true)
        state.value = ears(null, null, 2)
        finder.assertSilent()
    }

    @Test fun confirmingWornCoversItUntilItChanges() = runTest {
        val finder = finder()
        state.value = ears(true, true, 2)
        finder.start(EarSide.BOTH, confirmed = true)
        state.value = state.value.copy(noise = NoiseControlMode.ANC)
        assertEquals(EarSide.BOTH, finder.playing.value)
        state.value = ears(false, false, 0)
        assertEquals(EarSide.BOTH, finder.playing.value)
        state.value = ears(true, false, 1)
        finder.assertSilent()
    }

    @Test fun confirmingOneWornSideDoesNotCoverTheOther() = runTest {
        val finder = finder()
        state.value = ears(true, false, 1)
        finder.start(EarSide.BOTH, confirmed = true)
        assertEquals(EarSide.BOTH, finder.playing.value)
        state.value = ears(true, true, 2)
        finder.assertSilent()
    }

    /** The earbuds may mix both channels when only one is in use. */
    @Test fun quietWhileTheOtherSideIsWorn() = runTest {
        val finder = finder()
        state.value = ears(false, true, 1)
        assertEquals(FindStart.PLAYING, finder.start(EarSide.LEFT))
        assertEquals(EarbudFinder.QUIET, audio.gain)
        state.value = ears(false, false, 0)
        assertEquals(EarbudFinder.QUIET, audio.gain)

        finder.start(EarSide.LEFT)
        assertEquals(1f, audio.gain)
        state.value = ears(false, true, 1)
        assertEquals(EarbudFinder.QUIET, audio.gain)
        assertEquals(EarSide.LEFT, finder.playing.value)
    }

    @Test fun losingTheSessionKeepsTheToneWhileTheRouteLasts() = runTest {
        val finder = finder()
        finder.start(EarSide.LEFT)
        state.value = AirPodsState()
        assertEquals(EarSide.LEFT, finder.playing.value)
        state.value = ears(null, null, 1)
        finder.assertSilent()
    }
}
