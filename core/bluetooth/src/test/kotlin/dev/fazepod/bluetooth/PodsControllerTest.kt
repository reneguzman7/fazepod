package dev.fazepod.bluetooth

import android.view.KeyEvent
import dev.fazepod.media.AutoPause
import dev.fazepod.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.podsController(radio: FakeRadio, settings: FakeSettings, player: FakePlayer): PodsController {
    val log = Diagnostics()
    val clock = { testScheduler.currentTime }
    val store = DeviceStore(settings, "build", clock)
    return PodsController(
        settings, store, radio, player, log,
        CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
        ClassicL2capTransport(radio, log, store, StandardTestDispatcher(testScheduler), { 0L }, clock),
        AutoPause(player, clock), clock,
    ).also { runCurrent() }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PodsControllerTest {
    private val player = FakePlayer()
    private val settings = FakeSettings("device" to MAC)

    private fun TestScope.controller(radio: FakeRadio) = podsController(radio, settings, player)

    private fun TestScope.connected(radio: FakeRadio): PodsController {
        val pods = controller(radio)
        pods.enable(true)
        runCurrent()
        radio.links.last().noise(2)
        runCurrent()
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        return pods
    }

    @Test fun nothingStartsWithoutPermissionOrDevice() = runTest {
        val radio = FakeRadio()
        controller(radio)
        assertTrue(radio.links.isEmpty())
        settings.values.remove("device")
        val pods = controller(radio)
        pods.enable(true)
        runCurrent()
        assertTrue(radio.links.isEmpty())
        pods.choose(MAC)
        runCurrent()
        assertEquals(1, radio.links.size)
        assertEquals(MAC, settings.values["device"])
    }

    @Test fun bluetoothOffAtLaunchRecovers() = runTest {
        val radio = FakeRadio(on = false)
        val pods = controller(radio)
        pods.enable(true)
        runCurrent()
        assertEquals(ConnectionPhase.BLUETOOTH_OFF, pods.state.value.phase)
        radio.powered.value = true
        runCurrent()
        radio.links.single().noise(3)
        runCurrent()
        assertEquals(NoiseControlMode.TRANSPARENCY, pods.state.value.noise)
    }

    @Test fun repeatedAclEventKeepsSession() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.link(true)
        runCurrent()
        assertEquals(1, radio.links.size)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
    }

    @Test fun immediateCloseReachesTheState() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink().apply { endOfStream() } } }
        val pods = controller(radio)
        pods.enable(true)
        runCurrent()
        assertEquals(LinkFailure.SOCKET_CLOSED, pods.state.value.failure)
    }

    @Test fun autoPauseSurvivesReportsDuringPlayerLatency() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        pods.autoPause(true)
        pods.autoResume(true)
        player.playing = true
        radio.links.single().worn(0, 0)
        runCurrent()
        radio.links.single().worn(0, 1)
        runCurrent()
        assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_PAUSE), player.keys)
        // A battery or mode report arrives while the player still claims to be playing.
        advanceTimeBy(300)
        radio.links.single().noise(4)
        runCurrent()
        player.playing = false
        advanceTimeBy(3_000)
        radio.links.single().worn(0, 0)
        runCurrent()
        assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY), player.keys)
    }

    @Test fun rejectedModeRevertsWithANotice() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val link = radio.links.single()
        pods.noise(NoiseControlMode.OFF)
        runCurrent()
        assertEquals("0400040009003401000000", link.sent.last()) // Allow Off first.
        advanceTimeBy(301)
        assertEquals("0400040009000d01000000", link.sent.last())
        link.noise(2) // The earbuds answer with the mode they keep.
        advanceTimeBy(3_600)
        assertEquals(NoiseControlMode.OFF, pods.commands.value.noise) // Second attempt.
        advanceTimeBy(200)
        assertEquals(CommandState(notice = CommandNotice.OFF_NOT_CONFIRMED), pods.commands.value)
        assertEquals(NoiseControlMode.ANC, pods.state.value.noise)
        advanceTimeBy(5_001)
        assertEquals(CommandState(), pods.commands.value)
        assertEquals(1, radio.links.size) // An answer, even a refusal, means that the link works.
        assertEquals(1, link.sent.count { it == SUBSCRIBE })
    }

    @Test fun passingAnswerIsNotARejection() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        pods.noise(NoiseControlMode.ADAPTIVE)
        runCurrent()
        radio.links.single().noise(3)
        advanceTimeBy(800)
        radio.links.single().noise(4)
        runCurrent()
        assertEquals(CommandState(), pods.commands.value)
        assertEquals(NoiseControlMode.ADAPTIVE, pods.state.value.noise)
    }

    @Test fun confirmedCommandsLeaveNoNotice() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        pods.noise(NoiseControlMode.OFF)
        advanceTimeBy(500)
        pods.noise(NoiseControlMode.ADAPTIVE) // The first request must not time out later.
        pods.awareness(true)
        runCurrent()
        assertEquals(CommandState(NoiseControlMode.ADAPTIVE, true), pods.commands.value)
        radio.links.single().noise(4)
        radio.links.single().report("0400040009002801000000")
        runCurrent()
        assertEquals(CommandState(), pods.commands.value)
        assertEquals(NoiseControlMode.ADAPTIVE, pods.state.value.noise)
        assertEquals(true, pods.state.value.awareness)
        advanceTimeBy(5_000)
        assertEquals(CommandState(), pods.commands.value)
    }

    @Test fun unansweredAwarenessIsAssumedUntilTheSessionEnds() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        radio.links.single().answers = true
        pods.awareness(true)
        advanceTimeBy(10_000)
        assertEquals(CommandState(awareness = true), pods.commands.value)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertEquals(1, radio.links.size)
        radio.link(false)
        runCurrent()
        assertEquals(CommandState(), pods.commands.value)
    }

    @Test fun refusedAwarenessReverts() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        pods.awareness(true)
        runCurrent()
        radio.links.single().report("0400040009002802000000")
        advanceTimeBy(2_001)
        assertEquals(CommandState(notice = CommandNotice.NOT_CONFIRMED), pods.commands.value)
    }

    @Test fun settingsNeedAWornEarbud() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val link = radio.links.single()
        link.worn(2, 2)
        runCurrent()
        val sent = link.sent.size
        pods.noise(NoiseControlMode.ADAPTIVE)
        runCurrent()
        assertEquals(CommandState(notice = CommandNotice.NOT_WORN), pods.commands.value)
        assertEquals(sent, link.sent.size)
    }

    @Test fun earMovementsDoNotChangeTheMode() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val link = radio.links.single()
        link.worn(0, 0)
        advanceTimeBy(5_000)
        link.worn(0, 1)
        link.noise(4) // Passing report, replaced within the settle time.
        advanceTimeBy(500)
        link.noise(2)
        advanceTimeBy(3_000)
        assertEquals(NoiseControlMode.ANC, pods.state.value.noise)

        link.worn(0, 0)
        link.noise(4) // This one stays, so the previous mode is requested again.
        advanceTimeBy(1_400)
        assertEquals(NoiseControlMode.ANC, pods.state.value.noise)
        advanceTimeBy(200)
        assertEquals("0400040009000d02000000", link.sent.last())
        link.noise(2)
        runCurrent()
        assertEquals(NoiseControlMode.ANC, pods.state.value.noise)
        assertEquals(CommandState(), pods.commands.value)
    }

    @Test fun autoPauseAlsoTurnsOnResume() = runTest {
        val pods = controller(FakeRadio())
        pods.autoPause(true)
        assertTrue(pods.resume.value)
        pods.autoResume(false)
        pods.autoPause(true)
        assertFalse(pods.resume.value)
    }

    @Test fun disconnectingClearsPendingCommands() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        pods.noise(NoiseControlMode.OFF)
        runCurrent()
        radio.link(false)
        runCurrent()
        assertEquals(CommandState(), pods.commands.value)
        pods.noise(NoiseControlMode.ANC)
        runCurrent()
        assertEquals(CommandState(), pods.commands.value)
    }

    @Test fun presenceStartsAndRetriesASessionWithoutTheApp() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink().apply { endOfStream() } } }
        val pods = controller(radio)
        pods.present(true)
        runCurrent()
        assertEquals(1, radio.links.size)
        advanceTimeBy(1_001)
        assertEquals(2, radio.links.size)

        val denied = FakeRadio().apply { permitted = false }
        controller(denied).present(true)
        runCurrent()
        assertTrue(denied.links.isEmpty())
    }

    @Test fun onlyPairedAirPodsAreSelectedAutomatically() = runTest {
        settings.values.remove("device")
        val radio = FakeRadio(on = false).apply { pods = listOf(MAC) }
        val pods = controller(radio)
        pods.enable(true)
        runCurrent()
        assertNull(pods.address.value)
        radio.powered.value = true // Android lists paired devices only from here on.
        runCurrent()
        assertEquals(MAC, pods.address.value)
        assertEquals(MAC, settings.values["device"])
        assertEquals(1, radio.links.size)
    }

    @Test fun severalPairsNeedOneInUse() = runTest {
        settings.values.remove("device")
        player.routed = false
        val radio = FakeRadio().apply { pods = listOf("11:22:33:44:55:66", MAC) }
        val pods = controller(radio)
        pods.enable(true)
        assertNull(pods.address.value)
        player.routed = true
        pods.enable(true)
        assertEquals(MAC, pods.address.value)
    }

    @Test fun aPairedChoiceIsNeverReplaced() = runTest {
        val radio = FakeRadio().apply { pods = listOf("11:22:33:44:55:66") }
        val pods = controller(radio)
        pods.enable(true)
        runCurrent()
        assertEquals(MAC, pods.address.value)

        settings.values["device"] = "00:00:00:00:00:00" // No longer paired.
        val stale = controller(radio)
        stale.enable(true)
        runCurrent()
        assertEquals("11:22:33:44:55:66", stale.address.value)
    }

    private fun twoPairs() = FakeRadio().apply {
        paired = listOf("Test Pods" to MAC, "Other Pods" to OTHER)
        pods = listOf(MAC, OTHER)
    }

    @Test fun switchingDevicesEndsOneSessionAndKeepsWhatIsKnown() = runTest {
        val radio = twoPairs()
        val pods = connected(radio)
        assertEquals(TransportCapabilities.FullAapControl, pods.capabilities.value)
        pods.choose(OTHER)
        runCurrent()
        assertTrue(radio.links.first().closed)
        assertEquals(listOf(MAC, OTHER), radio.opened)
        assertEquals(TransportCapabilities.Unknown, pods.capabilities.value)
        assertEquals("Other Pods", pods.activeProfile.value?.name)
        assertEquals(OTHER, settings.values["device"])

        pods.choose(MAC)
        runCurrent()
        assertEquals(TransportCapabilities.FullAapControl, pods.capabilities.value)
        assertEquals(ConnectionPhase.CONNECTING, pods.state.value.phase)
    }

    @Test fun profilesAndTheirModelsSurviveARestart() = runTest {
        val radio = twoPairs()
        val pods = connected(radio)
        assertEquals(DeviceProfile(MAC, "Test Pods"), pods.activeProfile.value)
        radio.links.single().report(identity("A3184"))
        runCurrent()
        assertEquals(AppleAudioModel.MAX_USB_C, pods.activeProfile.value?.model)

        val restarted = controller(FakeRadio(on = false))
        val expected = listOf(
            DeviceProfile(MAC, "Test Pods", AppleAudioModel.MAX_USB_C),
            DeviceProfile(OTHER, "Other Pods"),
        )
        assertEquals(expected, restarted.profiles.value)
        assertEquals(expected.first(), restarted.activeProfile.value)
        assertEquals(TransportCapabilities.FullAapControl, restarted.capabilities.value)
    }

    @Test fun forgottenDevicesOnlyReturnWhenChosen() = runTest {
        val pods = connected(twoPairs())
        pods.forget(MAC)
        runCurrent()
        assertEquals(OTHER, pods.address.value)
        pods.enable(true)
        assertEquals(listOf(OTHER), pods.profiles.value.map { it.address })
        pods.forget(OTHER)
        runCurrent()
        assertNull(pods.address.value)
        assertNull(settings.values["device"])
        pods.choose(MAC)
        runCurrent()
        assertEquals(listOf(MAC), pods.profiles.value.map { it.address })
        assertEquals(MAC, pods.address.value)
    }

    @Test fun otherPairsAreFollowedOnlyOnRequest() = runTest {
        val radio = twoPairs()
        val pods = connected(radio)
        player.routed = false
        radio.link(false)
        radio.pairs.tryEmit(OTHER to true)
        runCurrent()
        assertEquals(MAC, pods.address.value)

        pods.followOtherPairs(true)
        runCurrent()
        radio.pairs.tryEmit(OTHER to true)
        runCurrent()
        assertEquals(OTHER, pods.address.value)
        assertEquals(OTHER, radio.opened.last())
        assertEquals(MAC, settings.values["device"]) // Still the user's choice, so it wins when it is back.
        radio.pairs.tryEmit(MAC to true)
        runCurrent()
        assertEquals(MAC, pods.address.value)
        assertEquals(MAC, radio.opened.last())
    }

    @Test fun theChosenPairIsKeptWhileItIsConnected() = runTest {
        val radio = twoPairs()
        val pods = connected(radio)
        pods.followOtherPairs(true)
        runCurrent()
        player.route = OTHER
        radio.pairs.tryEmit(OTHER to true)
        runCurrent()
        assertEquals(MAC, pods.address.value)
        radio.link(false) // The route changed first, so nothing else announces the other pair.
        runCurrent()
        assertEquals(OTHER, pods.address.value)
        pods.followOtherPairs(false)
        runCurrent()
        assertEquals(MAC, pods.address.value)
    }

    @Test fun headphonesPauseWhenTakenOffAndAcceptModesOffTheHead() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val link = radio.links.single()
        link.report(identity("A2096"))
        pods.autoPause(true)
        player.playing = true
        link.worn(0, 0)
        runCurrent()
        link.worn(0, 1)
        runCurrent()
        player.playing = false
        link.worn(1, 1)
        advanceTimeBy(3_000)
        assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_PAUSE), player.keys)
        assertEquals(false, pods.state.value.ears.left)

        pods.noise(NoiseControlMode.TRANSPARENCY)
        runCurrent()
        assertEquals("0400040009000d03000000", link.sent.last())
        assertEquals(CommandState(noise = NoiseControlMode.TRANSPARENCY), pods.commands.value)
        link.noise(3)
        link.worn(0, 0)
        runCurrent()
        assertEquals(listOf(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_PLAY), player.keys)
        assertEquals(true, pods.state.value.ears.left)
    }

    @Test fun choosingTheSameDeviceRetriesAfterTheCoolDown() = runTest {
        val radio = FakeRadio().apply { next = { throw UnsupportedOperationException() } }
        val pods = controller(radio)
        pods.visible(true)
        pods.enable(true)
        advanceTimeBy(10_000)
        pods.choose(MAC)
        runCurrent()
        assertEquals(1, radio.opened.size)
        assertEquals(TransportCapabilities.BleOnly(UnsupportedReason.API_BLOCKED), pods.capabilities.value)
        advanceTimeBy(DeviceStore.COOL_DOWN)
        pods.choose(MAC)
        runCurrent()
        assertEquals(2, radio.opened.size)
    }

    @Test fun stoppingEndsTheSessionUntilTheAppReturns() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        pods.disconnect()
        runCurrent()
        assertTrue(radio.links.single().closed)
        assertEquals(AirPodsState(), pods.state.value)
        radio.acl.tryEmit(AclChange.UP)
        advanceTimeBy(120_000)
        assertEquals(1, radio.links.size)
        pods.enable(true)
        runCurrent()
        assertEquals(2, radio.links.size)
    }

    @Test fun searchingNeverPausesOrResumes() = runTest {
        val radio = FakeRadio()
        val pods = connected(radio)
        val link = radio.links.single()
        pods.autoPause(true)
        player.playing = true
        link.worn(0, 0)
        runCurrent()
        pods.searching(true)
        link.worn(0, 1)
        runCurrent()
        player.playing = false
        advanceTimeBy(2_000)
        link.worn(0, 0)
        runCurrent()
        pods.searching(false)
        runCurrent()
        assertTrue(player.keys.isEmpty())
    }
}
