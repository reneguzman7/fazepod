package dev.fazepod.protocol

import dev.fazepod.model.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalStdlibApi::class)
class EngineTest {
    private val parser = BleProximityParser()
    private val stored = advert("1420", status = 0x44, pods = 0x97, flags = 0x68, lid = 0x51)
    private fun ble(bytes: ByteArray) = parser.parse(76, bytes)
    private fun decode(body: String) = AapFrameCodec.decode(("04000400" + body).hexToByteArray())

    @Test fun caseAndEars() {
        val closed = stored.copyOf().apply { this[8] = 0x59 }
        assertEquals(BatteryLevel(90, true, true), ble(stored)!!.left)
        assertEquals(BatteryLevel(80, true, true), ble(stored)!!.case)
        assertEquals(true, ble(stored)!!.open)
        assertEquals(false, ble(closed)!!.open)
        val both = ble(advert("1420", status = 0x2B, pods = 0x6A, flags = 0x0F))!!
        assertEquals(EarDetectionState(true, true), both.ears)
        assertNull(both.case)
        assertEquals(100, both.left!!.percent)
        assertEquals(60, both.right!!.percent)
        val one = ble(advert("2420", status = 0x02, pods = 0x3F, flags = 0x24))!!
        assertEquals(BatteryLevel(30, true, true), one.left)
        assertNull(one.right)
        assertEquals(EarDetectionState(false, true), one.ears)
        assertNull(one.open)
        assertNull(ble(advert("2420", status = 0x02, pods = 0x1B, flags = 0x24)))
    }

    @Test fun startupAndCommands() {
        assertEquals(listOf("00000400010002000000000000000000", "040004004d00d700000000000000",
            "040004000f00ffffffff"), AapFrameCodec.startup.map { AapFrameCodec.encode(it).toHexString() })
        listOf(NoiseControlMode.OFF, NoiseControlMode.ANC, NoiseControlMode.TRANSPARENCY,
            NoiseControlMode.ADAPTIVE).forEachIndexed { i, mode ->
            val bytes = AapFrameCodec.encode(Command.Noise(mode))
            assertEquals("0400040009000d0${i + 1}000000", bytes.toHexString())
            assertEquals(ProtocolEvent.Noise(mode), AapFrameCodec.decode(bytes))
        }
        assertEquals("0400040009003401000000", AapFrameCodec.encode(Command.AllowOff).toHexString())
        for (enabled in listOf(true, false)) {
            val bytes = AapFrameCodec.encode(Command.Awareness(enabled))
            assertEquals("04000400090028" + (if (enabled) "01" else "02") + "000000", bytes.toHexString())
            assertEquals(ProtocolEvent.Awareness(enabled), AapFrameCodec.decode(bytes))
        }
    }

    @Test fun reportsAndPrecedence() {
        var state = AirPodsState()
        fun accept(event: ProtocolEvent) { state = AirPodsStateReducer.reduce(state, event) }
        val nearby = ble(stored)!!
        accept(nearby)
        assertTrue(state.left!!.approximate)
        accept(ProtocolEvent.Phase(ConnectionPhase.CONNECTED))
        assertNull(state.left)
        accept(decode("040003020054020004005501000800ff0400")!!)
        accept(decode("06000001")!!)
        accept(nearby)
        assertEquals(BatteryLevel(85, true, false), state.left)
        assertEquals(84, state.right!!.percent)
        assertNull(state.caseBattery)
        assertEquals(1, state.ears.wornCount)
        accept(ProtocolEvent.Phase(ConnectionPhase.RETRYING))
        assertNull(state.left)
        accept(nearby)
        assertEquals(90, state.left!!.percent)
    }

    @Test fun malformedAndUnknown() {
        for (body in listOf("040003", "0400010400ff0200", "060001", "09000dff000000",
            "09002803000000", "09009901000000", "ff0000")) assertNull(decode(body))
        assertEquals(ProtocolEvent.Worn(null), decode("060000ff"))
        repeat(512) {
            val bytes = kotlin.random.Random(it).nextBytes(it % 64)
            parser.parse(76, bytes)
            AapFrameCodec.decode(bytes)
        }
    }

    @Test fun allEarTransitions() {
        for (first in 0..2) for (second in 0..2) {
            assertEquals(ProtocolEvent.Worn(listOf(first, second).count { it == 0 }),
                decode("06000${first}0${second}"))
        }
    }

