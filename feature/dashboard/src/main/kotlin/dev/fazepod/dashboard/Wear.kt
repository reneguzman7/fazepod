package dev.fazepod.dashboard

import dev.fazepod.design.BatterySlot
import dev.fazepod.model.EarDetectionState

/** A string resource and whether it is only an estimate. */
internal data class Wear(val text: Int, val estimated: Boolean)

/** Null for the case and while nothing is known. */
internal fun wearOf(slot: BatterySlot, ears: EarDetectionState): Wear? {
    val single = slot == BatterySlot.SINGLE
    val worn = when (slot) {
        BatterySlot.LEFT, BatterySlot.SINGLE -> ears.left
        BatterySlot.RIGHT -> ears.right
        BatterySlot.CASE -> null
    } ?: return null
    return when {
        single -> Wear(if (worn) R.string.worn else R.string.not_worn, estimated = ears.wornCount == null)
        // AAP is certain about none or both. Which single earbud is worn always comes from BLE.
        else -> Wear(
            if (worn) R.string.in_ear else R.string.not_in_ear,
            estimated = ears.wornCount != 0 && ears.wornCount != 2,
        )
    }
}
