package dev.fazepod.bluetooth

import dev.fazepod.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

/** Sessions that look connected and are not, and how each one comes back. */
@OptIn(ExperimentalCoroutinesApi::class)
class RecoveryTest {
    private val settings = FakeSettings("device" to MAC)
    private val awarenessOn = "0400040009002801000000"

    private fun TestScope.controller(radio: FakeRadio) = podsController(radio, settings, FakePlayer())

    /** The first link never answers a probe. The ones that follow do. */
    private fun TestScope.connected(radio: FakeRadio): PodsController {
        val pods = controller(radio)
        pods.enable(true)
        runCurrent()
        radio.links.last().noise(2)
        runCurrent()
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        radio.next = ::livingLink
        return pods
    }

    private fun FakeRadio.failing() { next = { FakeLink().apply { endOfStream() } } }
    private fun FakeLink.count(frame: String) = sent.count { it == frame }

    @Test fun aSilentLinkReconnectsAndTheModeIsAppliedOnce() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val first = radio.links.single()
        pods.noise(NoiseControlMode.ADAPTIVE)
        advanceTimeBy(3_999)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertEquals(listOf(SUBSCRIBE, noiseFrame(4)), first.sent.takeLast(2))
        advanceTimeBy(2)
        assertEquals(ConnectionPhase.RETRYING, pods.state.value.phase)
        assertTrue(first.closed)
        assertEquals(CommandState(), pods.commands.value)

