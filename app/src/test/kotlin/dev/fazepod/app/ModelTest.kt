package dev.fazepod.app

import dev.fazepod.model.*
import dev.fazepod.model.AppleAudioModel.*
import org.junit.Assert.*
import org.junit.Test

class ModelTest {
    private fun profile(model: AppleAudioModel?) = DeviceProfile("mac", "Pods", model)
    private fun state(model: AppleAudioModel?, phase: ConnectionPhase) = AirPodsState(phase, model)

    @Test fun nearbyModelNeverReplacesTheSavedOne() {
        val nearby = state(AIRPODS_3, ConnectionPhase.DISCONNECTED)
        assertEquals(PRO_2_USB_C, modelOf(nearby, profile(PRO_2_USB_C), false))
        assertEquals(AIRPODS_3, modelOf(nearby, profile(null), false))
        assertEquals(AIRPODS_3, modelOf(nearby, null, false))
    }

    @Test fun sessionAndSimulatorWin() {
        assertEquals(PRO_3, modelOf(state(PRO_3, ConnectionPhase.CONNECTED), profile(PRO_1), false))
        assertEquals(PRO_1, modelOf(state(UNKNOWN, ConnectionPhase.CONNECTED), profile(PRO_1), false))
        assertEquals(MAX_2, modelOf(state(MAX_2, ConnectionPhase.DISCONNECTED), profile(PRO_1), true))
        assertNull(modelOf(AirPodsState(), null, false))
    }
}
