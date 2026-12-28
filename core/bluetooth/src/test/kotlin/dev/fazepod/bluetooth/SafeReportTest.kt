package dev.fazepod.bluetooth

import dev.fazepod.model.*
import org.junit.Assert.*
import org.junit.Test

class SafeReportTest {
    private val info = ReportInfo("Google", "Pixel 9", "16", 36, "0.1")
    private fun report(vararg entries: Pair<Source, String>) = SafeReport.build(
        info, AirPodsState(ConnectionPhase.UNSUPPORTED, failure = LinkFailure.UNSUPPORTED_API),
        TransportCapabilities.BleOnly(UnsupportedReason.API_BLOCKED), permitted = true, simulated = false,
        entries = entries.map { (source, detail) -> Entry("12:00:00.000", source, detail) },
        names = listOf("Alex", "Alex's AirPods Pro"),
    )

    @Test fun describesPhoneAndCapabilities() {
        val text = report()
        for (part in listOf("FazePod 0.1", "Google Pixel 9", "16 (SDK 36)", "BLE: available",
            "AAP: UNSUPPORTED (UNSUPPORTED_API)", "Control: BLE only (API_BLOCKED)")) assertTrue(part, part in text)
    }

    @Test fun masksAddressesAndNames() {
        val text = report(
            Source.ERROR to "write AA:BB:CC:DD:EE:FF and aa-bb-cc-dd-ee-0f",
            Source.SESSION to "alex's airpods pro connected, Alex",
        )
        assertFalse(text.contains("AA:BB", ignoreCase = true))
        assertFalse(text.contains("aa-bb", ignoreCase = true))
        assertFalse(text.contains("alex", ignoreCase = true))
        assertTrue("[name] connected, [name]" in text)
    }

    @Test fun onlyKnownFramesKeepTheirPayload() {
        val battery = "0400040004000102000a0200"
        val serial = "040004001d00" + "53455249414c".repeat(4)
        val advert = "0719012420112233445566" + "f0e1d2c3b4a5968778695a4b3c2d1e0f" // Synthetic.
        val text = report(Source.RX to battery, Source.RX to serial, Source.BLE to advert, Source.TX to "0400040009000d02000000")
        assertTrue(battery in text)
        assertTrue("040004001d00… (24 bytes hidden)" in text)
        assertFalse("53455249" in text)
        assertTrue("0719012420112233445566… (16 bytes hidden)" in text)
        assertFalse("f0e1d2" in text)
        assertTrue("0400040009000d02000000" in text)
    }

    @OptIn(ExperimentalStdlibApi::class)
    @Test fun privateFramesNeverEnterTheLog() {
        val log = Diagnostics()
        val battery = "0400040004000102000a0200"
        log.packet(Source.RX, identity("A3048").hexToByteArray())
        log.packet(Source.RX, battery.hexToByteArray())
        val details = log.events.replayCache.map { it.detail }
        assertTrue(details[0], Regex("040004001d00… \\([0-9]+ bytes hidden\\)").matches(details[0]))
        assertEquals(battery, details[1])
        // The second barrier keeps the size that the first one wrote.
        assertTrue(details[0] in report(Source.RX to details[0]))
        assertEquals("040004001d00… (2 bytes hidden)", SafeReport.received("040004001d00beef"))
    }

    @Test fun advertisementsDoNotBuryTheSession() {
        val entries = listOf(Source.RX to "0400040006000000") + List(60) { Source.BLE to "0719${it + 10}" }
        val text = report(*entries.toTypedArray())
        assertEquals(20, text.lines().count { "BLE  0719" in it })
        assertTrue("071969" in text)
        assertFalse("071910" in text)
        assertTrue("0400040006000000" in text)
    }
}
