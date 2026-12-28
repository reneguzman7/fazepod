package dev.fazepod.protocol

import dev.fazepod.model.*

sealed interface ProtocolEvent {
    data class Phase(val value: ConnectionPhase, val failure: LinkFailure? = null) : ProtocolEvent
    data class Noise(val mode: NoiseControlMode) : ProtocolEvent
    data class Awareness(val enabled: Boolean) : ProtocolEvent
    /** Whether the earbuds accept Off. Not part of [AirPodsState]. */
    data class AllowOff(val enabled: Boolean) : ProtocolEvent
    /** What the connected device says it is. UNKNOWN when its model number is not in the catalog. */
    data class Identity(val model: AppleAudioModel) : ProtocolEvent
    data class Worn(val count: Int?) : ProtocolEvent
    data class Battery(val levels: Map<Int, BatteryLevel?>) : ProtocolEvent
    data class Proximity(
        val model: AppleAudioModel,
        val left: BatteryLevel?,
        val right: BatteryLevel?,
        val case: BatteryLevel?,
        val open: Boolean?,
        val ears: EarDetectionState,
        /** Only for over-ear models, which leave [left], [right], [case] and [open] null. */
        val single: BatteryLevel? = null,
    ) : ProtocolEvent
}

object AirPodsStateReducer {
    /** The classic link may still be up in these, so the earbuds have not left. */
    private val linked = setOf(ConnectionPhase.CONNECTING, ConnectionPhase.CONNECTED, ConnectionPhase.RETRYING)

    fun reduce(state: AirPodsState, event: ProtocolEvent): AirPodsState {
        val active = state.phase == ConnectionPhase.CONNECTED
        return when {
            event is ProtocolEvent.Phase -> {
                // The cause of the last failure stays visible while the next attempt is running.
                val keep = event.value == state.phase || event.value == ConnectionPhase.CONNECTING
                val failure = event.failure ?: state.failure.takeIf { keep }
                // An exact value outlives a dropped session. An estimate never does.
                val case = state.caseBattery?.takeIf { event.value in linked && (active || state.caseRemembered) }
                val next = when {
                    event.value == state.phase -> return state.copy(failure = failure)
                    active || event.value == ConnectionPhase.CONNECTED ->
                        AirPodsState(phase = event.value, failure = failure)
                    else -> state.copy(phase = event.value, failure = failure)
                }
                when {
                    case != null -> next.copy(caseBattery = case.copy(charging = null), caseRemembered = true)
                    next.caseRemembered -> next.copy(caseBattery = null, caseRemembered = false)
                    else -> next
                }
            }
            event is ProtocolEvent.Proximity && active -> {
                // AAP counts worn earbuds. BLE may only tell which one it is, never contradict the count.
                val one = (event.ears.left == true) xor (event.ears.right == true)
                val earbuds = state.model?.isSingleUnit != true
                if (earbuds && state.ears.wornCount == 1 && one) state.copy(ears = event.ears.copy(wornCount = 1))
                else state
            }
            event is ProtocolEvent.Proximity -> state.copy(
                model = event.model, left = event.left, right = event.right,
                caseBattery = if (state.caseRemembered) state.caseBattery else event.case,
                lidOpen = event.open, ears = event.ears, single = event.single,
            )
            !active -> state
            event is ProtocolEvent.Noise -> state.copy(noise = event.mode)
            event is ProtocolEvent.Awareness -> state.copy(awareness = event.enabled)
            event is ProtocolEvent.Identity -> state.copy(
                model = event.model,
                ears = if (event.model.isSingleUnit) ears(state.ears.wornCount, true) else state.ears,
                caseBattery = state.caseBattery.takeIf { event.model.hasChargingCase },
                caseRemembered = state.caseRemembered && event.model.hasChargingCase,
            )
            event is ProtocolEvent.Worn -> state.copy(ears = ears(event.count, state.model?.isSingleUnit == true))
            event is ProtocolEvent.Battery -> state.copy(
                left = event.levels.getOrDefault(AapOpcodes.LEFT, state.left),
                right = event.levels.getOrDefault(AapOpcodes.RIGHT, state.right),
                single = event.levels.getOrDefault(AapOpcodes.SINGLE, state.single),
            ).withCase(event.levels)
            else -> state
        }
    }

    /** The case reports itself as absent once its lid closes. Its last value stays, without a charging state. */
    private fun AirPodsState.withCase(levels: Map<Int, BatteryLevel?>): AirPodsState {
        if (AapOpcodes.CASE !in levels || model?.hasChargingCase == false) return this
        val live = levels[AapOpcodes.CASE]
        val last = caseBattery
        return when {
            live != null -> copy(caseBattery = live, caseRemembered = false)
            last == null -> this
            else -> copy(caseBattery = last.copy(charging = null), caseRemembered = true)
        }
    }

    /** Headphones are worn with both cups on. One of two earbuds is worn, but AAP does not say which. */
    private fun ears(count: Int?, singleUnit: Boolean): EarDetectionState {
        val both = when (count) {
            0 -> false
            1 -> if (singleUnit) false else null
            2 -> true
            else -> null
        }
        return EarDetectionState(both, both, count)
    }
}
