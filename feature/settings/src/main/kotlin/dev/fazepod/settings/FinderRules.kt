package dev.fazepod.settings

import dev.fazepod.design.BatterySlot
import dev.fazepod.design.batterySlots
import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.EarSide
import dev.fazepod.model.FindStart

/** Below this part of the media volume the tone may be too quiet to follow. */
private const val LOW_VOLUME = .3f

internal fun isLow(volume: Float): Boolean = volume < LOW_VOLUME

/** Over-ear models are one piece, so they get one button. */
internal fun finderSides(model: AppleAudioModel?, state: AirPodsState): List<EarSide> =
    if (BatterySlot.SINGLE in batterySlots(model, state)) listOf(EarSide.BOTH) else EarSide.entries

/** Why nothing sounds. The other results show themselves. */
internal val FindStart.problem: Int?
    get() = when (this) {
        FindStart.PLAYING, FindStart.NEEDS_CONFIRMATION -> null
        FindStart.NO_BLUETOOTH_OUTPUT -> R.string.finder_no_output
        FindStart.AUDIO_BUSY -> R.string.finder_busy
    }

internal fun EarSide.label(single: Boolean): Int = when {
    single -> R.string.finder_play
    this == EarSide.LEFT -> R.string.finder_left
    this == EarSide.RIGHT -> R.string.finder_right
    else -> R.string.finder_both
}
