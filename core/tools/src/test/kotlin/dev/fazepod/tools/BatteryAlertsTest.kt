package dev.fazepod.tools

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.ConnectionPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BatteryAlertsTest {
    private class Store(override var threshold: Int?) : AlertStore

    private class Sink : AlertSink {
        val log = mutableListOf<String>()
        override fun show(levels: Map<BatterySlot, Int>, alert: Boolean) {
            log += (if (alert) "alert " else "refresh ") + levels
        }
        override fun clear() { log += "clear" }
    }

    private val store = Store(15)
    private val sink = Sink()
    private val state = MutableStateFlow(AirPodsState())

    private fun TestScope.alerts() = BatteryAlerts(
        store, sink, state,
        CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler)),
    ) { 0L }.also { runCurrent() }

    private fun TestScope.report(value: AirPodsState) {
        state.value = value
        runCurrent()
    }

    private fun battery(left: Int, right: Int, charging: Boolean = false) = AirPodsState(
        phase = ConnectionPhase.CONNECTED,
        left = BatteryLevel(left, charging, false), right = BatteryLevel(right, charging, false),
    )

    @Test fun notificationFollowsTheSession() = runTest {
        alerts()
        report(battery(50, 50))
        report(battery(14, 13))
        report(battery(14, 13).copy(lidOpen = true))
        report(battery(14, 12))
        report(AirPodsState())
        assertEquals(
            listOf("clear", "alert {LEFT=14, RIGHT=13}", "refresh {LEFT=14, RIGHT=12}", "clear"), sink.log,
        )
    }

    @Test fun chargingRemovesIt() = runTest {
        alerts()
        report(battery(14, 13))
        report(battery(15, 14, charging = true))
        assertEquals("clear", sink.log.last())
    }

    @Test fun thresholdIsSavedAndApplied() = runTest {
        val alerts = alerts()
        assertEquals(15, alerts.threshold.value)
        report(battery(18, 50))
        assertEquals(listOf("clear"), sink.log)
        alerts.setThreshold(20)
        runCurrent()
        assertEquals(20, store.threshold)
        assertEquals(20, alerts.threshold.value)
        assertEquals("alert {LEFT=18}", sink.log.last())
        alerts.setThreshold(null)
        runCurrent()
        assertEquals(null, store.threshold)
        assertEquals("clear", sink.log.last())
    }

    @Test fun onlyKnownThresholds() = runTest {
        val alerts = alerts()
        assertThrows(IllegalArgumentException::class.java) { alerts.setThreshold(50) }
        assertEquals(15, store.threshold)
    }
}
