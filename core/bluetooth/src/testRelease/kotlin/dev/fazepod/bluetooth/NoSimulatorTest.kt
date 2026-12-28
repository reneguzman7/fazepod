package dev.fazepod.bluetooth

import dev.fazepod.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NoSimulatorTest {
    /** A debug build may have saved the setting, and the public calls still exist. */
    @Test fun nothingTurnsTheSimulatorOn() = runTest {
        val settings = FakeSettings("device" to MAC, "fake" to true)
        val pods = podsController(FakeRadio(), settings, FakePlayer())
        assertNull(createSimulator())
        assertFalse(pods.fake.value)
        pods.simulation(true)
        pods.simulateModel(AppleAudioModel.PRO_2_USB_C)
        pods.simulate(ConnectionPhase.CONNECTED)
        runCurrent()
        assertFalse(pods.fake.value)
        assertEquals(AirPodsState(), pods.state.value)
        assertEquals(TransportCapabilities.Unknown, pods.capabilities.value)
    }
}
