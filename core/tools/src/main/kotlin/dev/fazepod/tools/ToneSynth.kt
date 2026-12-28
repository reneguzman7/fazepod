package dev.fazepod.tools

import dev.fazepod.model.EarSide
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** Interleaved stereo. The frames from [loopStart] to the end play [loops] more times after the first one. */
internal class Tone(val samples: ShortArray, val loopStart: Int, val loops: Int) {
    val frames get() = samples.size / 2
}

/**
 * The locating sound, computed without files. Four short pulses and a pause every second.
 *
 * Tiny drivers in open air lose the low notes, while hearing is most sensitive around 2 to 4 kHz and often weaker
 * above that with age. The two pitches sit in that range. A steady pure tone there is hard to place, so the many
 * onsets and the change of pitch give the ears something to locate.
 */
internal object ToneSynth {
    const val RATE = 24_000
    const val LOW = 2_400.0
    const val HIGH = 3_200.0

    /** Gain relative to full scale. The media volume of the phone still applies. */
    const val START = 0.01
    const val PEAK = 0.8

    const val RAMP = 3 * RATE
    const val PERIOD = RATE
    const val PULSES = 4
    const val SPACING = RATE / 5
    const val PULSE = RATE * 140 / 1000
    const val FADE = RATE * 12 / 1000

    /** From [START] to [PEAK] in equal steps of loudness, then constant. */
    fun ramp(frame: Int): Double =
        if (frame >= RAMP) PEAK else START * (PEAK / START).pow(frame.toDouble() / RAMP)

    /** Raised cosine edges, zero between pulses. */
    fun envelope(frame: Int): Double {
        val inPeriod = frame % PERIOD
        val at = inPeriod % SPACING
        if (inPeriod / SPACING >= PULSES || at >= PULSE) return 0.0
        val edge = min(at, PULSE - 1 - at)
        return if (edge >= FADE) 1.0 else 0.5 - 0.5 * cos(PI * edge / FADE)
    }

    fun sample(frame: Int): Short {
        val level = envelope(frame)
        if (level == 0.0) return 0
        val inPeriod = frame % PERIOD
        val pitch = if (inPeriod / SPACING % 2 == 0) LOW else HIGH
        val wave = sin(2 * PI * pitch * (inPeriod % SPACING) / RATE)
        return (ramp(frame) * level * wave * Short.MAX_VALUE).toInt().toShort()
    }

    /** Lasts [seconds] in all. The other channel stays at digital silence. */
    fun render(side: EarSide, seconds: Int): Tone {
        val frames = RAMP + PERIOD
        val samples = ShortArray(frames * 2)
        for (frame in 0 until frames) {
            val value = sample(frame)
            if (side != EarSide.RIGHT) samples[frame * 2] = value
            if (side != EarSide.LEFT) samples[frame * 2 + 1] = value
        }
        return Tone(samples, loopStart = RAMP, loops = seconds - frames / RATE)
    }
}
