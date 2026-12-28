package dev.fazepod.tools

import android.content.Context
import dev.fazepod.model.AirPodsState
import dev.fazepod.model.EarSide
import dev.fazepod.model.FindRisk
import dev.fazepod.model.FindStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The Android side of [EarbudFinder]. Callbacks arrive on the main thread. */
internal interface FinderAudio {
    fun hasRoute(): Boolean

    /** False during a call or when Android refuses. */
    fun requestFocus(onLoss: () -> Unit): Boolean
    fun abandonFocus()
    fun play(tone: Tone, onRouteLost: () -> Unit): Boolean

    /** Whether the tone really comes out of the Bluetooth device. Null while Android does not say. */
    fun onRoute(): Boolean?
    fun gain(value: Float)
    fun stop()
    fun volume(): Float
}

/**
 * Plays a pulsed tone through the connected earbuds so that they can be found.
 *
 * Call it from the main thread, with a [scope] on that thread. It has no media session, so media keys and the
 * earbud controls do not reach it. It never changes the volume of the phone.
 *
 * What it cannot do. An earbud inside its case, switched off or connected to another device makes no sound. The left
 * and right channels are a request. With a single earbud in use the earbuds, or the mono audio setting of Android,
 * may mix both channels, so the tone of the missing one can sound in the worn one. For that reason the tone stays
 * quiet while the other side is reported as worn.
 */
class EarbudFinder internal constructor(
    private val audio: FinderAudio,
    private val state: StateFlow<AirPodsState>,
    private val scope: CoroutineScope,
) {
    /**
     * [address] is the Bluetooth address of the selected earbuds. When it returns null any Bluetooth headset or
     * speaker in use is accepted.
     */
    constructor(
        context: Context,
        state: StateFlow<AirPodsState>,
        scope: CoroutineScope,
        address: () -> String? = { null },
    ) : this(AndroidFinderAudio(context, address), state, scope)

    private val current = MutableStateFlow<EarSide?>(null)
    val playing: StateFlow<EarSide?> = current.asStateFlow()

    /** Worn sides that the user confirmed as empty. Each one counts until its reading changes. */
    private var accepted = emptySet<EarSide>()
    private var session = 0
    private var job: Job? = null

    /**
     * Stops any previous tone first. [confirmed] means that the user has just said that nobody wears [side].
     * A missing output is reported before asking for that confirmation.
     */
    fun start(side: EarSide, confirmed: Boolean = false): FindStart {
        stop()
        if (!audio.hasRoute()) return FindStart.NO_BLUETOOTH_OUTPUT
        if (!confirmed && findRisk(state.value, side) != FindRisk.NONE) return FindStart.NEEDS_CONFIRMATION
        val id = ++session
        val lost = { if (id == session) stop() }
        if (!audio.requestFocus(lost)) return FindStart.AUDIO_BUSY
        current.value = side
        if (!audio.play(ToneSynth.render(side, SECONDS), lost)) {
            stop()
            return if (audio.hasRoute()) FindStart.AUDIO_BUSY else FindStart.NO_BLUETOOTH_OUTPUT
        }
        if (audio.onRoute() == false) {
            stop()
            return FindStart.NO_BLUETOOTH_OUTPUT
        }
        accepted = wornSides(state.value, side)
        protect(state.value, side)
        // Lazy, so that a stop during the first steps already finds the job.
        val watcher = scope.launch(start = CoroutineStart.LAZY) {
            launch { state.collect { protect(it, side) } }
            launch { confirmRoute() }
            delay(SECONDS * 1_000L)
            stop()
        }
        job = watcher
        watcher.start()
        return FindStart.PLAYING
    }

    fun stop() {
        session++
        if (current.value == null) return
        current.value = null
        audio.stop()
        audio.abandonFocus()
        job?.cancel()
        job = null
    }

    /** Media volume from 0 to 1. The tone cannot be louder than this, and nothing here raises it. */
    fun volumeFraction(): Float = audio.volume()

    private fun wornSides(now: AirPodsState, side: EarSide) =
        earsOf(side).filter { findRisk(now, it) == FindRisk.WORN }.toSet()

    private fun protect(now: AirPodsState, side: EarSide) {
        val worn = wornSides(now, side)
        if (!accepted.containsAll(worn)) return stop()
        accepted = worn
        // Never raised again during the same tone. A jump in loudness would be worse than a quiet search.
        val rest = earsOf(EarSide.BOTH) - earsOf(side).toSet()
        if (rest.any { findRisk(now, it) == FindRisk.WORN }) audio.gain(QUIET)
    }

    /** Android may need a moment to name the output. The ramp is still very quiet then. */
    private suspend fun confirmRoute() {
        var checks = 0
        while (audio.onRoute() == null && checks++ < ROUTE_CHECKS) delay(ROUTE_DELAY)
        if (audio.onRoute() != true) stop()
    }

    internal companion object {
        const val SECONDS = 60
        const val QUIET = 0.15f
        const val ROUTE_CHECKS = 5
        const val ROUTE_DELAY = 300L
    }
}
