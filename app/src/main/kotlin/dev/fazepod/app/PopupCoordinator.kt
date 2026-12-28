package dev.fazepod.app

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.fazepod.bluetooth.LidScan
import dev.fazepod.bluetooth.PodsReader
import dev.fazepod.bluetooth.Source
import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.popup.PopupData
import dev.fazepod.popup.PopupOptions
import dev.fazepod.popup.PopupSurface
import dev.fazepod.popup.withReadings
import dev.fazepod.protocol.LidGate
import dev.fazepod.protocol.ProtocolEvent
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

sealed interface PopupError {
    data object BluetoothUnavailable : PopupError
    data class ScanFailed(val code: Int) : PopupError
}

/** Application lifetime. A cold BLE delivery must not start an activity or an AAP session. */
class PopupCoordinator(
    private val host: PopupHost,
    private val pods: PodsReader,
    private val sample: () -> AirPodsState,
    /** Model of the selected pair, once known. Keeps other people's cases out. */
    private val model: () -> AppleAudioModel? = { null },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val clock: () -> Long = SystemClock::elapsedRealtime,
) {
    private var gate = LidGate()
    private var lastAction: LidGate.Action? = null
    private var foreground = false
    private var candidate: AirPodsState? = null
    private var lastSample = 0L
    private fun recentBattery() = candidate?.takeIf { clock() - lastSample <= 8000 }
    private var pending: Job? = null
    private var timeout: Job? = null
    private var overlay: PopupSurface? = null
    private var lastShown: Long? = null
    private var current: PopupData? = null
    var card by mutableStateOf<PopupData?>(null)
        private set
    var error by mutableStateOf<PopupError?>(null)
        private set
    var canOverlay by mutableStateOf(host.canOverlay())
        private set
    var options by mutableStateOf(host.load())
        private set

    init {
        scope.launch {
            combine(pods.fake, pods.address) { fake, address -> fake to address }
                .distinctUntilChanged().drop(1).collect {
                    reset()
                    refresh()
                }
        }
        scope.launch {
            var connected = pods.state.value.phase == ConnectionPhase.CONNECTED
            pods.state.collect { state ->
                val active = state.phase == ConnectionPhase.CONNECTED
                if (active && !connected && options.enabled && options.onConnect &&
                    (foreground || backgroundAllowed()) && current == null && pending == null) {
                    present(state, preview = pods.fake.value)
                }
                if (active != connected) refresh()
                connected = active
                if (current?.preview == false) updateCard()
            }
        }
        // Process-scoped, like the controller. No Activity is retained.
        scope.launch {
            host.events.collect { event ->
                if (event != HostEvent.SCREEN_OFF) host.invalidateScan()
                reset()
                if (event == HostEvent.BLUETOOTH_ON) refresh()
            }
        }
    }

    fun visible(value: Boolean) {
        if (foreground != value) dismiss(immediate = true)
        foreground = value
        refresh()
    }

    fun configure(next: PopupOptions) {
        options = next
        host.save(next)
        if (!next.enabled) reset()
        refresh()
    }

    private fun backgroundAllowed() = options.overlay && host.canOverlay()

    private fun shouldScan() = options.enabled && !pods.fake.value && pods.address.value != null &&
        (foreground || backgroundAllowed()) && host.radioPermitted()

    /** Connected earbuds already open the popup by themselves, so there is nothing to look for in background. */
    private fun scanMode(): LidScan {
        val connected = pods.state.value.phase == ConnectionPhase.CONNECTED
        return when {
            !shouldScan() -> LidScan.OFF
            foreground -> if (connected) LidScan.OPEN_ONLY else LidScan.FAST
            connected -> LidScan.OFF
            else -> LidScan.OPEN_ONLY
        }
    }

    fun refresh() {
        canOverlay = host.canOverlay()
        if (!shouldScan()) {
            gate = LidGate()
            candidate = null
        }
        error = if (host.setScan(scanMode())) null else PopupError.BluetoothUnavailable
    }

    fun scanFailed(code: Int) {
        host.invalidateScan()
        error = PopupError.ScanFailed(code)
        pods.diagnostics.record(Source.ERROR, "BLE popup=$code")
    }

    fun reading(key: String, observation: ProtocolEvent.Proximity): Job? {
        if (!shouldScan()) {
            refresh()
            return null
        }
        if (!host.unlocked()) return null
        val mine = model()?.takeIf { it != AppleAudioModel.UNKNOWN }
        if (mine != null && observation.model != mine) return null
        val look = Triple(observation.model, observation.left?.percent, observation.right?.percent)
        val action = gate.accept(key, observation.open, clock(), look)
        if (action != lastAction && action != LidGate.Action.UPDATE) {
            pods.diagnostics.record(Source.SESSION, "Lid $action")
        }
        lastAction = action
        when (action) {
            LidGate.Action.IGNORE -> return null
            LidGate.Action.CLOSE -> {
                candidate = null
                pending?.cancel()
                pending = null
                if (current?.preview == false) dismiss()
            }
            LidGate.Action.OPEN, LidGate.Action.UPDATE -> {
                lastSample = clock()
                candidate = AirPodsState(model = observation.model, left = observation.left,
                    right = observation.right, caseBattery = observation.case, lidOpen = true,
                    single = observation.single)
                if (current != null) {
                    updateCard()
                } else if (action == LidGate.Action.OPEN) {
                    // Give a second nearby case a chance to cancel an ambiguous observation.
                    return scope.launch {
                        delay(500)
                        pending = null
                        if (shouldScan()) recentBattery()?.let { present(it) }
                    }.also { pending = it }
                }
            }
        }
        return null
    }

    private fun reset() {
        gate = LidGate()
        lastShown = null
        candidate = null
        dismiss(immediate = true)
    }

    private fun title(): String = options.alias.trim().ifBlank {
        pods.devices().find { it.second == pods.address.value }?.first ?: "AirPods"
    }

    fun preview() {
        dismiss(immediate = true)
        present(sample(), preview = true)
    }

    private fun updateCard() {
        val before = current ?: return
        if (before.preview) return
        val updated = before.withReadings(pods.state.value, recentBattery())
        current = updated
        if (foreground) card = updated else overlay?.data = updated
    }

    private fun present(reading: AirPodsState, preview: Boolean = false) {
        if (!host.unlocked() || (!foreground && (!backgroundAllowed() || preview))) return
        val now = clock()
        if (!preview && lastShown?.let { now - it < 2500 } == true) return
        val data = PopupData(title(), reading, preview).let {
            if (preview) it else it.withReadings(pods.state.value, recentBattery())
        }
        if (foreground) {
            card = data
        } else {
            try {
                val window = host.window { dismiss() }
                overlay = window
                window.show(data, options.animate)
            } catch (e: RuntimeException) {
                pods.diagnostics.failure("popup", e)
                dismiss(immediate = true)
                return
            }
        }
        current = data
        if (!preview) lastShown = now
        timeout?.cancel()
        timeout = scope.launch {
            delay(options.seconds * 1000L)
            dismiss()
        }
    }

    fun dismiss(immediate: Boolean = false) {
        timeout?.cancel()
        pending?.cancel()
        pending = null
        card = null
        current = null
        val window = overlay ?: return
        overlay = null
        window.data = null
        scope.launch {
            if (!immediate && options.animate) delay(230)
            runCatching { window.remove() }.onFailure { pods.diagnostics.failure("popup close", it) }
        }
    }
}
