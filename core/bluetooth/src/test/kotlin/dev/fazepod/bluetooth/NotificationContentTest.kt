package dev.fazepod.bluetooth

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.EarDetectionState
import dev.fazepod.model.NoiseControlMode
import org.junit.Assert.*
import org.junit.Test

class NotificationContentTest {
    private val connected = AirPodsState(
        phase = ConnectionPhase.CONNECTED,
        model = AppleAudioModel.PRO_2_USB_C,
        left = BatteryLevel(80, false, false),
        right = BatteryLevel(75, true, false),
        caseBattery = BatteryLevel(60, false, false),
        ears = EarDetectionState(false, false, 0),
    )

    @Test fun earbudsSurroundTheCase() {
        val blocks = notificationBlocks(connected)
        val order = listOf(NotificationSlot.LEFT, NotificationSlot.CASE, NotificationSlot.RIGHT)
        assertEquals(order, blocks.map { it.slot })
        assertEquals(listOf("80%", "60%", "75%"), blocks.map { it.percentText })
        assertEquals(listOf(null, null, NotificationMark.CHARGING), blocks.map { it.mark })
        assertFalse(blocks.any { it.remembered })
    }

    @Test fun onlyAReconnectionKeepsIt() {
        assertNull(notificationGrace(ConnectionPhase.CONNECTED))
        assertEquals(notificationGrace(ConnectionPhase.RETRYING), notificationGrace(ConnectionPhase.CONNECTING))
        assertTrue(notificationGrace(ConnectionPhase.RETRYING)!! > 0)
        val over = listOf(ConnectionPhase.DISCONNECTED, ConnectionPhase.BLUETOOTH_OFF, ConnectionPhase.UNSUPPORTED)
        assertTrue(over.all { notificationGrace(it) == 0L })
    }

    @Test fun caseWithoutValueDisappears() {
        val blocks = notificationBlocks(connected.copy(caseBattery = null))
        assertEquals(listOf(NotificationSlot.LEFT, NotificationSlot.RIGHT), blocks.map { it.slot })
    }

    @Test fun rememberedCaseIsNotLive() {
        val state = connected.copy(caseBattery = BatteryLevel(60, null, false), caseRemembered = true)
        assertEquals(listOf(false, true, false), notificationBlocks(state).map { it.remembered })
        assertNotEquals(notificationBlocks(connected), notificationBlocks(state))
    }

    @Test fun unknownEarbudKeepsItsPlace() {
        val left = notificationBlocks(connected.copy(left = null)).first()
        assertNull(left.percent)
        assertEquals("—", left.percentText)
    }

    @Test fun estimateIsMarked() {
        val state = connected.copy(left = BatteryLevel(70, null, true))
        assertEquals("≈70%", notificationBlocks(state).first().percentText)
    }

    @Test fun chargingWinsOverWorn() {
        val marks = notificationBlocks(connected.copy(ears = EarDetectionState(true, true, 2))).map { it.mark }
        assertEquals(listOf(NotificationMark.WORN, null, NotificationMark.CHARGING), marks)
    }

    @Test fun oneWornEarbudWithoutItsSideIsNotGuessed() {
        val state = connected.copy(right = BatteryLevel(75, false, false), ears = EarDetectionState(null, null, 1))
        assertTrue(notificationBlocks(state).all { it.mark == null })
        val sided = state.copy(ears = EarDetectionState(false, true, 1))
        assertEquals(listOf(null, null, NotificationMark.WORN_ESTIMATE), notificationBlocks(sided).map { it.mark })
    }

    @Test fun headphonesHaveOneBattery() {
        val single = BatteryLevel(40, false, false)
        for (model in listOf(AppleAudioModel.MAX_2, AppleAudioModel.UNKNOWN)) {
            val state = AirPodsState(model = model, single = single, ears = EarDetectionState(true, true, 2))
            val expected = NotificationBlock(
                NotificationSlot.HEADPHONES, R.drawable.ic_notification_headphones, 40, mark = NotificationMark.WORN,
            )
            assertEquals(listOf(expected), notificationBlocks(state))
        }
        assertEquals("—", notificationBlocks(AirPodsState(model = AppleAudioModel.MAX_USB_C)).single().percentText)
    }

    @Test fun drawingFollowsTheModel() {
        assertEquals(R.drawable.ic_notification_left_pro, notificationBlocks(connected).first().icon)
        val classic = notificationBlocks(connected.copy(model = AppleAudioModel.AIRPODS_4))
        assertEquals(R.drawable.ic_notification_left_classic, classic.first().icon)
        assertEquals(R.drawable.ic_notification_right_classic, classic.last().icon)
    }

    @Test fun invisibleChangesDoNotPostAgain() {
        val other = connected.copy(noise = NoiseControlMode.ANC, awareness = true, lidOpen = true)
        assertEquals(notificationBlocks(connected), notificationBlocks(other))
    }
}
