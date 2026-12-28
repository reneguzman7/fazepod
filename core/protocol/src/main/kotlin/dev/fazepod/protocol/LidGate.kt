package dev.fazepod.protocol

/** Only use monotonic timestamps. An unknown lid is neither an open nor a close. */
class LidGate {
    enum class Action { OPEN, UPDATE, CLOSE, IGNORE }

    private class Sighting(val at: Long, val look: Any)

    private val nearby = mutableMapOf<String, Sighting>()
    private var lastOpen: Long? = null

    /**
     * [candidate] is an ephemeral address, which the case often rotates just when it opens. Two addresses with
     * the same [look] within the window are therefore one case. Different ones are ambiguous. Worn earbuds and
     * headphones have no lid to report, so they cannot be the case that opened and never cause ambiguity.
     */
    fun accept(candidate: String, open: Boolean?, now: Long, look: Any = candidate): Action {
        if (open == null) return Action.IGNORE
        nearby.entries.removeAll { now - it.value.at > 2500 }
        nearby[candidate] = Sighting(now, look)
        if (nearby.values.distinctBy { it.look }.size > 1) {
            lastOpen = null
            return Action.CLOSE
        }
        if (!open) {
            lastOpen = null
            return Action.CLOSE
        }
        val previous = lastOpen
        lastOpen = now
        // A case can disappear from radio range without a final closed advertisement.
        return if (previous == null || now - previous >= 30_000) Action.OPEN else Action.UPDATE
    }
}
