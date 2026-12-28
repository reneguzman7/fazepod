package dev.fazepod.system

import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.NoiseControlMode
import dev.fazepod.model.NoiseControlMode.*
import dev.fazepod.model.TransportCapabilities
import dev.fazepod.model.UnsupportedReason
import org.junit.Assert.*
import org.junit.Test

class TileModesTest {
    @Test fun cyclesEveryModeOfTheModel() {
        val model = AppleAudioModel.PRO_2_USB_C
        assertEquals(TRANSPARENCY, nextMode(ANC, model))
        assertEquals(ADAPTIVE, nextMode(TRANSPARENCY, model))
        assertEquals(ANC, nextMode(ADAPTIVE, model))
        assertEquals(ANC, nextMode(OFF, model))
    }

    @Test fun skipsAdaptiveWhenMissing() {
        assertEquals(ANC, nextMode(TRANSPARENCY, AppleAudioModel.PRO_1))
        assertEquals(ANC, nextMode(ADAPTIVE, AppleAudioModel.MAX_USB_C))
    }

    @Test fun undetectedModelKeepsTheCycle() {
        listOf(null, AppleAudioModel.UNKNOWN).forEach {
            assertEquals(ANC, nextMode(null, it))
            assertEquals(ADAPTIVE, nextMode(TRANSPARENCY, it))
        }
    }

    @Test fun customCycle() {
        assertEquals(OFF, nextMode(ANC, AppleAudioModel.PRO_3, listOf(ANC, OFF)))
        assertNull(nextMode(ANC, AppleAudioModel.PRO_3, listOf(ANC)))
    }

    @Test fun anyPairOfModesIsAReadyTile() {
        for (first in NoiseControlMode.entries) for (second in NoiseControlMode.entries.filter { it > first }) {
            val cycle = listOf(first, second)
            assertEquals(second, nextMode(first, AppleAudioModel.PRO_3, cycle))
            assertEquals(first, nextMode(second, AppleAudioModel.PRO_3, cycle))
            val status = tileStatus(
                ConnectionPhase.CONNECTED, TransportCapabilities.FullAapControl, first, AppleAudioModel.PRO_3, cycle,
            )
            assertEquals(TileStatus.READY, status)
        }
    }

    @Test fun offersToReconnectOnlyWithoutASession() {
        fun status(phase: ConnectionPhase, able: TransportCapabilities = TransportCapabilities.FullAapControl) =
            tileStatus(phase, able, null, AppleAudioModel.PRO_3, needsReconnect = true)
        assertEquals(TileStatus.RECONNECT, status(ConnectionPhase.DISCONNECTED))
        assertEquals(TileStatus.RECONNECT, status(ConnectionPhase.RETRYING))
        assertEquals(TileStatus.READY, status(ConnectionPhase.CONNECTED))
        val limited = TransportCapabilities.BleOnly(UnsupportedReason.API_BLOCKED)
        assertEquals(TileStatus.BATTERY_ONLY, status(ConnectionPhase.UNSUPPORTED, limited))
    }

    @Test fun statusExplainsWhyTheTileIsUnavailable() {
        val full = TransportCapabilities.FullAapControl
        val limited = TransportCapabilities.BleOnly(UnsupportedReason.API_BLOCKED)
        val pro = AppleAudioModel.PRO_3
        assertEquals(TileStatus.READY, tileStatus(ConnectionPhase.CONNECTED, full, ANC, pro))
        assertEquals(TileStatus.DISCONNECTED, tileStatus(ConnectionPhase.DISCONNECTED, full, null, pro))
        assertEquals(TileStatus.BATTERY_ONLY, tileStatus(ConnectionPhase.UNSUPPORTED, limited, null, pro))
        assertEquals(
            TileStatus.NO_NOISE_CONTROL, tileStatus(ConnectionPhase.CONNECTED, full, null, AppleAudioModel.AIRPODS_3),
        )
    }
}
