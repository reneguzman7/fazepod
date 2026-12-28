package dev.fazepod.tools

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.tools.BatterySlot.*
import org.junit.Assert.assertEquals
import org.junit.Test

class LowBatteryMonitorTest {
    private var now = 0L
    private var threshold: Int? = 15
    private val monitor = LowBatteryMonitor { now }

    private fun level(percent: Int?, charging: Boolean? = false, approximate: Boolean = false) =
        percent?.let { BatteryLevel(it, charging, approximate) }

    private fun send(
        left: BatteryLevel? = null, right: BatteryLevel? = null, case: BatteryLevel? = null, single: BatteryLevel? = null,
    ) = monitor.update(
        AirPodsState(ConnectionPhase.CONNECTED, left = left, right = right, caseBattery = case, single = single), threshold,
    )

    private fun drop(phase: ConnectionPhase = ConnectionPhase.RETRYING) =
        monitor.update(AirPodsState(phase, left = level(5, approximate = true)), threshold)

    private fun alert(vararg levels: Pair<BatterySlot, Int>) = LowBattery(mapOf(*levels), true)
    private fun quiet(vararg levels: Pair<BatterySlot, Int>) = LowBattery(mapOf(*levels), false)

    @Test fun alertsOnceAndFollowsTheLevel() {
        assertEquals(quiet(), send(level(16)))
        assertEquals(alert(LEFT to 15), send(level(15)))
        assertEquals(quiet(LEFT to 15), send(level(15)))
        assertEquals(quiet(LEFT to 9), send(level(9)))
    }

    @Test fun severalSlotsShareOneAlert() {
        assertEquals(alert(LEFT to 14, RIGHT to 12), send(level(14), level(12), level(80)))
        assertEquals(alert(LEFT to 14, RIGHT to 12, CASE to 10), send(level(14), level(12), level(10)))
        assertEquals(quiet(RIGHT to 12, CASE to 10), send(level(14, charging = true), level(12), level(10)))
    }

    @Test fun headphones() {
        assertEquals(alert(SINGLE to 10), send(single = level(10)))
        assertEquals(quiet(SINGLE to 10), send(single = level(10)))
    }

    @Test fun onlyExactReadingsOfASession() {
        assertEquals(quiet(), send(level(5, approximate = true)))
        for (phase in ConnectionPhase.entries - ConnectionPhase.CONNECTED) {
            assertEquals(quiet(), monitor.update(AirPodsState(phase, left = level(5)), 15))
        }
        assertEquals(alert(LEFT to 5), send(level(5)))
    }

    @Test fun neverWhileCharging() {
        assertEquals(quiet(), send(level(5, charging = true)))
        assertEquals(alert(LEFT to 7), send(level(7)))
        assertEquals(quiet(), send(level(8, charging = true)))
        assertEquals(quiet(), send(level(8)))
    }

    @Test fun aRememberedCaseIsNotAReading() {
        val charging = AirPodsState(ConnectionPhase.CONNECTED, caseBattery = level(10, charging = true))
        assertEquals(quiet(), monitor.update(charging, 20))
        val closed = charging.copy(caseBattery = level(10, charging = null), caseRemembered = true)
        assertEquals(quiet(), monitor.update(closed, 20))
    }

    @Test fun rearmsTenPointsAbove() {
        send(level(15))
        assertEquals(quiet(), send(level(24)))
        assertEquals(quiet(), send(level(15)))
        assertEquals(quiet(), send(level(25, charging = true)))
        assertEquals(alert(LEFT to 15), send(level(15)))
    }

    @Test fun missingReadingKeepsTheLastOne() {
        send(case = level(10))
        assertEquals(quiet(CASE to 10), send(level(50)))
        assertEquals(alert(LEFT to 12, CASE to 10), send(level(12)))
    }

    @Test fun flappingNeverRepeats() {
        assertEquals(alert(LEFT to 15), send(level(15)))
        repeat(20) {
            assertEquals(quiet(), drop())
            now += LowBatteryMonitor.NEW_SESSION - 1
            assertEquals(quiet(), send(level(15 - it / 4)))
            now += 60_000
        }
        // Another slot is news, and the notification then lists everything low.
        assertEquals(alert(LEFT to 11, RIGHT to 15), send(level(11), level(15)))
    }

    @Test fun aRealDisconnectionStartsOver() {
        send(level(15))
        drop()
        now += 60_000
        drop(ConnectionPhase.DISCONNECTED) // The gap counts from the end of the session.
        now += LowBatteryMonitor.NEW_SESSION - 60_000
        assertEquals(alert(LEFT to 14), send(level(14)))
    }

    @Test fun raisingTheThreshold() {
        send(level(14), level(18))
        threshold = 20
        assertEquals(alert(LEFT to 14, RIGHT to 18), send(level(14), level(18)))
        threshold = 15
        assertEquals(quiet(LEFT to 14), send(level(14), level(18)))
        threshold = 20
        assertEquals(quiet(LEFT to 14), send(level(14), level(18)))
    }

    @Test fun loweringTheThresholdStillWarnsLater() {
        threshold = 20
        assertEquals(alert(LEFT to 20), send(level(20)))
        threshold = 15
        assertEquals(quiet(), send(level(18)))
        assertEquals(alert(LEFT to 15), send(level(15)))
        threshold = 20
        assertEquals(quiet(LEFT to 15), send(level(15)))
    }

    @Test fun loweringBelowAKnownLevelIsNotNews() {
        threshold = 20
        send(level(20))
        send(level(12))
        threshold = 15
        assertEquals(quiet(LEFT to 12), send(level(12)))
    }

    @Test fun turnedOff() {
        send(level(12))
        threshold = null
        assertEquals(quiet(), send(level(12)))
        threshold = 15
        assertEquals(quiet(), send(level(12)))
        threshold = null
        assertEquals(quiet(), send(level(100)))
        threshold = 15
        assertEquals(alert(LEFT to 12), send(level(12)))
    }
}
