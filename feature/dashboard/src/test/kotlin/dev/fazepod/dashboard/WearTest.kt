package dev.fazepod.dashboard

import dev.fazepod.design.BatterySlot
import dev.fazepod.model.EarDetectionState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WearTest {
    @Test fun unknownSidesAndTheCaseSayNothing() {
        BatterySlot.entries.forEach { assertNull(wearOf(it, EarDetectionState())) }
        assertNull(wearOf(BatterySlot.CASE, EarDetectionState(true, true, 2)))
    }

    @Test fun onlyNoneOrBothAreCertain() {
        assertEquals(Wear(R.string.in_ear, false), wearOf(BatterySlot.LEFT, EarDetectionState(true, true, 2)))
        assertEquals(Wear(R.string.not_in_ear, false), wearOf(BatterySlot.RIGHT, EarDetectionState(false, false, 0)))
        assertEquals(Wear(R.string.in_ear, true), wearOf(BatterySlot.LEFT, EarDetectionState(true, false, 1)))
        assertEquals(Wear(R.string.not_in_ear, true), wearOf(BatterySlot.RIGHT, EarDetectionState(true, false)))
    }

    @Test fun headphonesHaveTheirOwnWords() {
        assertEquals(Wear(R.string.worn, false), wearOf(BatterySlot.SINGLE, EarDetectionState(true, true, 2)))
        assertEquals(Wear(R.string.not_worn, true), wearOf(BatterySlot.SINGLE, EarDetectionState(false, false)))
    }
}
