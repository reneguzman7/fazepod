package dev.fazepod.app

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.fazepod.bluetooth.CompanionPresence
import dev.fazepod.bluetooth.LidScanOwner
import dev.fazepod.bluetooth.PodsController
import dev.fazepod.bluetooth.PodsOwner
import dev.fazepod.model.AirPodsState
import dev.fazepod.model.Appearance
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.NoiseControlMode
import dev.fazepod.model.TransportCapabilities
import dev.fazepod.protocol.ProtocolEvent
import dev.fazepod.system.TileOwner
import dev.fazepod.tools.BatteryAlerts
import dev.fazepod.tools.EarbudFinder
import dev.fazepod.widgets.PodsWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** What the popup preview shows. It never touches the session. */
private val previewState = AirPodsState(
    phase = ConnectionPhase.CONNECTED,
    model = AppleAudioModel.PRO_2_USB_C,
    left = BatteryLevel(87, false, false),
    right = BatteryLevel(82, false, false),
    caseBattery = BatteryLevel(64, true, false),
)

/** One instance of everything that the activity, services, widgets and tile share. */
class PodsApplication : Application(), PodsOwner, LidScanOwner, TileOwner {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val preferences by lazy { AppPreferences(this) }
    override val pods by lazy { PodsController.create(this) }
    val presence by lazy { CompanionPresence(this, pods.diagnostics) }
    val popups by lazy {
        PopupCoordinator(
            AndroidPopupHost(this, pods.diagnostics) { appearance }, pods,
            sample = { previewState },
            // Before a first session the model is only a guess, which could hide the user's own case.
            model = {
                pods.activeProfile.value?.model.takeIf {
                    pods.capabilities.value == TransportCapabilities.FullAapControl
                }
            },
        )
    }
    /** Both follow the real session. The simulator must not say that nobody wears the earbuds. */
    val finder by lazy {
        EarbudFinder(this, pods.session, scope) { pods.address.value }.also { finder ->
            scope.launch { finder.playing.collect { pods.searching(it != null) } }
        }
    }
    val alerts by lazy { BatteryAlerts(this, pods.session, scope) }

    private var theme by mutableStateOf<Appearance?>(null)
    var appearance: Appearance
        get() = theme ?: preferences.appearance
        set(value) {
            preferences.appearance = value
            theme = value
        }

    override val tileCycle: List<NoiseControlMode> get() = preferences.tileCycle

    override fun onCreate() {
        super.onCreate()
        alerts // Starts to watch the session.
        // The first value also corrects a widget that a killed process left as connected.
        scope.launch {
            merge(pods.state, pods.capabilities, pods.activeProfile, pods.address, pods.fake)
                .conflate().collect { PodsWidgets.update(this@PodsApplication) }
        }
    }

    fun updateWidgets() {
        scope.launch { PodsWidgets.update(this@PodsApplication) }
    }

    override fun onPresence(present: Boolean) {
        pods.present(present)
        popups.refresh() // Android drops the BLE registration on reboot.
    }

    override fun onProximity(candidate: String, reading: ProtocolEvent.Proximity) = popups.reading(candidate, reading)
    override fun onScanError(code: Int) = popups.scanFailed(code)
}
