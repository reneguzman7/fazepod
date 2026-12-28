package dev.fazepod.bluetooth

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.DeviceFamily

internal enum class NotificationSlot { LEFT, CASE, RIGHT, HEADPHONES }

/** Charging wins over worn. An estimate means that AAP counted one earbud and BLE told which. */
internal enum class NotificationMark { CHARGING, WORN, WORN_ESTIMATE }

/** One drawing of the session notification. [percent] is null while an earbud has not reported its battery. */
internal data class NotificationBlock(
    val slot: NotificationSlot,
    val icon: Int,
    val percent: Int?,
    val approximate: Boolean = false,
    val mark: NotificationMark? = null,
    /** The last value that the case reported, not a live one. */
    val remembered: Boolean = false,
)

/**
 * Everything the notification shows, in order. Equal lists look the same, so other changes of the state do not post
 * it again. The case disappears without a value, live or remembered.
 */
internal fun notificationBlocks(state: AirPodsState): List<NotificationBlock> {
    val ears = state.ears
    if (state.single != null || state.model?.isSingleUnit == true) {
        val worn = NotificationMark.WORN.takeIf { ears.left == true }
        return listOf(block(NotificationSlot.HEADPHONES, R.drawable.ic_notification_headphones, state.single, worn))
    }
    val pro = state.model?.family == DeviceFamily.PRO
    // With one earbud worn and no side from BLE, both sides are null and neither gets the mark.
    val worn = if (ears.wornCount == 2) NotificationMark.WORN else NotificationMark.WORN_ESTIMATE
    return listOfNotNull(
        block(
            NotificationSlot.LEFT,
            if (pro) R.drawable.ic_notification_left_pro else R.drawable.ic_notification_left_classic,
            state.left, worn.takeIf { ears.left == true },
        ),
        state.caseBattery?.let {
            block(NotificationSlot.CASE, R.drawable.ic_notification_case, it, null)
                .copy(remembered = state.caseRemembered)
        },
        block(
            NotificationSlot.RIGHT,
            if (pro) R.drawable.ic_notification_right_pro else R.drawable.ic_notification_right_classic,
            state.right, worn.takeIf { ears.right == true },
        ),
    )
}

/**
 * How long the notification outlives a session in [phase], or null while there is one. A short reconnection keeps it,
 * because Android may refuse to start the service again with the app hidden.
 */
internal fun notificationGrace(phase: ConnectionPhase): Long? = when (phase) {
    ConnectionPhase.CONNECTED -> null
    ConnectionPhase.CONNECTING, ConnectionPhase.RETRYING -> 15_000
    else -> 0
}

private fun block(slot: NotificationSlot, icon: Int, level: BatteryLevel?, worn: NotificationMark?) =
    NotificationBlock(
        slot, icon, level?.percent, level?.approximate == true,
        if (level?.charging == true) NotificationMark.CHARGING else worn,
    )

/** ≈ is an estimate and a dash means no reading, as in the app. */
internal val NotificationBlock.percentText: String
    get() = if (percent == null) "—" else (if (approximate) "≈" else "") + "$percent%"
