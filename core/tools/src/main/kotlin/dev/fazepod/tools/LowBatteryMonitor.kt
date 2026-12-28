package dev.fazepod.tools

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.ConnectionPhase
import java.util.EnumMap

internal enum class BatterySlot { LEFT, RIGHT, CASE, SINGLE }

/** What the notification shows now, in slot order. [alert] asks to call the user's attention again. */
internal data class LowBattery(val levels: Map<BatterySlot, Int>, val alert: Boolean)

/**
 * Decides when a battery is worth an alert. Only exact readings of a connected session count.
 *
 * Each slot alerts once. It can alert again after reaching the threshold plus [REARM], or in a session that starts
 * at least [NEW_SESSION] after the previous one ended. A shorter gap is a dropped connection, however often it
 * repeats, so it neither alerts again nor brings the notification back.
 */
internal class LowBatteryMonitor(private val clock: () -> Long) {
    /** Lowest percentage already covered by an alert. Moving the threshold above it is not news. */
    private val announced = EnumMap<BatterySlot, Int>(BatterySlot::class.java)
    private val readings = EnumMap<BatterySlot, BatteryLevel>(BatterySlot::class.java)
    private val shown = mutableSetOf<BatterySlot>()
    private var connected = false
    private var endedAt: Long? = null

    fun update(state: AirPodsState, threshold: Int?): LowBattery {
        if (state.phase != ConnectionPhase.CONNECTED) {
            if (connected) endedAt = clock()
            connected = false
            readings.clear()
            shown.clear()
            return LowBattery(emptyMap(), false)
        }
        if (!connected) {
            connected = true
            if (endedAt?.let { clock() - it >= NEW_SESSION } == true) announced.clear()
        }
        // The case only reports now and then, so a missing reading keeps the last one of the session.
        keep(BatterySlot.LEFT, state.left)
        keep(BatterySlot.RIGHT, state.right)
        // A remembered case says nothing new, and no longer tells whether it is charging.
        keep(BatterySlot.CASE, state.caseBattery.takeUnless { state.caseRemembered })
        keep(BatterySlot.SINGLE, state.single)
        val rearm = (threshold ?: BatteryAlerts.OPTIONS.max()) + REARM
        readings.forEach { (slot, level) -> if (level.percent >= rearm) announced.remove(slot) }
        if (threshold == null) {
            shown.clear()
            return LowBattery(emptyMap(), false)
        }

        val low = readings.filterValues { it.percent <= threshold && it.charging != true }.mapValues { it.value.percent }
        val alert = low.keys.any { slot -> announced[slot].let { it == null || it > threshold } }
        low.forEach { (slot, percent) -> announced[slot] = minOf(percent, announced[slot] ?: percent) }
        if (alert) shown.addAll(low.keys)
        shown.retainAll(low.keys)
        return LowBattery(low.filterKeys { it in shown }, alert)
    }

    private fun keep(slot: BatterySlot, level: BatteryLevel?) {
        if (level != null && !level.approximate) readings[slot] = level
    }

    companion object {
        const val REARM = 10
        const val NEW_SESSION = 10 * 60_000L
    }
}
