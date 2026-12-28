package dev.fazepod.design

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.NoiseControlMode

/** What each surface shows for a model. Plain functions, so every rule is tested on the JVM. */
enum class BatterySlot { LEFT, RIGHT, CASE, SINGLE }

fun AirPodsState.level(slot: BatterySlot): BatteryLevel? = when (slot) {
    BatterySlot.LEFT -> left
    BatterySlot.RIGHT -> right
    BatterySlot.CASE -> caseBattery
    BatterySlot.SINGLE -> single
}

/** The reading of [slot] is the last known one, not a live one. Only the case has this. */
fun AirPodsState.isRemembered(slot: BatterySlot): Boolean =
    slot == BatterySlot.CASE && caseRemembered && caseBattery != null

/** A slot without a reading stays, because the hardware exists. */
fun batterySlots(model: AppleAudioModel?, state: AirPodsState): List<BatterySlot> = when {
    model?.isSingleUnit == true || state.single != null -> listOf(BatterySlot.SINGLE)
    model?.hasChargingCase == false -> listOf(BatterySlot.LEFT, BatterySlot.RIGHT)
    else -> listOf(BatterySlot.LEFT, BatterySlot.RIGHT, BatterySlot.CASE)
}

private val modeOrder = listOf(
    NoiseControlMode.OFF, NoiseControlMode.TRANSPARENCY, NoiseControlMode.ADAPTIVE, NoiseControlMode.ANC,
)

/** Empty hides the selector. A report proves that an undetected model has noise control. */
fun noiseModes(model: AppleAudioModel?, reported: NoiseControlMode?): List<NoiseControlMode> {
    if (model == null || model == AppleAudioModel.UNKNOWN) return if (reported == null) emptyList() else modeOrder
    return modeOrder.filter { mode ->
        mode == reported || when (mode) {
            NoiseControlMode.OFF -> model.supportsOffMode
            NoiseControlMode.ADAPTIVE -> model.hasAdaptive
            NoiseControlMode.TRANSPARENCY, NoiseControlMode.ANC -> model.hasAnc
        }
    }
}

/** The earbuds do not always report this setting, so an undetected model with noise control keeps the switch. */
fun showsAwareness(model: AppleAudioModel?, state: AirPodsState): Boolean = when {
    state.awareness != null -> true
    model == null || model == AppleAudioModel.UNKNOWN -> state.noise != null
    else -> model.hasConversationalAwareness
}
