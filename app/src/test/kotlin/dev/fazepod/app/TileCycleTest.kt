package dev.fazepod.app

import dev.fazepod.model.NoiseControlMode.*
import dev.fazepod.system.defaultCycle
import org.junit.Assert.*
import org.junit.Test

class TileCycleTest {
    @Test fun survivesSavingAndBadData() {
        for (cycle in listOf(listOf(ANC, OFF), listOf(TRANSPARENCY, OFF), listOf(ANC, TRANSPARENCY, ADAPTIVE, OFF))) {
            assertEquals(cycle, decodeCycle(encodeCycle(cycle)))
        }
        for (bad in listOf(null, "", "ANC", "ANC,NEW", "x,y")) assertEquals(defaultCycle, decodeCycle(bad))
    }
}
