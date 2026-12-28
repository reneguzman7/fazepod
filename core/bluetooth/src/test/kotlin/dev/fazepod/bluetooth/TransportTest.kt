package dev.fazepod.bluetooth

import android.bluetooth.BluetoothDevice
import dev.fazepod.model.*
import dev.fazepod.model.ConnectionPhase.*
import dev.fazepod.protocol.ProtocolEvent
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TransportTest {
    private val settings = FakeSettings()
    private val blocked = TransportCapabilities.BleOnly(UnsupportedReason.API_BLOCKED)
    private val rejected = TransportCapabilities.BleOnly(UnsupportedReason.STACK_REJECTED)

    private fun TestScope.newStore(build: String = "build") = DeviceStore(settings, build) { testScheduler.currentTime }

    private fun TestScope.transport(radio: FakeRadio, store: DeviceStore = newStore()) = ClassicL2capTransport(
        radio, Diagnostics(), store, StandardTestDispatcher(testScheduler), { 0L }, { testScheduler.currentTime },
    )

    private fun TestScope.start(transport: ClassicL2capTransport): Job =
        backgroundScope.launch { transport.runSession(MAC) }.also { runCurrent() }

    @Test fun recoversWhenBluetoothIsEnabledAfterLaunch() = runTest {
        val radio = FakeRadio(on = false)
        val transport = transport(radio)
        start(transport)
        assertEquals(BLUETOOTH_OFF, transport.state.value.phase)
        assertTrue(radio.links.isEmpty())

        radio.powered.value = true
        runCurrent()
        radio.links.single().noise(2)
        runCurrent()
        assertEquals(CONNECTED, transport.state.value.phase)

        radio.powered.value = false
        runCurrent()
        assertEquals(AirPodsState(phase = BLUETOOTH_OFF), transport.state.value)
        assertTrue(radio.links.single().closed)

        radio.powered.value = true
        runCurrent()
        assertEquals(2, radio.links.size)
    }

    @Test fun repeatedAclConnectionKeepsHealthySession() = runTest {
        val radio = FakeRadio()
        val transport = transport(radio)
        start(transport)
        radio.links.single().noise(2)
        runCurrent()
        radio.link(true)
        advanceTimeBy(5_000)
        assertEquals(CONNECTED, transport.state.value.phase)
        assertFalse(radio.links.single().closed)
        assertEquals(1, radio.confirmed)

        radio.link(false)
        runCurrent()
        assertEquals(AirPodsState(), transport.state.value)
        assertTrue(radio.links.single().closed)
        radio.link(true)
        runCurrent()
        assertEquals(2, radio.links.size)
    }

    @Test fun aclBroadcastsAreFiltered() {
        val up = BluetoothDevice.ACTION_ACL_CONNECTED
        val down = BluetoothDevice.ACTION_ACL_DISCONNECTED
        val classic = BluetoothDevice.TRANSPORT_BREDR
        val unnamed = BluetoothDevice.TRANSPORT_AUTO // Android 12 does not say.
        assertEquals(AclChange.UP, classicLinkChange(up, MAC, MAC, classic))
        assertEquals(AclChange.DOWN, classicLinkChange(down, MAC.lowercase(), MAC, classic))
        assertEquals(AclChange.UP, classicLinkChange(up, MAC, MAC, unnamed))
        assertEquals(AclChange.MAYBE_DOWN, classicLinkChange(down, MAC, MAC, unnamed))
        assertNull(classicLinkChange(up, MAC, MAC, BluetoothDevice.TRANSPORT_LE))
        assertNull(classicLinkChange(down, MAC, MAC, BluetoothDevice.TRANSPORT_LE))
        assertNull(classicLinkChange(down, "11:22:33:44:55:66", MAC, classic))
        assertNull(classicLinkChange(down, null, MAC, classic))
        assertNull(classicLinkChange("other", MAC, MAC, classic))
    }

    @Test fun disconnectingStopsTheScanAndDropsItsReadings() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink { awaitCancellation() } } }
        val transport = transport(radio)
        transport.visible.value = true
        start(transport)
        assertEquals(1, radio.scanning)
        radio.readings.tryEmit("rpa" to nearby)
        runCurrent()
        radio.link(false)
        runCurrent()
        assertEquals(0, radio.scanning)
        assertEquals(AirPodsState(), transport.state.value)
        advanceTimeBy(10_000)
        assertEquals(AirPodsState(), transport.state.value)
    }

    @Test fun cancellingTheSessionStopsTheScan() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink { awaitCancellation() } } }
        val transport = transport(radio)
        transport.visible.value = true
        val session = start(transport)
        radio.readings.tryEmit("rpa" to nearby)
        runCurrent()
        session.cancel()
        runCurrent()
        assertEquals(0, radio.scanning)
        assertTrue(radio.links.single().closed)
        advanceTimeBy(10_000)
        assertEquals(AirPodsState(), transport.state.value)
    }

    @Test fun immediateCloseIsReportedAtOnce() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink().apply { endOfStream() } } }
        val transport = transport(radio)
        start(transport)
        assertEquals(0L, testScheduler.currentTime)
        assertEquals(RETRYING, transport.state.value.phase)
        assertEquals(LinkFailure.SOCKET_CLOSED, transport.state.value.failure)
        assertTrue(radio.links.single().closed)
    }

    @Test fun rejectedConnectionIsNotATimeout() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink { throw IOException("refused") } } }
        val transport = transport(radio)
        start(transport)
        assertEquals(LinkFailure.SOCKET_CLOSED, transport.state.value.failure)
    }

    @Test fun silentLinkTimesOutAfterEightSeconds() = runTest {
        val radio = FakeRadio()
        val transport = transport(radio)
        start(transport)
        advanceTimeBy(7_999)
        assertEquals(CONNECTING, transport.state.value.phase)
        assertEquals(6, radio.links.single().sent.size) // Startup sequence, repeated once.
        advanceTimeBy(2)
        assertEquals(RETRYING, transport.state.value.phase)
        assertEquals(LinkFailure.HANDSHAKE_TIMEOUT, transport.state.value.failure)
    }

    @Test fun unsupportedApiKeepsBleReadings() = runTest {
        val radio = FakeRadio().apply { next = { throw UnsupportedOperationException() } }
        val transport = transport(radio)
        transport.visible.value = true
        start(transport)
        assertEquals(UNSUPPORTED, transport.state.value.phase)
        assertEquals(LinkFailure.UNSUPPORTED_API, transport.state.value.failure)
        advanceTimeBy(30_500) // First window, pause, second window.
        assertEquals(1, radio.scanning)
        radio.readings.tryEmit("rpa" to nearby)
        advanceTimeBy(6_000)
        assertEquals(nearby.left, transport.state.value.left)
        assertEquals(UNSUPPORTED, transport.state.value.phase)
        assertEquals(LinkFailure.UNSUPPORTED_API, transport.state.value.failure)
    }

    @Test fun retriesNeedAVisibleAppOrANewConnection() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink().apply { endOfStream() } } }
        val transport = transport(radio)
        start(transport)
        advanceTimeBy(120_000)
        assertEquals(1, radio.links.size)
        radio.link(true)
        runCurrent()
        assertEquals(2, radio.links.size)
        advanceTimeBy(120_000)
        assertEquals(2, radio.links.size)
        transport.visible.value = true
        runCurrent()
        assertEquals(3, radio.links.size)
    }

    @Test fun missingPermissionOpensNothing() = runTest {
        val radio = FakeRadio().apply { permitted = false }
        val transport = transport(radio)
        start(transport)
        assertEquals(DISCONNECTED, transport.state.value.phase)
        assertTrue(radio.links.isEmpty())
        assertEquals(0, radio.scanning)
    }

    @Test fun bleNamesTheOnlyWornEarbud() = runTest {
        val radio = FakeRadio()
        val transport = transport(radio)
        transport.visible.value = true
        start(transport)
        val link = radio.links.single()
        link.worn(0, 0)
        runCurrent()
        assertEquals(EarDetectionState(true, true, 2), transport.state.value.ears)
        assertEquals(0, radio.scanning)

        link.worn(0, 1)
        runCurrent()
        assertEquals(EarDetectionState(null, null, 1), transport.state.value.ears)
        assertEquals(1, radio.scanning)
        radio.readings.tryEmit("rpa" to nearby)
        advanceTimeBy(6_001)
        assertEquals(EarDetectionState(true, false, 1), transport.state.value.ears)
        assertNull(transport.state.value.left) // BLE must not add battery estimates to a confirmed session.
        assertEquals(0, radio.scanning)

        link.worn(1, 1)
        runCurrent()
        assertEquals(EarDetectionState(false, false, 0), transport.state.value.ears)
    }

    @Test fun hiddenAppNeitherScansNorRetriesOften() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink { throw IOException("refused") } } }
        val transport = transport(radio)
        transport.present.value = true
        start(transport)
        assertEquals(0, radio.scanning)
        advanceTimeBy(3_600_000)
        assertTrue("${radio.links.size}", radio.links.size in 10..16)

        val before = radio.links.size
        transport.visible.value = true // Opening the app does not wait for the backoff.
        runCurrent()
        assertEquals(before + 1, radio.links.size)
        assertEquals(1, radio.scanning)
    }

    private fun TestScope.reopen(transport: ClassicL2capTransport) {
        transport.visible.value = false
        runCurrent()
        transport.visible.value = true
        runCurrent()
    }

    @Test fun blockedApiIsTriedOnceAndOnlyAgainWhenTheAppOpensLater() = runTest {
        val radio = FakeRadio().apply { next = { throw UnsupportedOperationException() } }
        val transport = transport(radio)
        transport.visible.value = true
        start(transport)
        assertEquals(blocked, transport.capabilities.value)
        advanceTimeBy(10_000)
        reopen(transport) // Still within the cool-down.
        transport.retry()
        radio.link(true)
        advanceTimeBy(DeviceStore.COOL_DOWN * 4)
        assertEquals(1, radio.opened.size)

        reopen(transport)
        assertEquals(2, radio.opened.size)
        advanceTimeBy(10_000)
        reopen(transport)
        assertEquals(2, radio.opened.size)
        assertEquals(UNSUPPORTED, transport.state.value.phase)
    }

    @Test fun repeatedRefusalsWhileConnectedStopTheRetries() = runTest {
        val radio = FakeRadio().apply {
            linked = true
            next = { FakeLink { throw IOException("refused") } }
        }
        val transport = transport(radio)
        transport.visible.value = true
        start(transport)
        advanceTimeBy(35_000)
        assertEquals(4, radio.opened.size)
        assertEquals(TransportCapabilities.Unknown, transport.capabilities.value)
        assertEquals(RETRYING, transport.state.value.phase)
        advanceTimeBy(25_000)
        assertEquals(5, radio.opened.size)
        assertEquals(rejected, transport.capabilities.value)
        assertEquals(UNSUPPORTED, transport.state.value.phase)

        transport.visible.value = false
        transport.present.value = true
        advanceTimeBy(DeviceStore.COOL_DOWN * 4)
        assertEquals(5, radio.opened.size)
        assertEquals(0, radio.scanning)
        reopen(transport) // One attempt, not five.
        assertEquals(6, radio.opened.size)
        advanceTimeBy(DeviceStore.COOL_DOWN * 4)
        assertEquals(6, radio.opened.size)
    }

    @Test fun refusalsWithoutAConnectionSayNothingAboutThePhone() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink { throw IOException("page timeout") } } }
        val transport = transport(radio)
        transport.visible.value = true
        start(transport)
        advanceTimeBy(3_600_000)
        assertTrue("${radio.opened.size}", radio.opened.size > 10)
        assertEquals(TransportCapabilities.Unknown, transport.capabilities.value)
    }

    @Test fun oneSilentHandshakeIsTolerated() = runTest {
        val radio = FakeRadio().apply { linked = true }
        val transport = transport(radio)
        transport.visible.value = true
        start(transport)
        advanceTimeBy(8_001)
        assertEquals(LinkFailure.HANDSHAKE_TIMEOUT, transport.state.value.failure)
        assertEquals(TransportCapabilities.Unknown, transport.capabilities.value)
        advanceTimeBy(1_001)
        radio.links.last().noise(2)
        runCurrent()
        assertEquals(2, radio.links.size)
        assertEquals(CONNECTED, transport.state.value.phase)
        assertEquals(TransportCapabilities.FullAapControl, transport.capabilities.value)

        // Later failures never take back what this phone has already done.
        radio.next = { FakeLink { throw IOException("refused") } }
        radio.links.last().endOfStream()
        advanceTimeBy(3_600_000)
        assertTrue("${radio.opened.size}", radio.opened.size > 10)
        assertEquals(TransportCapabilities.FullAapControl, transport.capabilities.value)
        radio.link(false)
        runCurrent()
        assertEquals(DISCONNECTED, transport.state.value.phase)
        assertEquals(TransportCapabilities.FullAapControl, transport.capabilities.value)
    }

    @Test fun verdictSurvivesARestartButNotAnAndroidUpdate() = runTest {
        val refusing = FakeRadio().apply { next = { throw UnsupportedOperationException() } }
        val first = start(transport(refusing))
        assertEquals(1, refusing.opened.size)
        first.cancel()
        runCurrent()

        val radio = FakeRadio()
        val restarted = transport(radio)
        val second = start(restarted)
        assertEquals(blocked, restarted.capabilities.value)
        assertEquals(UNSUPPORTED, restarted.state.value.phase)
        assertEquals(0, radio.scanning)
        restarted.visible.value = true
        runCurrent()
        assertEquals(1, radio.scanning)
        assertTrue(radio.opened.isEmpty())
        second.cancel()
        runCurrent()

        val updated = transport(radio, newStore("newer build"))
        start(updated)
        assertEquals(1, radio.opened.size)
        assertEquals(TransportCapabilities.Unknown, updated.capabilities.value)
    }

    @Test fun identityAloneDoesNotConfirmTheSession() = runTest {
        val radio = FakeRadio()
        val store = newStore().apply { remember(MAC) }
        val transport = transport(radio, store)
        start(transport)
        val link = radio.links.single()
        link.report(identity("A3048"))
        advanceTimeBy(1_600)
        assertEquals(CONNECTING, transport.state.value.phase)
        assertEquals(TransportCapabilities.Unknown, transport.capabilities.value)
        assertEquals(6, link.sent.size) // The startup sequence was still repeated.
        assertEquals(AppleAudioModel.PRO_2_USB_C, store.device(MAC)?.model)

        link.worn(0, 0)
        runCurrent()
        assertEquals(CONNECTED, transport.state.value.phase)
        assertEquals(AppleAudioModel.PRO_2_USB_C, transport.state.value.model) // Not lost on the way.
        assertEquals(TransportCapabilities.FullAapControl, transport.capabilities.value)
    }

    @Test fun identityWithoutReportsTimesOut() = runTest {
        val radio = FakeRadio()
        val transport = transport(radio)
        start(transport)
        radio.links.single().report(identity("A3048"))
        advanceTimeBy(8_001)
        assertEquals(LinkFailure.HANDSHAKE_TIMEOUT, transport.state.value.failure)
        assertEquals(TransportCapabilities.Unknown, transport.capabilities.value)
    }

    @Test fun unnamedDisconnectionOnlyCountsWhenTheSocketCloses() = runTest {
        val radio = FakeRadio()
        val transport = transport(radio)
        start(transport)
        radio.links.single().noise(2)
        runCurrent()
        radio.acl.tryEmit(AclChange.MAYBE_DOWN)
        advanceTimeBy(5_000)
        assertEquals(CONNECTED, transport.state.value.phase)
        assertEquals(1, radio.links.size)

        radio.acl.tryEmit(AclChange.MAYBE_DOWN)
        runCurrent()
        radio.links.single().endOfStream()
        runCurrent()
        assertEquals(AirPodsState(), transport.state.value)
        radio.link(true)
        runCurrent()
        assertEquals(2, radio.links.size)
    }

    @Test fun aBlockedWriteIsGivenUpAndTheNextSessionWorks() = runTest {
        val radio = FakeRadio().apply { next = ::livingLink }
        val transport = transport(radio)
        start(transport)
        assertEquals(CONNECTED, transport.state.value.phase)
        val first = radio.links.single().apply {
            stuckWrites = true
            stuckReads = true
        }
        val command = backgroundScope.launch { transport.setNoise(NoiseControlMode.ANC) }
        val queued = backgroundScope.launch { transport.setAwareness(true) }
        advanceTimeBy(1_499)
        assertFalse(command.isCompleted)
        advanceTimeBy(2)
        assertTrue(command.isCompleted)
        assertTrue(queued.isCompleted)
        assertTrue(first.closed)
        assertEquals(RETRYING, transport.state.value.phase)
        assertEquals(LinkFailure.SOCKET_CLOSED, transport.state.value.failure)

        advanceTimeBy(300) // Also without a visible app, because someone just asked for something.
        assertEquals(2, radio.links.size)
        assertEquals(CONNECTED, transport.state.value.phase)
        transport.setNoise(NoiseControlMode.ANC)
        assertEquals(noiseFrame(2), radio.links.last().sent.last())
    }

    @Test fun aCancelledCallerStillGivesUpABlockedWrite() = runTest {
        val radio = FakeRadio().apply { next = ::livingLink }
        val transport = transport(radio)
        start(transport)
        radio.links.single().stuckWrites = true
        val command = backgroundScope.launch { transport.setNoise(NoiseControlMode.ANC) }
        runCurrent()
        command.cancel()
        advanceTimeBy(1_501)
        assertTrue(command.isCompleted)
        assertTrue(radio.links.first().closed)
    }

    @Test fun aBlockedCloseDoesNotHoldTheNextSession() = runTest {
        val radio = FakeRadio().apply { next = ::livingLink }
        val transport = transport(radio)
        val session = start(transport)
        radio.links.single().apply {
            refuses = true
            stuckReads = true
            stuckClose = true
        }
        transport.setNoise(NoiseControlMode.ANC)
        advanceTimeBy(1_301) // Close limit and release pause.
        assertEquals(2, radio.links.size)
        assertEquals(CONNECTED, transport.state.value.phase)

        radio.links.last().apply {
            stuckReads = true
            stuckClose = true
        }
        session.cancel() // Stopping is bounded too.
        advanceTimeBy(1_001)
        assertTrue(session.isCompleted)
        assertEquals(AirPodsState(), transport.state.value)
    }

    @Test fun deadSessionsBackOffAfterOneQuickRetry() = runTest {
        var openedAt = 0L
        val radio = FakeRadio().apply {
            next = {
                openedAt = testScheduler.currentTime
                livingLink()
            }
        }
        val transport = transport(radio)
        transport.present.value = true
        start(transport)
        suspend fun retryAfterFailure(): Long {
            assertEquals(CONNECTED, transport.state.value.phase)
            val before = radio.links.size
            val failedAt = testScheduler.currentTime
            radio.links.last().refuses = true
            transport.setNoise(NoiseControlMode.ANC)
            while (radio.links.size == before) advanceTimeBy(100)
            runCurrent()
            return openedAt - failedAt
        }
        assertEquals(listOf(300L, 1_000L, 2_000L, 4_000L, 8_000L), List(5) { retryAfterFailure() })
        advanceTimeBy(60_000)
        assertEquals(listOf(300L, 1_000L), List(2) { retryAfterFailure() })
    }

    @Test fun aWriteThatBlocksDuringTheHandshakeDoesNotHurry() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink().apply { stuckWrites = true } } }
        val transport = transport(radio)
        transport.present.value = true
        start(transport)
        advanceTimeBy(1_501)
        assertEquals(RETRYING, transport.state.value.phase)
        advanceTimeBy(900)
        assertEquals(1, radio.links.size)
        advanceTimeBy(200)
        assertEquals(2, radio.links.size)
    }

    @Test fun theCaseIsRememberedAcrossADeadLinkOnly() = runTest {
        val radio = FakeRadio().apply { next = ::livingLink }
        val transport = transport(radio)
        start(transport)
        val remembered = BatteryLevel(64, null, false)
        suspend fun breakLink() {
            radio.links.last().refuses = true
            transport.setNoise(NoiseControlMode.ANC)
            advanceTimeBy(301)
            assertEquals(CONNECTED, transport.state.value.phase)
        }
        radio.links.last().report(CASE)
        runCurrent()
        assertEquals(BatteryLevel(64, false, false), transport.state.value.caseBattery)
        breakLink()
        assertEquals(2, radio.links.size)
        assertEquals(remembered, transport.state.value.caseBattery)
        assertTrue(transport.state.value.caseRemembered)

        radio.link(false)
        runCurrent()
        assertEquals(AirPodsState(), transport.state.value)
        radio.link(true)
        runCurrent()
        assertEquals(CONNECTED, transport.state.value.phase)
        assertNull(transport.state.value.caseBattery)

        radio.links.last().report(CASE)
        runCurrent()
        radio.powered.value = false
        runCurrent()
        radio.powered.value = true
        runCurrent()
        assertEquals(CONNECTED, transport.state.value.phase)
        assertNull(transport.state.value.caseBattery)
    }

    private fun headphones() = ProtocolEvent.Proximity(
        AppleAudioModel.MAX_USB_C, null, null, null, null, EarDetectionState(left = true, right = true),
        BatteryLevel(50, null, true),
    )

    @Test fun otherModelsNearbyAreNotAmbiguous() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink { awaitCancellation() } } }
        val store = newStore().apply {
            remember(MAC)
            identified(MAC, AppleAudioModel.MAX_USB_C)
        }
        val transport = transport(radio, store)
        transport.visible.value = true
        start(transport)
        radio.readings.tryEmit("theirs" to nearby)
        radio.readings.tryEmit("mine" to headphones())
        advanceTimeBy(6_001)
        assertEquals(AppleAudioModel.MAX_USB_C, transport.state.value.model)
        assertEquals(50, transport.state.value.single?.percent)
    }

    @Test fun someoneElsesModelIsNeverShownButAWrongGuessIsCorrected() = runTest {
        for (certain in listOf(true, false)) {
            settings.values.clear()
            val radio = FakeRadio().apply { next = { FakeLink { awaitCancellation() } } }
            val store = newStore().apply {
                remember(MAC)
                if (certain) identified(MAC, AppleAudioModel.MAX_USB_C) else guessed(MAC, AppleAudioModel.MAX_USB_C)
            }
            val transport = transport(radio, store)
            transport.visible.value = true
            val session = start(transport)
            radio.readings.tryEmit("rpa" to nearby)
            advanceTimeBy(6_001)
            val expected = if (certain) AppleAudioModel.MAX_USB_C else AppleAudioModel.PRO_2_USB_C
            assertEquals(expected, store.device(MAC)?.model)
            assertEquals(if (certain) null else nearby.left, transport.state.value.left)
            session.cancel()
            runCurrent()
        }
    }

    @Test fun headphonesNeverScanForAMissingEarbud() = runTest {
        val radio = FakeRadio()
        val store = newStore().apply {
            remember(MAC)
            identified(MAC, AppleAudioModel.MAX_LIGHTNING)
        }
        val transport = transport(radio, store)
        start(transport)
        radio.links.single().worn(0, 0)
        runCurrent()
        transport.visible.value = true
        radio.links.single().worn(0, 1)
        runCurrent()
        assertEquals(1, transport.state.value.ears.wornCount)
        assertEquals(0, radio.scanning)
    }
}
