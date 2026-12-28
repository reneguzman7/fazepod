package dev.fazepod.protocol

import dev.fazepod.protocol.LidGate.Action.*
import org.junit.Assert.*
import org.junit.Test

class LidGateTest {
    @Test fun repeatsAndUnknownDoNotReopen() {
        val gate = LidGate()
        assertEquals(OPEN, gate.accept("a", true, 0))
        assertEquals(IGNORE, gate.accept("a", null, 500))
        assertEquals(UPDATE, gate.accept("a", true, 10000))
        assertEquals(CLOSE, gate.accept("a", false, 11000))
        assertEquals(OPEN, gate.accept("a", true, 12000))
    }

    @Test fun ambiguityAndRotation() {
        val gate = LidGate()
        assertEquals(OPEN, gate.accept("a", true, 0))
        assertEquals(CLOSE, gate.accept("b", true, 300))
        assertEquals(OPEN, gate.accept("b", true, 4000))
        assertEquals(UPDATE, gate.accept("c", true, 9000))
        assertEquals(OPEN, gate.accept("d", true, 40000))
    }

    @Test fun rotatedAddressIsTheSameCase() {
        val gate = LidGate()
        assertEquals(CLOSE, gate.accept("a", false, 0, look = "80/70"))
        assertEquals(OPEN, gate.accept("b", true, 300, look = "80/70"))
        assertEquals(CLOSE, gate.accept("c", true, 600, look = "10/20"))
    }

    @Test fun devicesWithoutALidNeverInterfere() {
        val gate = LidGate()
        assertEquals(IGNORE, gate.accept("worn", null, 0))
        assertEquals(OPEN, gate.accept("a", true, 100))
        assertEquals(IGNORE, gate.accept("headphones", null, 200))
        assertEquals(UPDATE, gate.accept("a", true, 300))
        assertEquals(CLOSE, gate.accept("b", true, 400))
    }
}
