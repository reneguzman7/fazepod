package dev.fazepod.bluetooth

import dev.fazepod.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SimulatorTest {
    private val settings = FakeSettings("device" to MAC)

    private fun TestScope.controller(radio: FakeRadio) = podsController(radio, settings, FakePlayer())

    @Test fun simulationEndsTheRealSessionAndItsScan() = runTest {
        val radio = FakeRadio().apply { next = { FakeLink { awaitCancellation() } } }
        val pods = controller(radio)
        pods.visible(true)
        pods.enable(true)
        runCurrent()
        assertEquals(1, radio.scanning)
        pods.simulation(true)
        runCurrent()
        assertEquals(0, radio.scanning)
        assertTrue(radio.links.single().closed)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertEquals(AirPodsState(), pods.session.value)
        assertEquals(true, settings.values["fake"])
    }

    @Test fun simulatorShowsWhatEachModelHas() = runTest {
        val pods = controller(FakeRadio())
        pods.simulation(true)
        runCurrent()
        assertEquals(TransportCapabilities.FullAapControl, pods.capabilities.value)
        pods.simulateModel(AppleAudioModel.MAX_USB_C)
        runCurrent()
        val headphones = pods.state.value
        assertNotNull(headphones.single)
        assertNull(headphones.left)
        assertNull(headphones.caseBattery)
        assertNull(headphones.awareness)
        assertNotNull(headphones.noise)
        pods.simulateModel(AppleAudioModel.AIRPODS_2)
        runCurrent()
        assertNull(pods.state.value.single)
        assertNull(pods.state.value.noise)
        assertNotNull(pods.state.value.left)
    }

    @Test fun theSimulatorNeverNeedsARecovery() = runTest {
        val radio = FakeRadio().apply { linked = true }
        val pods = controller(radio)
        pods.simulation(true)
        pods.enable(true)
        pods.simulate(ConnectionPhase.RETRYING)
        pods.recover()
        pods.reconnect()
        advanceTimeBy(20_000)
        assertFalse(pods.needsReconnect.value)
        assertEquals(ConnectionPhase.RETRYING, pods.state.value.phase)
        assertTrue(radio.links.isEmpty())
    }

    @Test fun theSavedSimulatorReturns() = runTest {
        settings.values["fake"] = true
        val radio = FakeRadio()
        val pods = controller(radio)
        pods.enable(true)
        runCurrent()
        assertTrue(pods.fake.value)
        assertEquals(ConnectionPhase.CONNECTED, pods.state.value.phase)
        assertTrue(radio.links.isEmpty())
        pods.simulate(ConnectionPhase.RETRYING)
        runCurrent()
        assertEquals(ConnectionPhase.RETRYING, pods.state.value.phase)
    }
}
