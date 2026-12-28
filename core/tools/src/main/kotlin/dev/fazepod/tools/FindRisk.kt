package dev.fazepod.tools

import dev.fazepod.model.AirPodsState
import dev.fazepod.model.ConnectionPhase
import dev.fazepod.model.EarSide
import dev.fazepod.model.FindRisk

/**
 * Whether the tone could sound inside an ear. BOTH takes the worse of its sides.
 *
 * Any hint of a worn side counts, also a nearby estimate. Only a connected session can say that a side is out,
 * because an estimate may describe somebody else's earbuds.
 */
fun findRisk(state: AirPodsState, side: EarSide): FindRisk {
    val risks = earsOf(side).map { earRisk(state, it) }
    return when {
        FindRisk.WORN in risks -> FindRisk.WORN
        FindRisk.UNKNOWN in risks -> FindRisk.UNKNOWN
        else -> FindRisk.NONE
    }
}

internal fun earsOf(side: EarSide): List<EarSide> =
    if (side == EarSide.BOTH) listOf(EarSide.LEFT, EarSide.RIGHT) else listOf(side)

private fun earRisk(state: AirPodsState, side: EarSide): FindRisk {
    val (left, right, count) = state.ears
    val own = if (side == EarSide.LEFT) left else right
    val other = if (side == EarSide.LEFT) right else left
    val headphones = state.model?.isSingleUnit == true || state.single != null
    val worn = when {
        own == true || (count ?: 0) >= 2 -> true
        // One cup on is not "worn" for the noise settings, but it is an ear next to a speaker.
        headphones -> other == true || count == 1
        // One earbud is worn and this one is not ruled out.
        else -> count == 1 && (own == other || (own == null && other == false))
    }
    if (worn) return FindRisk.WORN
    if (state.phase != ConnectionPhase.CONNECTED) return FindRisk.UNKNOWN
    val out = own == false || count == 0 || (count == 1 && other == true)
    return if (out) FindRisk.NONE else FindRisk.UNKNOWN
}
