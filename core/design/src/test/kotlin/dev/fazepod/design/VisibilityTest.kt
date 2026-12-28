package dev.fazepod.design

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.NoiseControlMode.*
import org.junit.Assert.*
import org.junit.Test

class VisibilityTest {
    private val level = BatteryLevel(70, false, false)
    private val undetected = listOf(null, AppleAudioModel.UNKNOWN)

    @Test fun earbudsShowBothSidesAndTheCase() {
        val expected = listOf(BatterySlot.LEFT, BatterySlot.RIGHT, BatterySlot.CASE)
        assertEquals(expected, batterySlots(AppleAudioModel.PRO_2_USB_C, AirPodsState()))
        undetected.forEach { assertEquals(expected, batterySlots(it, AirPodsState(left = level))) }
    }

    @Test fun overEarShowsOneBattery() {
        val state = AirPodsState(single = level)
        assertEquals(listOf(BatterySlot.SINGLE), batterySlots(AppleAudioModel.MAX_USB_C, AirPodsState()))
        undetected.forEach { assertEquals(listOf(BatterySlot.SINGLE), batterySlots(it, state)) }
        assertEquals(level, state.level(BatterySlot.SINGLE))
    }

    @Test fun uncataloguedOverEarUsesTheOverEarOutline() {
        val state = AirPodsState(model = AppleAudioModel.UNKNOWN, single = level)
        assertEquals(R.drawable.ic_device_max, silhouetteOf(state.model, state))
        assertEquals(R.drawable.ic_device_max, silhouetteOf(AppleAudioModel.MAX_2, AirPodsState()))
        assertEquals(R.drawable.ic_device_classic, silhouetteOf(null, AirPodsState(left = level)))
        assertEquals(R.drawable.ic_device_classic, silhouetteOf(AppleAudioModel.AIRPODS_5, AirPodsState()))
        assertEquals(R.drawable.ic_device_pro, silhouetteOf(AppleAudioModel.PRO_1, AirPodsState()))
    }

    @Test fun onlyTheCaseIsRemembered() {
        val state = AirPodsState(left = level, caseBattery = level, caseRemembered = true)
        assertEquals(listOf(BatterySlot.CASE), BatterySlot.entries.filter { state.isRemembered(it) })
        assertFalse(state.copy(caseRemembered = false).isRemembered(BatterySlot.CASE))
        assertFalse(state.copy(caseBattery = null).isRemembered(BatterySlot.CASE))
    }

    @Test fun modesFollowTheModel() {
        assertEquals(listOf(OFF, TRANSPARENCY, ADAPTIVE, ANC), noiseModes(AppleAudioModel.PRO_3, null))
        assertEquals(listOf(OFF, TRANSPARENCY, ANC), noiseModes(AppleAudioModel.PRO_1, null))
        assertEquals(listOf(OFF, TRANSPARENCY, ANC), noiseModes(AppleAudioModel.MAX_LIGHTNING, ANC))
        assertTrue(noiseModes(AppleAudioModel.AIRPODS_3, null).isEmpty())
    }

    @Test fun reportedModeIsAlwaysOffered() {
        assertTrue(ADAPTIVE in noiseModes(AppleAudioModel.PRO_1, ADAPTIVE))
        assertEquals(listOf(ANC), noiseModes(AppleAudioModel.AIRPODS_4, ANC))
    }

    @Test fun undetectedModelKeepsAWorkingSession() {
        undetected.forEach {
            assertEquals(4, noiseModes(it, TRANSPARENCY).size)
            assertTrue(noiseModes(it, null).isEmpty())
            assertTrue(showsAwareness(it, AirPodsState(noise = ANC)))
            assertFalse(showsAwareness(it, AirPodsState()))
        }
    }

    @Test fun awarenessNeedsTheModelOrAReport() {
        assertTrue(showsAwareness(AppleAudioModel.PRO_2_LIGHTNING, AirPodsState()))
        assertFalse(showsAwareness(AppleAudioModel.PRO_1, AirPodsState(noise = ANC)))
        assertTrue(showsAwareness(AppleAudioModel.PRO_1, AirPodsState(awareness = false)))
    }
}
