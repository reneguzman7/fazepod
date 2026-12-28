package dev.fazepod.protocol

import dev.fazepod.model.NoiseControlMode

/**
 * The earbuds may switch modes by themselves when one is taken out or put back. Returns the mode to ask for
 * again once every earbud is back. A change away from those moments belongs to the user and is respected.
 */
class ModeKeeper {
    private var worn: Int? = null
    private var full = 0
    private var mode: NoiseControlMode? = null
    private var kept: NoiseControlMode? = null
    private var movedAt = 0L

    /** The user picked [choice] in FazePod. */
    fun chosen(choice: NoiseControlMode) {
        kept = choice.takeIf { (worn ?: 0) < full }
    }

    fun update(count: Int?, current: NoiseControlMode?, now: Long): NoiseControlMode? {
        val before = worn
        val previous = mode
        worn = count
        mode = current
        if (count == null || current == null || before == null) {
            kept = null
            return null
        }
        if (count != before) {
            movedAt = now
            if (count < before && kept == null) {
                kept = previous
                full = before
            }
        } else if (current != previous && now - movedAt > WINDOW) {
            kept = null
        }
        val wanted = kept ?: return null
        if (count < full) return null
        if (now - movedAt > WINDOW) kept = null
        if (kept == null || current == wanted) return null
        kept = null // Ask once. Never argue with the earbuds.
        return wanted
    }

    private companion object {
        const val WINDOW = 4_000L
    }
}
