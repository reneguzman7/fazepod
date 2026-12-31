package dev.fazepod.system

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import dev.fazepod.bluetooth.PodsOwner
import dev.fazepod.design.shortLabel
import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.CommandState
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.DeviceProfile
import dev.fazepod.model.NoiseControlMode
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

class NoiseControlTileService : TileService() {
    private val pods get() = (application as PodsOwner).pods
    private val cycle get() = (application as? TileOwner)?.tileCycle ?: defaultCycle
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listener: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        pods.recover()
        listener?.cancel()
        listener = scope.launch {
            combine(
                pods.state, pods.commands, pods.capabilities, pods.activeProfile, pods.needsReconnect,
            ) { state, request, able, profile, lost ->
                val noise = mode(state, request)
                tileStatus(state.phase, able, noise, model(state, profile), cycle, lost) to noise
            }.distinctUntilChanged().collect { (status, noise) -> show(status, noise) }
        }
    }

    private fun mode(state: AirPodsState, request: CommandState) = request.noise ?: state.noise

    /** The session knows best. The profile covers the time before it identifies the model. */
    private fun model(state: AirPodsState, profile: DeviceProfile?) =
        state.model?.takeIf { it != AppleAudioModel.UNKNOWN } ?: profile?.model

    private fun show(status: TileStatus, noise: NoiseControlMode?) {
        val tile = qsTile ?: return
        tile.state = when {
            // Inactive can still be tapped.
            status == TileStatus.RECONNECT -> Tile.STATE_INACTIVE
            status != TileStatus.READY -> Tile.STATE_UNAVAILABLE
            noise == NoiseControlMode.OFF -> Tile.STATE_INACTIVE
            else -> Tile.STATE_ACTIVE
        }
        tile.subtitle = when (status) {
            TileStatus.DISCONNECTED -> getString(R.string.tile_disconnected)
            TileStatus.RECONNECT -> getString(R.string.tile_reconnect)
            TileStatus.BATTERY_ONLY -> getString(R.string.tile_battery_only)
            TileStatus.NO_NOISE_CONTROL -> getString(R.string.tile_no_noise_control)
            TileStatus.READY -> if (noise == null) "—" else getString(noise.shortLabel)
        }
        tile.updateTile()
    }

    override fun onClick() {
        super.onClick()
        val state = pods.state.value
        if (state.phase != ConnectionPhase.CONNECTED) {
            // The subtitle offered it, so it must not wait for the limit of the automatic recovery.
            if (pods.needsReconnect.value) pods.reconnect() else pods.recover()
            return
        }
        nextMode(mode(state, pods.commands.value), model(state, pods.activeProfile.value), cycle)?.let(pods::noise)
    }

    override fun onStopListening() {
        listener?.cancel()
        super.onStopListening()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
