package dev.fazepod.bluetooth

import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.ConnectionPhase

/** Earbuds without a radio. Each build type provides createSimulator(), which is null in release. */
interface Simulator : AirPodsTransport {
    fun simulate(phase: ConnectionPhase)
    /** Starts over as another connected model. */
    fun simulate(model: AppleAudioModel)
}
