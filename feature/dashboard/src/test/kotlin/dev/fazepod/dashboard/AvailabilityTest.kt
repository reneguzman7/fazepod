package dev.fazepod.dashboard

import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.TransportCapabilities
import dev.fazepod.model.UnsupportedReason
import org.junit.Assert.*
import org.junit.Test

class AvailabilityTest {
    private val limited = TransportCapabilities.BleOnly(UnsupportedReason.STACK_REJECTED)

    @Test fun batteryOnlyExplainsTheReason() {
        assertEquals(UnsupportedReason.STACK_REJECTED, limitation(ConnectionPhase.DISCONNECTED, limited))
        assertFalse(showsControls(ConnectionPhase.DISCONNECTED, limited))
    }

    @Test fun unknownIsNotAnError() {
        assertNull(limitation(ConnectionPhase.CONNECTING, TransportCapabilities.Unknown))
        assertTrue(showsControls(ConnectionPhase.CONNECTING, TransportCapabilities.Unknown))
        assertFalse(showsControls(ConnectionPhase.UNSUPPORTED, TransportCapabilities.Unknown))
    }

    @Test fun workingSessionKeepsItsControls() {
        assertNull(limitation(ConnectionPhase.CONNECTED, limited))
        assertTrue(showsControls(ConnectionPhase.CONNECTED, limited))
    }
}
