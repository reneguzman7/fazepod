package dev.fazepod.tools

import dev.fazepod.model.*
import dev.fazepod.model.EarSide.*
import dev.fazepod.model.FindRisk.*
import org.junit.Assert.assertEquals
import org.junit.Test

class FindRiskTest {
    private fun check(
        left: Boolean?, right: Boolean?, count: Int?,
        onLeft: FindRisk, onRight: FindRisk, onBoth: FindRisk,
        phase: ConnectionPhase = ConnectionPhase.CONNECTED,
        model: AppleAudioModel? = AppleAudioModel.PRO_2_USB_C,
    ) {
        val state = AirPodsState(phase = phase, model = model, ears = EarDetectionState(left, right, count))
        assertEquals("$state", listOf(onLeft, onRight, onBoth), listOf(LEFT, RIGHT, BOTH).map { findRisk(state, it) })
    }

    @Test fun connectedEarbuds() {
        check(true, true, 2, WORN, WORN, WORN)
        check(null, null, 2, WORN, WORN, WORN)
        check(false, false, 2, WORN, WORN, WORN) // Contradiction.
        check(true, false, 1, WORN, NONE, WORN)
        check(false, true, 1, NONE, WORN, WORN)
        check(true, null, 1, WORN, NONE, WORN)
        check(null, true, 1, NONE, WORN, WORN)
        check(false, null, 1, NONE, WORN, WORN)
        check(null, null, 1, WORN, WORN, WORN)
        check(false, false, 1, WORN, WORN, WORN) // Contradiction.
        check(false, false, 0, NONE, NONE, NONE)
        check(null, null, 0, NONE, NONE, NONE)
        check(null, null, null, UNKNOWN, UNKNOWN, UNKNOWN)
        check(false, null, null, NONE, UNKNOWN, UNKNOWN)
        check(true, null, null, WORN, UNKNOWN, WORN)
        check(null, null, 1, WORN, WORN, WORN, model = null)
    }

    /** A nearby estimate may warn, but never clears a side. */
    @Test fun withoutSession() {
        for (phase in ConnectionPhase.entries - ConnectionPhase.CONNECTED) {
            check(true, false, 1, WORN, UNKNOWN, WORN, phase)
            check(false, false, 0, UNKNOWN, UNKNOWN, UNKNOWN, phase)
            check(null, null, null, UNKNOWN, UNKNOWN, UNKNOWN, phase)
        }
    }

    @Test fun headphones() {
        for (model in AppleAudioModel.entries.filter { it.isSingleUnit }) {
            check(true, true, 2, WORN, WORN, WORN, model = model)
            check(true, true, 1, WORN, WORN, WORN, model = model)
            check(true, false, null, WORN, WORN, WORN, model = model)
            check(false, false, 1, WORN, WORN, WORN, model = model) // One cup on.
            check(false, false, 0, NONE, NONE, NONE, model = model)
            check(null, null, null, UNKNOWN, UNKNOWN, UNKNOWN, model = model)
        }
    }

    @Test fun headphonesBeforeTheirModelIsKnown() {
        val state = AirPodsState(
            phase = ConnectionPhase.CONNECTED, single = BatteryLevel(50, false, false),
            ears = EarDetectionState(true, null, 1),
        )
        assertEquals(WORN, findRisk(state, RIGHT))
    }
}