    @Test fun partialBatteryUpdates() {
        val connected = AirPodsState(phase = ConnectionPhase.CONNECTED)
        val first = AirPodsStateReducer.reduce(connected, decode("0400010800640500")!!)
        assertEquals(BatteryLevel(100, true, false), first.caseBattery)
        val next = AirPodsStateReducer.reduce(first, decode("0400010200000200")!!)
        assertEquals(first.caseBattery, next.caseBattery)
        assertEquals(0, next.right!!.percent)
        val leaving = AirPodsStateReducer.reduce(next, decode("0400010400500000")!!)
        assertEquals(BatteryLevel(80, null, false), leaving.left)
        assertNull(decode("04000202000002000200000200"))
        assertNull(decode("040001ff00000200"))
        assertNull(decode("040001020000ff00"))
    }

    private fun case(level: String, status: String) = decode("04000108" + "00$level${status}00")

    @Test fun anAbsentCaseIsNeverEmpty() {
        val absent = ProtocolEvent.Battery(mapOf(AapOpcodes.CASE to null))
        for ((level, status) in listOf("00" to "00", "00" to "04", "ff" to "04", "ff" to "00", "40" to "04")) {
            assertEquals(absent, case(level, status))
        }
        assertEquals(ProtocolEvent.Battery(mapOf(AapOpcodes.CASE to BatteryLevel(0, false, false))), case("00", "02"))
        assertEquals(ProtocolEvent.Battery(mapOf(AapOpcodes.CASE to BatteryLevel(0, true, false))), case("00", "01"))
        assertEquals(ProtocolEvent.Battery(mapOf(AapOpcodes.CASE to BatteryLevel(64, null, false))), case("40", "00"))
    }

    @Test fun theCaseIsRememberedUntilTheEarbudsLeave() {
        val connected = AirPodsState(phase = ConnectionPhase.CONNECTED)
        fun AirPodsState.after(vararg events: ProtocolEvent) = events.fold(this, AirPodsStateReducer::reduce)
        fun phase(value: ConnectionPhase) = ProtocolEvent.Phase(value)
        val absent = case("00", "00")!!
        assertEquals(connected, connected.after(absent)) // Nothing to remember.
        val live = connected.after(case("40", "01")!!)
        assertFalse(live.caseRemembered)

        val closed = live.after(absent)
        assertEquals(BatteryLevel(64, null, false), closed.caseBattery)
        assertTrue(closed.caseRemembered)
        assertEquals(closed, closed.after(absent))
        val open = closed.after(case("00", "02")!!)
        assertEquals(BatteryLevel(0, false, false), open.caseBattery)
        assertFalse(open.caseRemembered)

        val estimate = ble(stored)!!
        for (state in listOf(live, closed)) {
            val back = state.after(phase(ConnectionPhase.RETRYING), phase(ConnectionPhase.CONNECTING), estimate,
                phase(ConnectionPhase.CONNECTED))
            assertEquals(connected.copy(caseBattery = closed.caseBattery, caseRemembered = true), back)
        }
        for (gone in listOf(ConnectionPhase.DISCONNECTED, ConnectionPhase.BLUETOOTH_OFF, ConnectionPhase.UNSUPPORTED)) {
            assertEquals(AirPodsState(phase = gone), live.after(phase(gone)))
            val later = closed.after(phase(ConnectionPhase.RETRYING), phase(gone))
            assertNull(later.caseBattery)
            assertFalse(later.caseRemembered)
        }

        // An estimate is never remembered.
        val nearby = AirPodsState().after(estimate)
        assertEquals(BatteryLevel(80, true, true), nearby.caseBattery)
        assertEquals(connected, nearby.after(phase(ConnectionPhase.CONNECTING), phase(ConnectionPhase.CONNECTED)))
    }

    @Test fun headphonesHaveNoCaseToRemember() {
        val connected = AirPodsState(phase = ConnectionPhase.CONNECTED)
        val headphones = ProtocolEvent.Identity(AppleAudioModel.MAX_USB_C)
        for (events in listOf(listOf(headphones, case("40", "02")!!, case("00", "00")!!),
            listOf(case("40", "02")!!, case("00", "00")!!, headphones))) {
            val state = events.fold(connected, AirPodsStateReducer::reduce)
            assertNull(state.caseBattery)
            assertFalse(state.caseRemembered)
        }
    }

    @Test fun ignoreOtherContinuityMessagesAndBadLengths() {
        val valid = stored
        for (type in listOf(0x10, 0x0f, 0x09)) {
            assertNull(parser.parse(76, valid.copyOf().apply { this[0] = type.toByte() }))
        }
        assertNull(parser.parse(76, valid + 0.toByte()))
        assertNull(parser.parse(76, valid.copyOf().apply { this[2] = 0 }))
        for (command in listOf(Command.Noise(NoiseControlMode.OFF), Command.Awareness(true), Command.AllowOff)) {
            val packet = AapFrameCodec.encode(command)
            packet.indices.forEach { assertNull(AapFrameCodec.decode(packet.copyOf(it))) }
        }
    }
}
