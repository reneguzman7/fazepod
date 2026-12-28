package dev.fazepod.widgets

import dev.fazepod.design.BatterySlot
import dev.fazepod.model.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetSnapshotTest {
    private val live = AirPodsState(
        phase = ConnectionPhase.CONNECTED,
        model = AppleAudioModel.PRO_2_USB_C,
        left = BatteryLevel(87, false, false),
        right = BatteryLevel(82, null, false),
        caseBattery = BatteryLevel(64, true, false),
        noise = NoiseControlMode.ANC,
    )
    private val connected = snapshot(live)

    private fun snapshot(
        state: AirPodsState,
        model: AppleAudioModel? = null,
        capabilities: TransportCapabilities = TransportCapabilities.FullAapControl,
        device: Int? = 1,
        name: String? = "Pods",
        simulated: Boolean = false,
        previous: WidgetSnapshot = WidgetSnapshot(),
    ) = widgetSnapshot(state, model, capabilities, device, name, simulated, previous)

    @Test fun liveValuesPassThrough() {
        assertTrue(connected.connected)
        assertEquals(87, connected.left?.percent)
        assertEquals(true, connected.case?.charging)
        assertEquals(NoiseControlMode.ANC, connected.mode)
        assertEquals(listOf(BatterySlot.LEFT, BatterySlot.RIGHT, BatterySlot.CASE), connected.slots)
    }

    @Test fun lastLevelsStayWithoutLookingLive() {
        val lost = snapshot(AirPodsState(), name = null, previous = connected)
        assertFalse(lost.connected)
        assertEquals(87, lost.left?.percent)
        assertEquals(64, lost.case?.percent)
        assertNull(lost.case?.charging)
        assertNull(lost.mode)
        assertTrue(lost.modes.isEmpty())
        assertEquals("Pods", lost.name)
        assertEquals(AppleAudioModel.PRO_2_USB_C, lost.model)
    }

    @Test fun estimatesReplaceTheLastLevelsAsAWhole() {
        val nearby = AirPodsState(model = AppleAudioModel.PRO_3, left = BatteryLevel(50, false, true))
        val seen = snapshot(nearby, previous = connected)
        assertEquals(50, seen.left?.percent)
        assertNull(seen.right)
        assertFalse(seen.connected)
    }

    @Test fun aConnectionWithoutLevelsDoesNotShowOldOnes() {
        assertNull(snapshot(AirPodsState(phase = ConnectionPhase.CONNECTED), previous = connected).left)
    }

    @Test fun anotherDeviceOrTheSimulatorStartsEmpty() {
        assertNull(snapshot(AirPodsState(), device = 2, previous = connected).left)
        val simulated = snapshot(AirPodsState(), device = null, simulated = true, name = null, previous = connected)
        assertNull(simulated.left)
        assertNull(simulated.name)
    }

    @Test fun aNearbyModelNeverReplacesTheKnownOne() {
        val nearby = AirPodsState(model = AppleAudioModel.AIRPODS_3)
        assertEquals(AppleAudioModel.PRO_3, snapshot(nearby, model = AppleAudioModel.PRO_3).model)
        assertEquals(AppleAudioModel.AIRPODS_3, snapshot(nearby).model)
        val unverified = AirPodsState(phase = ConnectionPhase.CONNECTED, model = AppleAudioModel.UNKNOWN)
        assertEquals(AppleAudioModel.PRO_3, snapshot(unverified, model = AppleAudioModel.PRO_3).model)
        assertEquals(AppleAudioModel.UNKNOWN, snapshot(unverified).model)
    }

    @Test fun oneBatteryUsesOneSlotEvenForAnUncataloguedModel() {
        val state = AirPodsState(model = AppleAudioModel.UNKNOWN, single = BatteryLevel(70, null, true))
        assertEquals(listOf(BatterySlot.SINGLE), snapshot(state).slots)
        assertEquals(70, snapshot(AirPodsState(), previous = snapshot(state)).single?.percent)
        val headphones = AirPodsState(phase = ConnectionPhase.CONNECTED, model = AppleAudioModel.MAX_2)
        assertEquals(listOf(BatterySlot.SINGLE), snapshot(headphones).slots)
    }

    @Test fun buttonsNeedASessionWithFullControl() {
        assertEquals(4, connected.modes.size)
        assertTrue(snapshot(live, capabilities = TransportCapabilities.Unknown).modes.isEmpty())
        val blocked = TransportCapabilities.BleOnly(UnsupportedReason.API_BLOCKED)
        assertTrue(snapshot(live, capabilities = blocked).modes.isEmpty())
        assertTrue(snapshot(live.copy(phase = ConnectionPhase.RETRYING)).modes.isEmpty())
    }

    @Test fun buttonsFollowTheModel() {
        val pro1 = snapshot(live.copy(model = AppleAudioModel.PRO_1)).modes
        assertFalse(NoiseControlMode.ADAPTIVE in pro1)
        assertTrue(NoiseControlMode.OFF in pro1)
        assertTrue(snapshot(live.copy(model = AppleAudioModel.AIRPODS_3, noise = null)).modes.isEmpty())
        // A report proves that an undetected model has the modes.
        assertTrue(snapshot(live.copy(model = null)).modes.isNotEmpty())
        assertTrue(snapshot(live.copy(model = null, noise = null)).modes.isEmpty())
    }

    @Test fun theFirstSnapshotAlreadyShowsLevelsAndButtons() {
        val first = snapshot(live, previous = WidgetSnapshot())
        assertEquals(87, first.left?.percent)
        assertEquals(4, first.modes.size)
    }

    @Test fun aRememberedCaseKeepsItsValueAndSaysSo() {
        val absent = live.copy(caseBattery = BatteryLevel(64, null, false), caseRemembered = true)
        val remembered = snapshot(absent)
        assertEquals(64, remembered.case?.percent)
        assertTrue(remembered.caseRemembered)
        assertTrue(remembered.readings.caseRemembered)
        assertFalse(connected.caseRemembered)
        assertTrue(snapshot(AirPodsState(), previous = remembered).caseRemembered)
        assertFalse(snapshot(live, previous = remembered).caseRemembered)
        assertFalse(snapshot(live.copy(caseBattery = null), previous = remembered).caseRemembered)
    }

    @Test fun whatTheWidgetDoesNotDrawIsNotAChange() {
        val worn = live.copy(ears = EarDetectionState(true, true, 2), awareness = true, lidOpen = true)
        assertEquals(connected, snapshot(worn))
    }

    @Test fun survivesStorage() {
        val single = WidgetSnapshot(single = BatteryLevel(5, null, true), simulated = true)
        val remembered = connected.copy(caseRemembered = true)
        for (value in listOf(WidgetSnapshot(), connected, single, remembered)) {
            assertEquals(value, decodeSnapshot(value.encode()))
        }
        assertEquals("a b", decodeSnapshot(connected.copy(name = "a\nb").encode())?.name)
    }

    @Test fun aSnapshotOf06IsDropped() {
        val old = listOf(
            "1", "FREE", "1", "false", "true", "true", "PRO_3", "87,,false", "82,,false",
            "64,true,false", "", "ANC", "Pods",
        )
        assertNull(decodeSnapshot(old.joinToString("\n")))
    }

    @Test fun rejectsForeignTextAndForgetsUnknownNames() {
        assertNull(decodeSnapshot(null))
        assertNull(decodeSnapshot(""))
        assertNull(decodeSnapshot("9" + connected.encode().drop(1)))
        assertNull(decodeSnapshot(connected.encode().substringBeforeLast('\n')))
        val renamed = decodeSnapshot(connected.encode().replace("PRO_2_USB_C", "PRO_9").replace("87,", "870,"))
        assertNull(renamed?.model)
        assertNull(renamed?.left)
        assertEquals(82, renamed?.right?.percent)
    }
}
