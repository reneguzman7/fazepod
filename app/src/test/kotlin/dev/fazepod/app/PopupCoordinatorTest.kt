package dev.fazepod.app

import dev.fazepod.bluetooth.Diagnostics
import dev.fazepod.bluetooth.LidScan
import dev.fazepod.bluetooth.PodsReader
import dev.fazepod.model.*
import dev.fazepod.popup.PopupData
import dev.fazepod.popup.PopupOptions
import dev.fazepod.popup.PopupSurface
import dev.fazepod.protocol.ProtocolEvent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PopupCoordinatorTest {
    private class Pods : PodsReader {
        override val fake = MutableStateFlow(false)
        override val address = MutableStateFlow<String?>("mac")
        override val state = MutableStateFlow(AirPodsState())
        override val diagnostics = Diagnostics()
        override fun devices() = listOf("Test Pods" to "mac")
    }

    private class Surface : PopupSurface {
        override var data: PopupData? = null
        var removed = 0
        var animated = true
        override fun show(item: PopupData, animate: Boolean) {
            data = item
            animated = animate
        }
        override fun remove() { removed++ }
    }

    private class Host(var options: PopupOptions = PopupOptions()) : PopupHost {
        override val events = MutableSharedFlow<HostEvent>(extraBufferCapacity = 4)
        val windows = mutableListOf<Surface>()
        var scan = LidScan.OFF
        val scanning get() = scan != LidScan.OFF
        var overlay = true
        var isUnlocked = true
        override fun load() = options
        override fun save(options: PopupOptions) { this.options = options }
        override fun canOverlay() = overlay
        override fun unlocked() = isUnlocked
        override fun radioPermitted() = true
        override fun setScan(mode: LidScan): Boolean { scan = mode; return true }
        override fun invalidateScan() { scan = LidScan.OFF }
        override fun window(dismiss: () -> Unit): PopupSurface = Surface().also { windows += it }
    }

    private val pods = Pods()

    private fun reading(open: Boolean?, left: Int = 80) = ProtocolEvent.Proximity(
        AppleAudioModel.PRO_2_USB_C, BatteryLevel(left, false, true), null, null, open, EarDetectionState(),
    )

    private var model: AppleAudioModel? = null

    private fun TestScope.coordinator(host: Host, visible: Boolean = true) = PopupCoordinator(
        host, pods, { AirPodsState(left = BatteryLevel(87, false, false)) }, { model },
        CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
        { testScheduler.currentTime },
    ).also {
        it.visible(visible)
        runCurrent()
    }

    @Test fun opensOnceAfterTheAmbiguityWindow() = runTest {
        val popups = coordinator(Host())
        popups.reading("a", reading(true))
        advanceTimeBy(499)
        assertNull(popups.card)
        advanceTimeBy(2)
        assertEquals("Test Pods", popups.card!!.title)
        assertEquals(80, popups.card!!.batteries.left!!.percent)
        // Adverts keep arriving well after the card has timed out.
        repeat(20) {
            advanceTimeBy(1_000)
            popups.reading("a", reading(true))
        }
        assertNull(popups.card)
        popups.reading("a", reading(false))
        advanceTimeBy(3_000)
        popups.reading("a", reading(true))
        advanceTimeBy(501)
        assertNotNull(popups.card)
    }

    @Test fun secondCaseCancelsAnAmbiguousOpening() = runTest {
        val popups = coordinator(Host())
        popups.reading("a", reading(true))
        advanceTimeBy(200)
        popups.reading("b", reading(true, left = 30))
        advanceTimeBy(2_000)
        assertNull(popups.card)
    }

    @Test fun rotatedAddressStillOpens() = runTest {
        val popups = coordinator(Host())
        popups.reading("a", reading(false))
        advanceTimeBy(200)
        popups.reading("b", reading(true))
        advanceTimeBy(501)
        assertNotNull(popups.card)
    }

    @Test fun unknownLidAndLockedPhoneNeverOpen() = runTest {
        val host = Host()
        val popups = coordinator(host)
        popups.reading("a", reading(null))
        host.isUnlocked = false
        popups.reading("a", reading(true))
        advanceTimeBy(1_000)
        assertNull(popups.card)
    }

    @Test fun backgroundWindowClosesCleanly() = runTest {
        val host = Host(PopupOptions(overlay = true))
        val popups = coordinator(host, visible = false)
        assertTrue(host.scanning)
        popups.reading("a", reading(true))
        advanceTimeBy(501)
        val window = host.windows.single()
        assertNotNull(window.data)
        assertNull(popups.card)

        popups.reading("a", reading(false))
        runCurrent()
        assertNull(window.data)
        assertEquals(0, window.removed) // Leaves time for the exit animation.
        advanceTimeBy(231)
        assertEquals(1, window.removed)
        popups.dismiss()
        advanceTimeBy(10_000)
        assertEquals(1, window.removed)
    }

    @Test fun screenOffRemovesTheWindowAtOnce() = runTest {
        val host = Host(PopupOptions(overlay = true))
        val popups = coordinator(host, visible = false)
        popups.reading("a", reading(true))
        advanceTimeBy(501)
        host.events.tryEmit(HostEvent.SCREEN_OFF)
        runCurrent()
        assertEquals(1, host.windows.single().removed)
    }

    @Test fun backgroundNeedsTheOverlayPermission() = runTest {
        val host = Host(PopupOptions(overlay = true)).apply { overlay = false }
        val popups = coordinator(host, visible = false)
        assertFalse(host.scanning)
        popups.reading("a", reading(true))
        advanceTimeBy(1_000)
        assertTrue(host.windows.isEmpty())
    }

    @Test fun connectionOpensOnlyWhenRequestedAndOnlyOnce() = runTest {
        val connected = AirPodsState(phase = ConnectionPhase.CONNECTED)
        val popups = coordinator(Host(PopupOptions(onConnect = true)))
        pods.state.value = connected
        runCurrent()
        assertNotNull(popups.card)
        popups.dismiss()
        pods.state.value = connected.copy(noise = NoiseControlMode.ANC)
        runCurrent()
        assertNull(popups.card)

        pods.state.value = AirPodsState()
        val silent = coordinator(Host(PopupOptions(onConnect = false)))
        pods.state.value = connected
        runCurrent()
        assertNull(silent.card)
    }

    @Test fun scansOnlyAsMuchAsNeeded() = runTest {
        val host = Host(PopupOptions(overlay = true))
        val popups = coordinator(host)
        assertEquals(LidScan.FAST, host.scan)
        popups.visible(false)
        assertEquals(LidScan.OPEN_ONLY, host.scan)
        pods.state.value = AirPodsState(phase = ConnectionPhase.CONNECTED)
        runCurrent()
        assertEquals(LidScan.OFF, host.scan)
        popups.visible(true)
        assertEquals(LidScan.OPEN_ONLY, host.scan)
        popups.visible(false)
        pods.state.value = AirPodsState()
        runCurrent()
        assertEquals(LidScan.OPEN_ONLY, host.scan)
        host.overlay = false
        popups.refresh()
        assertEquals(LidScan.OFF, host.scan)
    }

    @Test fun connectingDuringTheAmbiguityWindowStillOpens() = runTest {
        val host = Host(PopupOptions(overlay = true))
        val popups = coordinator(host, visible = false)
        popups.reading("a", reading(true))
        advanceTimeBy(200)
        pods.state.value = AirPodsState(phase = ConnectionPhase.CONNECTED)
        advanceTimeBy(301)
        assertNotNull(host.windows.single().data)
    }

    @Test fun bluetoothRestartRegistersTheScanAgain() = runTest {
        val host = Host()
        coordinator(host)
        host.events.tryEmit(HostEvent.BLUETOOTH_CHANGED)
        runCurrent()
        assertFalse(host.scanning)
        host.events.tryEmit(HostEvent.BLUETOOTH_ON)
        runCurrent()
        assertTrue(host.scanning)
    }

    @Test fun anotherModelNearbyIsIgnored() = runTest {
        val popups = coordinator(Host())
        model = AppleAudioModel.PRO_3
        popups.reading("a", reading(true))
        advanceTimeBy(1_000)
        assertNull(popups.card)
        model = AppleAudioModel.UNKNOWN // Undetected, so any case may be the one.
        popups.reading("a", reading(true))
        advanceTimeBy(1_000)
        assertNotNull(popups.card)
    }

    @Test fun everyChoiceAppliesToTheCard() = runTest {
        val host = Host()
        val popups = coordinator(host)
        popups.configure(PopupOptions(seconds = 8, alias = "Mine"))
        assertEquals("Mine", host.options.alias)
        popups.preview()
        assertEquals("Mine", popups.card!!.title)
        advanceTimeBy(7_000)
        assertNotNull(popups.card)
        advanceTimeBy(1_001)
        assertNull(popups.card)
    }

    @Test fun withoutAnimationsTheWindowLeavesAtOnce() = runTest {
        val host = Host(PopupOptions(overlay = true, animate = false))
        val popups = coordinator(host, visible = false)
        popups.reading("a", reading(true))
        advanceTimeBy(501)
        assertFalse(host.windows.single().animated)
        popups.dismiss()
        runCurrent()
        assertEquals(1, host.windows.single().removed)
    }
}
