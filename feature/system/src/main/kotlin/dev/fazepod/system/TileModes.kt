package dev.fazepod.system

import dev.fazepod.design.noiseModes
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.NoiseControlMode
import dev.fazepod.model.TransportCapabilities

/** Off is left out because the earbuds may refuse it. */
val defaultCycle = listOf(NoiseControlMode.ANC, NoiseControlMode.TRANSPARENCY, NoiseControlMode.ADAPTIVE)

/** Implemented by the Application when the user can choose what the tile goes through. */
interface TileOwner {
    val tileCycle: List<NoiseControlMode>
}

/** Mode after [current] in [cycle], skipping what [model] lacks. Null when there is nothing to change to. */
fun nextMode(
    current: NoiseControlMode?,
    model: AppleAudioModel?,
    cycle: List<NoiseControlMode> = defaultCycle,
): NoiseControlMode? {
    val undetected = model == null || model == AppleAudioModel.UNKNOWN
    val offered = if (undetected) cycle else cycle.filter { it in noiseModes(model, null) }
    return (offered.drop(offered.indexOfFirst { it == current } + 1) + offered).firstOrNull { it != current }
}

/** RECONNECT when the audio already uses the earbuds, so that a tap can bring the control back. */
internal enum class TileStatus { READY, DISCONNECTED, RECONNECT, BATTERY_ONLY, NO_NOISE_CONTROL }

internal fun tileStatus(
    phase: ConnectionPhase,
    capabilities: TransportCapabilities,
    current: NoiseControlMode?,
    model: AppleAudioModel?,
    cycle: List<NoiseControlMode> = defaultCycle,
    needsReconnect: Boolean = false,
): TileStatus {
    val connected = phase == ConnectionPhase.CONNECTED
    return when {
        !connected && capabilities is TransportCapabilities.BleOnly -> TileStatus.BATTERY_ONLY
        nextMode(current, model, cycle) == null -> TileStatus.NO_NOISE_CONTROL
        connected -> TileStatus.READY
        needsReconnect -> TileStatus.RECONNECT
        else -> TileStatus.DISCONNECTED
    }
}
