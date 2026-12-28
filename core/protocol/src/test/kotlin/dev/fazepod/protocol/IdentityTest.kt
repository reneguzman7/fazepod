package dev.fazepod.protocol

import dev.fazepod.model.*
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalStdlibApi::class)
class IdentityTest {
    private val connected = AirPodsState(phase = ConnectionPhase.CONNECTED)
    private val max = ProtocolEvent.Identity(AppleAudioModel.MAX_USB_C)

    private fun decode(body: String) = AapFrameCodec.decode(("04000400" + body).hexToByteArray())
    private fun reduce(state: AirPodsState, vararg events: ProtocolEvent) =
        events.fold(state, AirPodsStateReducer::reduce)

    @Test fun readsOnlyTheModel() {
        val event = AapFrameCodec.decode(deviceInfo("A2698"))
        assertEquals(ProtocolEvent.Identity(AppleAudioModel.PRO_2_LIGHTNING), event)
        assertEquals("Identity(model=PRO_2_LIGHTNING)", event.toString())
        val state = reduce(connected, event!!)
        assertEquals(connected.copy(model = AppleAudioModel.PRO_2_LIGHTNING), state)
        for (secret in listOf(OWNER, SERIAL, "A2698")) {
            assertFalse(event.toString().contains(secret))
            assertFalse(state.toString().contains(secret))
        }
    }

    @Test fun everyNumber() {
        for ((number, model) in AapOpcodes.modelNumbers) {
            assertEquals(ProtocolEvent.Identity(model), AapFrameCodec.decode(deviceInfo(number)))
        }
        val known = AppleAudioModel.entries.toSet() - AppleAudioModel.UNKNOWN
        assertEquals(known, AapOpcodes.modelNumbers.values.toSet())
        assertEquals(ProtocolEvent.Identity(AppleAudioModel.UNKNOWN), AapFrameCodec.decode(deviceInfo("A9999")))
        for (odd in listOf("A269", "A26980", "B2698", "A26x8", "a2698")) {
            assertNull(odd, AapFrameCodec.decode(deviceInfo(odd)))
        }
    }

    @Test fun anyNameWorks() {
        for (name in listOf("", "A2096", "\uD83C\uDFA7 \u00F1", "x".repeat(300))) {
            assertEquals(ProtocolEvent.Identity(AppleAudioModel.PRO_3), AapFrameCodec.decode(deviceInfo("A3063", name)))
        }
    }

    @Test fun truncationAndRandomBytes() {
        val frame = deviceInfo("A2084")
        val end = 11 + OWNER.length + 1 + 5 + 1
        for (size in 0..frame.size) {
            val expected = if (size < end) null else ProtocolEvent.Identity(AppleAudioModel.PRO_1)
            assertEquals(expected, AapFrameCodec.decode(frame.copyOf(size)))
        }
        val header = "040004001d00".hexToByteArray()
        repeat(2_000) { AapFrameCodec.decode(header + Random(it).nextBytes(it % 80)) }
    }

    @Test fun modelLastsAsLongAsTheSession() {
        val identity = ProtocolEvent.Identity(AppleAudioModel.PRO_1)
        assertEquals(AirPodsState(), reduce(AirPodsState(), identity))
        val other = ProtocolEvent.Proximity(AppleAudioModel.PRO_3, BatteryLevel(10, false, true), null, null, true,
            EarDetectionState(false, false))
        val state = reduce(connected, identity, decode("0400010400550200")!!, other,
            ProtocolEvent.Noise(NoiseControlMode.ANC), ProtocolEvent.Phase(ConnectionPhase.CONNECTED))
        assertEquals(AppleAudioModel.PRO_1, state.model)
        assertEquals(BatteryLevel(85, false, false), state.left)
        assertNull(state.lidOpen)
        assertNull(reduce(state, ProtocolEvent.Phase(ConnectionPhase.RETRYING)).model)
    }

    @Test fun singleBattery() {
        val nearby = BleProximityParser().parse(76, advert("1f20", status = 0x20, pods = 0x05, flags = 0x80))!!
        assertEquals(BatteryLevel(50, false, true), reduce(AirPodsState(), nearby).single)
        val report = decode("04000101005a0100")!!
        assertEquals(ProtocolEvent.Battery(mapOf(AapOpcodes.SINGLE to BatteryLevel(90, true, false))), report)
        val state = reduce(connected, max, report, nearby)
        assertEquals(BatteryLevel(90, true, false), state.single)
        assertNull(state.left)
        assertNull(state.right)
        assertNull(state.caseBattery)
    }

    @Test fun headphonesUseTheSameValueOnBothSides() {
        for ((count, worn) in listOf(0 to false, 1 to false, 2 to true, null to null)) {
            val ears = EarDetectionState(worn, worn, count)
            assertEquals(ears, reduce(connected, max, ProtocolEvent.Worn(count)).ears)
            assertEquals(ears, reduce(connected, ProtocolEvent.Worn(count), max).ears)
        }
        val earbud = ProtocolEvent.Proximity(AppleAudioModel.PRO_1, null, null, null, null,
            EarDetectionState(true, false))
        val state = reduce(connected, max, ProtocolEvent.Worn(1))
        assertEquals(state, reduce(state, earbud))
    }

    @Test fun offOption() {
        assertEquals(ProtocolEvent.AllowOff(true), AapFrameCodec.decode(AapFrameCodec.encode(Command.AllowOff)))
        assertEquals(ProtocolEvent.AllowOff(false), decode("09003402000000"))
        assertNull(decode("09003400000000"))
        assertNull(decode("09003403000000"))
        val state = connected.copy(noise = NoiseControlMode.ANC)
        assertEquals(state, reduce(state, ProtocolEvent.AllowOff(true)))
    }
}
