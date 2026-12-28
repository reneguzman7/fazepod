package dev.fazepod.protocol

import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.AppleAudioModel.*
import dev.fazepod.model.BatteryLevel
import dev.fazepod.model.EarDetectionState
import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class ProximityTest {
    private val parser = BleProximityParser()
    private val earbuds = mapOf(
        "0220" to AIRPODS_1, "0f20" to AIRPODS_2, "1320" to AIRPODS_3, "1920" to AIRPODS_4, "1b20" to AIRPODS_4_ANC,
        "3620" to AIRPODS_5, "3020" to AIRPODS_5,
        "0e20" to PRO_1, "1420" to PRO_2_LIGHTNING, "2420" to PRO_2_USB_C, "2720" to PRO_3,
    )
    private val headphones = mapOf("0a20" to MAX_LIGHTNING, "1f20" to MAX_USB_C)
    private val max2 = "2d20" // Same layout as the other headphones, but it reports each cup.
    private val newer = listOf("ff2f", "0080") // Invented. No reference assigns them.
    private val beats = listOf("0320", "0520", "0620", "0920", "0b20", "0c20", "0d20", "1020",
        "1120", "1220", "1620", "1720", "1d20", "2520", "2620", "3820")

    private fun parse(bytes: ByteArray) = parser.parse(76, bytes)

    @Test fun everyModelWithACase() {
        val expected = earbuds + newer.associateWith { UNKNOWN }
        for ((id, model) in expected) {
            // Right earbud in charge of the message, both stored, lid open.
            val reading = parse(advert(id, status = 0x44, pods = 0x97, flags = 0x68, lid = 0x51))!!
            assertEquals(id, model, reading.model)
            assertEquals(BatteryLevel(90, true, true), reading.left)
            assertEquals(BatteryLevel(70, false, true), reading.right)
            assertEquals(BatteryLevel(80, true, true), reading.case)
            assertEquals(true, reading.open)
            assertNull(reading.single)
            assertEquals(EarDetectionState(false, false), reading.ears)
        }
        assertEquals(AppleAudioModel.entries.toSet(), (expected + headphones).values.toSet() + MAX_2)
    }

    @Test fun headphonesHaveOneBatteryAndNoLid() {
        for ((id, model) in headphones) {
            // The other nibbles are not batteries, whatever they hold.
            val worn = parse(advert(id, status = 0x62, pods = 0xC6, flags = 0x9D, lid = 0x01))!!
            assertEquals(model, worn.model)
            assertEquals(BatteryLevel(60, true, true), worn.single)
            assertNull(worn.left)
            assertNull(worn.right)
            assertNull(worn.case)
            assertNull(worn.open)
            assertEquals(EarDetectionState(true, true), worn.ears)
            val off = parse(advert(id, status = 0x02, pods = 0x0A, flags = 0x80))!!
            assertEquals(BatteryLevel(100, false, true), off.single)
            assertEquals(EarDetectionState(false, false), off.ears)
            assertNull(parse(advert(id, status = 0x02, pods = 0x0F, flags = 0x80))!!.single)
            assertNull(parse(advert(id, status = 0x02, pods = 0x0B, flags = 0x80)))
        }
    }

    @Test fun max2IsWornWithEitherCup() {
        for ((status, worn) in listOf(0x20 to false, 0x21 to false, 0x22 to true, 0x28 to true, 0x2A to true)) {
            val reading = parse(advert(max2, status, pods = 0xF6, flags = 0x8F, lid = 0x03))!!
            assertEquals(MAX_2, reading.model)
            assertEquals(BatteryLevel(60, false, true), reading.single)
            assertNull(reading.left)
            assertNull(reading.open)
            assertEquals(EarDetectionState(worn, worn), reading.ears)
        }
    }

    @Test fun beatsAreNotAirPods() {
        assertEquals(BleProximitySpec.beats.size, beats.size)
        for (id in beats) {
            val bytes = advert(id, status = 0x44, pods = 0x97, flags = 0x68, lid = 0x51)
            assertNull(id, parser.model(76, bytes))
            assertNull(id, parse(bytes))
        }
    }

    @Test fun truncationAtEveryLength() {
        for (id in earbuds.keys + headphones.keys + newer + max2) {
            val bytes = advert(id, status = 0x44, pods = 0x97, flags = 0x68, lid = 0x51)
            for (size in bytes.indices) {
                val cut = bytes.copyOf(size)
                assertNull(parse(cut))
                // Also with a length byte that agrees with the shorter message, as clones send.
                if (size > 2) assertNull(parse(cut.apply { this[1] = (size - 2).toByte() }))
            }
            assertNull(parse(bytes + 0.toByte()))
        }
    }

    @Test fun randomBytes() {
        val patterns = BleProximitySpec.openLidPatterns()
        repeat(5_000) { seed ->
            val random = Random(seed)
            val bytes = random.nextBytes(27)
            parse(bytes)
            bytes[0] = 7
            bytes[1] = 25
            bytes[2] = 1
            if (random.nextBoolean()) bytes[4] = 0x20
            val reading = parse(bytes) ?: return@repeat
            if (reading.model.isSingleUnit) assertNull(reading.open)
            if (reading.open == true) assertTrue(patterns.any { it.matches(bytes) })
        }
    }

    @Test fun oneShortFilterForEveryModel() {
        val prefixes = BleProximitySpec.scanPrefixes()
        assertTrue(prefixes.size <= 4)
        for (id in earbuds.keys + headphones.keys + newer + max2) {
            val bytes = advert(id, status = 0x2B, pods = 0x6A, flags = 0x0F)
            assertTrue(id, prefixes.any { bytes.copyOf(it.size).contentEquals(it) })
        }
    }

    @Test fun openLidPatternsAgreeWithTheParser() {
        val patterns = BleProximitySpec.openLidPatterns()
        assertTrue(patterns.size <= 4)
        for (id in earbuds.keys + newer) for (status in 0..255) for (lid in listOf(0x51, 0x59)) {
            val bytes = advert(id, status, pods = 0x88, flags = 0x79, lid = lid)
            assertEquals("$id $status $lid", parse(bytes)!!.open == true, patterns.any { it.matches(bytes) })
        }
        for (id in headphones.keys + max2) for (status in 0..255) {
            assertNull(parse(advert(id, status, pods = 0x88, flags = 0x79, lid = 0x51))!!.open)
        }
        val worn = advert("1420", status = 0x2B, pods = 0x88, flags = 0x79, lid = 0x51)
        assertFalse(patterns.any { it.matches(worn) })
        assertFalse(patterns.any { it.matches(worn.copyOf(3)) })
    }
}
