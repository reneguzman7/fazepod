package dev.fazepod.popup

import dev.fazepod.model.*
import org.junit.Assert.*
import org.junit.Test

class ReadingsTest {
    private val estimate = BatteryLevel(80, true, true)
    private val exact = BatteryLevel(83, false, false)
    private val ble = AirPodsState(left = estimate, caseBattery = estimate)
    private val connected = AirPodsState(phase = ConnectionPhase.CONNECTED, left = exact)
    private val card = PopupData("Test", ble)

    @Test fun preferConfirmedPerComponent() {
        val popup = card.withReadings(connected, ble)
        assertEquals(exact, popup.batteries.left)
        assertEquals(estimate, popup.batteries.caseBattery)
        assertNull(popup.batteries.right)
        assertFalse(popup.nearby)
    }

    @Test fun lossDoesNotKeepStaleExactLevels() {
        val popup = card.withReadings(connected, ble).withReadings(AirPodsState(), ble)
        assertEquals(estimate, popup.batteries.left)
        assertTrue(popup.nearby)
    }

    @Test fun overEarKeepsItsSingleBattery() {
        val max = AirPodsState(model = AppleAudioModel.MAX_USB_C, single = estimate)
        val session = AirPodsState(phase = ConnectionPhase.CONNECTED)
        val popup = card.withReadings(session, max)
        assertEquals(AppleAudioModel.MAX_USB_C, popup.batteries.model)
        assertEquals(estimate, popup.batteries.single)
        assertEquals(exact, card.withReadings(session.copy(single = exact), max).batteries.single)
    }

    @Test fun anotherFamilyNearbyIsIgnored() {
        val session = connected.copy(model = AppleAudioModel.PRO_2_USB_C)
        val popup = card.withReadings(session, AirPodsState(model = AppleAudioModel.MAX_USB_C, single = estimate))
        assertNull(popup.batteries.single)
        assertEquals(exact, popup.batteries.left)
    }

    @Test fun uncataloguedOverEarIsRecognizedByItsBattery() {
        val unknown = AirPodsState(model = AppleAudioModel.UNKNOWN, single = estimate)
        val max = AirPodsState(phase = ConnectionPhase.CONNECTED, model = AppleAudioModel.MAX_2)
        assertEquals(estimate, card.withReadings(max, unknown).batteries.single)
        val pro = connected.copy(model = AppleAudioModel.PRO_3)
        assertNull(card.withReadings(pro, unknown).batteries.single)
    }

    @Test fun aRememberedCaseStaysUntilOneNearbyReports() {
        val last = BatteryLevel(64, null, false)
        val session = connected.copy(caseBattery = last, caseRemembered = true)
        val alone = card.withReadings(session, null).batteries
        assertEquals(last, alone.caseBattery)
        assertTrue(alone.caseRemembered)
        val open = card.withReadings(session, ble).batteries
        assertEquals(estimate, open.caseBattery)
        assertFalse(open.caseRemembered)
        val live = card.withReadings(connected.copy(caseBattery = exact), ble).batteries
        assertEquals(exact, live.caseBattery)
    }

    @Test fun previewIndependentOfDevice() {
        val preview = card.copy(preview = true)
        assertEquals(preview, preview.withReadings(connected, null))
    }
}
