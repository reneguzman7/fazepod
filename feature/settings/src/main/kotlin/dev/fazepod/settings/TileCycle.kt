package dev.fazepod.settings

import dev.fazepod.model.NoiseControlMode

/**
 * Adds or removes [mode]. Null when the tile would keep fewer than two of [modes], the ones that these earbuds offer.
 * A saved mode that they lack stays for another pair.
 */
internal fun changeCycle(
    cycle: List<NoiseControlMode>,
    modes: List<NoiseControlMode>,
    mode: NoiseControlMode,
): List<NoiseControlMode>? {
    if (mode !in cycle) return NoiseControlMode.entries.filter { it in cycle || it == mode }
    val next = NoiseControlMode.entries.filter { it in cycle && it != mode }
    return next.takeIf { kept -> kept.count { it in modes } >= 2 }
}
