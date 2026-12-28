package dev.fazepod.settings

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.EarSide
import dev.fazepod.model.FindStart
import dev.fazepod.model.NoiseControlMode
import dev.fazepod.model.NoiseControlMode.*
import org.junit.Assert.*
import org.junit.Test

class SettingsRulesTest {
    private val all = NoiseControlMode.entries

    @Test fun tileKeepsAtLeastTwoModes() {
        assertEquals(listOf(ANC, TRANSPARENCY, OFF), changeCycle(listOf(ANC, OFF), all, TRANSPARENCY))
        assertEquals(listOf(ANC, OFF), changeCycle(listOf(ANC, TRANSPARENCY, OFF), all, TRANSPARENCY))
        assertNull(changeCycle(listOf(ANC, OFF), all, OFF))
    }

    @Test fun onlyModesOfTheModelCount() {
        val older = listOf(OFF, TRANSPARENCY, ANC)
        // Adaptive was saved for another pair. It stays, but the tile skips it here.
        assertNull(changeCycle(listOf(ANC, TRANSPARENCY, ADAPTIVE), older, ANC))
        assertEquals(
            listOf(ANC, ADAPTIVE, OFF), changeCycle(listOf(ANC, TRANSPARENCY, ADAPTIVE, OFF), older, TRANSPARENCY),
        )
        assertEquals(listOf(ANC, TRANSPARENCY, ADAPTIVE), changeCycle(listOf(ANC, ADAPTIVE), older, TRANSPARENCY))
    }

    @Test fun overEarModelsHaveOneButton() {
        assertEquals(listOf(EarSide.BOTH), finderSides(AppleAudioModel.MAX_2, AirPodsState()))
        assertEquals(
            listOf(EarSide.BOTH),
            finderSides(AppleAudioModel.UNKNOWN, AirPodsState(single = BatteryLevel(50, null, true))),
        )
        for (model in listOf(null, AppleAudioModel.PRO_3)) {
            assertEquals(listOf(EarSide.LEFT, EarSide.RIGHT, EarSide.BOTH), finderSides(model, AirPodsState()))
        }
    }

    @Test fun onlyFailuresHaveAMessage() {
        assertNull(FindStart.PLAYING.problem)
        assertNull(FindStart.NEEDS_CONFIRMATION.problem)
        assertEquals(R.string.finder_no_output, FindStart.NO_BLUETOOTH_OUTPUT.problem)
        assertEquals(R.string.finder_busy, FindStart.AUDIO_BUSY.problem)
    }

    @Test fun lowVolumeIsBelowThirtyPercent() {
        assertTrue(isLow(0f))
        assertTrue(isLow(.29f))
        assertFalse(isLow(.3f))
        assertFalse(isLow(1f))
    }
}
