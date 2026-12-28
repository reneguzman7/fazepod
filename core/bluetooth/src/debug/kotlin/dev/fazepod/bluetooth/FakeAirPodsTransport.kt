package dev.fazepod.bluetooth

import dev.fazepod.model.*
import dev.fazepod.protocol.AirPodsStateReducer
import dev.fazepod.protocol.ProtocolEvent
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class FakeAirPodsTransport(model: AppleAudioModel = AppleAudioModel.PRO_2_USB_C) : Simulator {
    private var sample = sampleOf(model)
    private val current = MutableStateFlow(sample)
    override val state = current.asStateFlow()
    private val received = MutableSharedFlow<ProtocolEvent>(extraBufferCapacity = 8)
    override val reports = received.asSharedFlow()

    override fun simulate(model: AppleAudioModel) {
        sample = sampleOf(model)
        current.value = sample
    }

    override fun simulate(phase: ConnectionPhase) {
        if (phase == ConnectionPhase.CONNECTED) current.value = sample
        else current.value = AirPodsState(phase = phase, model = sample.model)
    }

    // Like the real ones, a model without the feature does not answer.
    override suspend fun setNoise(mode: NoiseControlMode) {
        if (sample.noise != null) emit(ProtocolEvent.Noise(mode))
    }

    override suspend fun setAwareness(enabled: Boolean) {
        if (sample.awareness != null) emit(ProtocolEvent.Awareness(enabled))
    }

    private fun emit(event: ProtocolEvent) {
        current.update { AirPodsStateReducer.reduce(it, event) }
        received.tryEmit(event)
    }

    private companion object {
        fun sampleOf(model: AppleAudioModel) = AirPodsState(
            phase = ConnectionPhase.CONNECTED,
            model = model,
            left = BatteryLevel(87, false, false).takeUnless { model.isSingleUnit },
            right = BatteryLevel(82, false, false).takeUnless { model.isSingleUnit },
            caseBattery = BatteryLevel(64, true, false).takeIf { model.hasChargingCase },
            // Headphones report one value per cup.
            ears = if (model.supportsEarDetection) EarDetectionState(true, true, 2) else EarDetectionState(),
            noise = NoiseControlMode.ANC.takeIf { model.hasAnc },
            awareness = false.takeIf { model.hasConversationalAwareness },
            single = BatteryLevel(87, false, false).takeIf { model.isSingleUnit },
        )
    }
}
