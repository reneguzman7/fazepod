package dev.fazepod.bluetooth

import dev.fazepod.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class FakeTest {
    @Test fun controlsAndReconnect() = runBlocking {
        val fake = FakeAirPodsTransport(AppleAudioModel.PRO_2_LIGHTNING)
        fake.setNoise(NoiseControlMode.ADAPTIVE)
        fake.setAwareness(true)
        assertEquals(NoiseControlMode.ADAPTIVE, fake.state.value.noise)
        assertEquals(true, fake.state.value.awareness)
        fake.simulate(ConnectionPhase.RETRYING)
        fake.setAwareness(true)
        assertNull(fake.state.value.awareness)
        fake.simulate(ConnectionPhase.CONNECTED)
        assertEquals(AppleAudioModel.PRO_2_LIGHTNING, fake.state.value.model)
        assertNotNull(fake.state.value.left)
    }
}
