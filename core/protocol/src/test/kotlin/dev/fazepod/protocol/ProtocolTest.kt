package dev.fazepod.protocol

import dev.fazepod.model.*
import org.junit.Assert.*
import org.junit.Test

class ProtocolTest {
    private val lightning = advert("1420", status = 0x44, pods = 0x97, flags = 0x68, lid = 0x51)
    private val usb = advert("2420", status = 0x2B, pods = 0x6A, flags = 0x0F)
    private val parser = BleProximityParser()

    @Test fun revisions() {
        assertEquals(AppleAudioModel.PRO_2_LIGHTNING, parser.model(76, lightning))
        assertEquals(AppleAudioModel.PRO_2_USB_C, parser.model(76, usb))
        assertEquals(AppleAudioModel.UNKNOWN, parser.model(76, usb.copyOf().apply { this[3] = 0 }))
    }

    @Test fun rejectInvalid() {
        for (size in usb.indices) assertNull(parser.model(76, usb.copyOf(size)))
        assertNull(parser.model(77, usb))
        for (index in 0..2) { // Type, length and version.
            assertNull(parser.model(76, usb.copyOf().apply { this[index] = 0 }))
        }
    }

    @Test fun disconnectClearsAndRejectsLateConfirmation() {
        val active = AirPodsState(phase = ConnectionPhase.CONNECTED, noise = NoiseControlMode.ANC)
        val lost = AirPodsStateReducer.reduce(active, ProtocolEvent.Phase(ConnectionPhase.DISCONNECTED))
        assertEquals(AirPodsState(), lost)
        assertEquals(lost, AirPodsStateReducer.reduce(lost, ProtocolEvent.Awareness(true)))
    }
}

class FailureTest {
    private fun next(state: AirPodsState, phase: ConnectionPhase, failure: LinkFailure? = null) =
        AirPodsStateReducer.reduce(state, ProtocolEvent.Phase(phase, failure))

    @Test fun failureStaysUntilAnAnswer() {
        val failed = next(AirPodsState(ConnectionPhase.CONNECTING), ConnectionPhase.RETRYING, LinkFailure.SOCKET_CLOSED)
        val trying = next(failed, ConnectionPhase.CONNECTING)
        assertEquals(LinkFailure.SOCKET_CLOSED, trying.failure)
        assertNull(next(trying, ConnectionPhase.CONNECTED).failure)
        assertNull(next(trying, ConnectionPhase.DISCONNECTED).failure)
        val timeout = next(trying, ConnectionPhase.RETRYING, LinkFailure.HANDSHAKE_TIMEOUT)
        assertEquals(LinkFailure.HANDSHAKE_TIMEOUT, timeout.failure)
    }
}