        advanceTimeBy(300)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        advanceTimeBy(501)
        val second = radio.links.last()
        assertEquals(1, second.count(noiseFrame(4)))
        assertEquals(NoiseControlMode.ADAPTIVE, pods.commands.value.noise)
        second.noise(4)
        runCurrent()
        assertEquals(NoiseControlMode.ADAPTIVE, pods.state.value.noise)
        advanceTimeBy(60_000)
        assertEquals(CommandState(), pods.commands.value)
        assertEquals(1, second.count(noiseFrame(4)))
        assertEquals(2, radio.links.size)
    }

    @Test fun aRequestNeverChasesDeadLinks() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        pods.present(true)
        pods.noise(NoiseControlMode.ADAPTIVE)
        advanceTimeBy(4_301)
        radio.links.last().answers = false
        advanceTimeBy(30_000)
        assertEquals(3, radio.links.size)
        assertEquals(2, radio.links[1].count(noiseFrame(4)))
        assertEquals(0, radio.links[2].count(noiseFrame(4)))
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertEquals(CommandState(), pods.commands.value)
    }

    @Test fun aRefusalWithoutAWordIsNotADeadLink() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.links.single().answers = true
        pods.noise(NoiseControlMode.OFF)
        advanceTimeBy(4_001)
        assertEquals(CommandState(notice = CommandNotice.OFF_NOT_CONFIRMED), pods.commands.value)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertEquals(1, radio.links.size)
    }

    @Test fun askingForTheCurrentModeAlsoFindsADeadLink() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val first = radio.links.single()
        first.answers = true
        pods.noise(NoiseControlMode.ANC)
        advanceTimeBy(4_001)
        assertEquals(CommandState(), pods.commands.value)
        assertEquals(1, radio.links.size)

        first.answers = false
        pods.noise(NoiseControlMode.ANC)
        advanceTimeBy(4_301)
        assertTrue(first.closed)
        assertEquals(2, radio.links.size)
    }

    @Test fun aBlockedWriteFreesTheNextRequest() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.links.single().apply {
            stuckWrites = true
            stuckReads = true
            stuckClose = true
        }
        pods.noise(NoiseControlMode.ADAPTIVE)
        advanceTimeBy(1_000)
        pods.noise(NoiseControlMode.TRANSPARENCY) // Waits for the write that nobody can cancel, not for ever.
        advanceTimeBy(1_900) // Write limit 1,500, close limit 1,000 and release pause 300.
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        advanceTimeBy(600)
        val second = radio.links.last()
        assertEquals(2, radio.links.size)
        assertEquals(0, second.count(noiseFrame(4)))
        assertEquals(1, second.count(noiseFrame(3)))
        second.noise(3)
        runCurrent()
        assertEquals(CommandState(), pods.commands.value)
        assertEquals(NoiseControlMode.TRANSPARENCY, pods.state.value.noise)
    }

    @Test fun theNewestRequestWinsDuringAReconnection() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.links.single().refuses = true
        pods.noise(NoiseControlMode.ADAPTIVE)
        runCurrent()
        assertEquals(ConnectionPhase.RETRYING, pods.state.value.phase)
        pods.noise(NoiseControlMode.TRANSPARENCY)
        advanceTimeBy(1_000)
        val second = radio.links.last()
        assertEquals(2, radio.links.size)
        assertEquals(0, second.count(noiseFrame(4)))
        assertEquals(1, second.count(noiseFrame(3)))
    }

    @Test fun aRequestIsDroppedWhenTheEarbudsLeaveOrTheUserStops() = runTest {
        for (stop in listOf(true, false)) {
            val radio = FakeRadio()
            val pods = connected(radio)
            radio.links.single().refuses = true
            pods.noise(NoiseControlMode.ADAPTIVE)
            runCurrent()
            if (stop) pods.disconnect() else radio.link(false)
            runCurrent()
            if (stop) pods.enable(true) else radio.link(true)
            advanceTimeBy(5_000)
            assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
            assertEquals(0, radio.links.last().count(noiseFrame(4)))
        }
    }

    @Test fun anUnansweredSettingChecksTheLinkFirst() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val first = radio.links.single()
        pods.awareness(true)
        advanceTimeBy(4_999) // Two seconds for the setting and two probes.
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertEquals(true, pods.commands.value.awareness)
        assertEquals(3, first.count(SUBSCRIBE)) // Startup, probe and startup again.
        advanceTimeBy(2)
        assertTrue(first.closed)
        advanceTimeBy(801)
        assertEquals(1, radio.links.last().count(awarenessOn))
        advanceTimeBy(20_000)
        assertEquals(2, radio.links.size)
        assertEquals(1, radio.links.last().count(awarenessOn))
        assertEquals(CommandState(awareness = true), pods.commands.value)
    }

    @Test fun recoverOnlyProbesAfterALongSilence() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val link = radio.links.single()
        link.answers = true
        advanceTimeBy(29_000)
        pods.recover()
        runCurrent()
        assertEquals(1, link.count(SUBSCRIBE))
        advanceTimeBy(1_000)
        repeat(3) { pods.recover() }
        runCurrent()
        assertEquals(2, link.count(SUBSCRIBE))
        advanceTimeBy(20_000)
        pods.recover() // The answer counts as traffic.
        advanceTimeBy(5_000)
        assertEquals(2, link.count(SUBSCRIBE))
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertEquals(1, radio.links.size)
    }

    @Test fun recoverReplacesADeadLinkOnce() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val first = radio.links.single()
        advanceTimeBy(1_200_000)
        repeat(2) { pods.recover() }
        advanceTimeBy(2_999)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        pods.recover()
        advanceTimeBy(2)
        assertTrue(first.closed)
        assertEquals(3, first.count(SUBSCRIBE))
        advanceTimeBy(300)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        advanceTimeBy(20_000)
        assertEquals(2, radio.links.size)
        val log = pods.diagnostics.events.replayCache.map { it.detail }
        assertTrue("Probe: user is back, last RX 1200 s ago" in log)
        assertTrue("Reconnect: probe unanswered, last RX 1203 s ago" in log)
    }

    @Test fun aProbeOfAnOldSessionLeavesTheNewOneAlone() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        advanceTimeBy(60_000)
        pods.recover()
        advanceTimeBy(500)
        radio.links.single().endOfStream() // Closes on its own in the middle of the probe.
        runCurrent()
        pods.visible(true)
        runCurrent()
        assertEquals(2, radio.links.size)
        advanceTimeBy(10_000)
        assertEquals(2, radio.links.size)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
    }

    @Test fun recoverWakesARetryOnlyWhileTheEarbudsAreInUse() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.failing()
        radio.links.single().endOfStream()
        advanceTimeBy(120_000)
        assertEquals(1, radio.links.size) // Hidden and without presence.
        pods.recover()
        runCurrent()
        assertEquals(1, radio.links.size)
        radio.linked = true
        repeat(3) {
            pods.recover()
            runCurrent()
        }
        assertEquals(2, radio.links.size)
        advanceTimeBy(10_000)
        radio.next = ::livingLink
        pods.recover()
        runCurrent()
        assertEquals(3, radio.links.size)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
    }

    @Test fun recoverWorksAfterAMissedConnectionEvent() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.link(false)
        runCurrent()
        pods.recover()
        advanceTimeBy(1_000)
        assertEquals(1, radio.links.size)
        radio.linked = true
        pods.recover()
        advanceTimeBy(301)
        assertEquals(2, radio.links.size)
        radio.link(true) // The late event does not cut the session.
        runCurrent()
        assertEquals(2, radio.links.size)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
    }

    @Test fun recoverRespectsStopAndBluetoothOff() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.linked = true
        pods.disconnect()
        runCurrent()
        pods.recover()
        advanceTimeBy(20_000)
        assertEquals(1, radio.links.size)
        pods.enable(true) // What the app does when it returns, followed by the same call.
        pods.recover()
        advanceTimeBy(1_000)
        assertEquals(2, radio.links.size)

        radio.powered.value = false
        runCurrent()
        pods.recover()
        advanceTimeBy(20_000)
        assertEquals(2, radio.links.size)
        assertEquals(ConnectionPhase.BLUETOOTH_OFF, pods.state.value.phase)
    }

    @Test fun recoverStartsAFreshProcess() = runTest {
        val radio = FakeRadio().apply { next = ::livingLink }
        val pods = controller(radio)
        pods.recover()
        runCurrent()
        assertTrue(radio.links.isEmpty())
        radio.linked = true
        pods.recover()
        runCurrent()
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
    }

    @Test fun onlyTheUserOverridesAVerdict() = runTest {
        val radio = FakeRadio().apply {
            linked = true
            next = { throw UnsupportedOperationException() }
        }
        val pods = controller(radio)
        pods.enable(true)
        runCurrent()
        pods.recover()
        runCurrent()
        assertEquals(1, radio.opened.size)
        pods.reconnect()
        advanceTimeBy(301)
        assertEquals(2, radio.opened.size)
        assertEquals(ConnectionPhase.UNSUPPORTED, pods.state.value.phase)
        advanceTimeBy(60_000)
        pods.recover()
        advanceTimeBy(60_000)
        assertEquals(2, radio.opened.size)
        advanceTimeBy(DeviceStore.COOL_DOWN)
        pods.recover()
        runCurrent()
        assertEquals(3, radio.opened.size)

        radio.next = ::livingLink
        pods.reconnect()
        advanceTimeBy(301)
        assertEquals(TransportCapabilities.FullAapControl, pods.capabilities.value)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
    }

    @Test fun reconnectReplacesAHealthySessionAndKeepsTheCase() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.links.single().report(CASE)
        runCurrent()
        pods.reconnect()
        pods.reconnect() // A double tap.
        runCurrent()
        assertTrue(radio.links.single().closed)
        assertEquals(ConnectionPhase.CONNECTING, pods.state.value.phase)
        advanceTimeBy(301)
        assertEquals(2, radio.links.size)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertEquals(BatteryLevel(64, null, false), pods.state.value.caseBattery)
        assertTrue(pods.state.value.caseRemembered)
    }

    @Test fun reconnectStartsAgainAfterStopWithoutTheOldCase() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.links.single().report(CASE)
        runCurrent()
        pods.disconnect()
        runCurrent()
        assertEquals(AirPodsState(), pods.state.value)
        pods.reconnect()
        runCurrent()
        assertEquals(2, radio.links.size)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertNull(pods.state.value.caseBattery)
    }

    @Test fun needsReconnectDoesNotFlicker() = runTest {
        val radio = FakeRadio().apply { linked = true }
        val pods = controller(radio)
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { pods.needsReconnect.collect { seen += it } }
        pods.present(true)
        advanceTimeBy(3_000) // A slow but normal connection.
        radio.links.single().noise(2)
        advanceTimeBy(20_000)
        radio.next = ::livingLink
        radio.links.single().refuses = true
        pods.noise(NoiseControlMode.ADAPTIVE) // A dead link that comes back at once.
        advanceTimeBy(20_000)
        assertEquals(2, radio.links.size)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertEquals(listOf(false), seen)

        radio.failing()
        radio.links.last().endOfStream()
        advanceTimeBy(5_999)
        assertEquals(listOf(false), seen)
        advanceTimeBy(30_000) // Set through every retry.
        assertEquals(listOf(false, true), seen)
        radio.next = ::livingLink
        pods.reconnect()
        advanceTimeBy(301)
        assertEquals(listOf(false, true, false), seen)
    }

    @Test fun needsReconnectFollowsTheEarbuds() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        pods.disconnect()
        advanceTimeBy(20_000)
        assertFalse(pods.needsReconnect.value) // The audio is not in the earbuds.
        radio.linked = true
        radio.pairs.tryEmit(MAC to true)
        advanceTimeBy(6_001)
        assertTrue(pods.needsReconnect.value)
        radio.pairs.tryEmit(OTHER to false)
        runCurrent()
        assertTrue(pods.needsReconnect.value)
        radio.pairs.tryEmit(MAC to false)
        runCurrent()
        assertFalse(pods.needsReconnect.value)
    }
}
