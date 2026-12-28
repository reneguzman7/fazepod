package dev.fazepod.tools

import dev.fazepod.model.EarSide
import kotlin.math.PI
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ToneSynthTest {
    private val frames = ToneSynth.RAMP + ToneSynth.PERIOD

    private fun Tone.channel(index: Int) = List(this.frames) { samples[it * 2 + index].toInt() }

    @Test fun lengthAndLoop() {
        val tone = ToneSynth.render(EarSide.BOTH, 60)
        assertEquals(frames * 2, tone.samples.size)
        assertEquals(frames, tone.frames)
        assertEquals(ToneSynth.RAMP, tone.loopStart)
        val played = tone.frames + tone.loops * (tone.frames - tone.loopStart)
        assertEquals(60 * ToneSynth.RATE, played)
    }

    @Test fun otherChannelIsSilent() {
        val both = ToneSynth.render(EarSide.BOTH, 60)
        assertEquals(both.channel(0), both.channel(1))
        assertTrue(both.channel(0).any { it != 0 })

        val left = ToneSynth.render(EarSide.LEFT, 60)
        assertEquals(both.channel(0), left.channel(0))
        assertTrue(left.channel(1).all { it == 0 })

        val right = ToneSynth.render(EarSide.RIGHT, 60)
        assertTrue(right.channel(0).all { it == 0 })
        assertEquals(both.channel(1), right.channel(1))
    }

    @Test fun rampStartsQuietAndOnlyGrows() {
        assertEquals(ToneSynth.START, ToneSynth.ramp(0), 1e-9)
        for (frame in 1..frames) assertTrue("$frame", ToneSynth.ramp(frame) >= ToneSynth.ramp(frame - 1))
        assertEquals(ToneSynth.PEAK, ToneSynth.ramp(ToneSynth.RAMP), 1e-9)
        assertEquals(ToneSynth.PEAK, ToneSynth.ramp(ToneSynth.RAMP * 5), 1e-9)

        val sound = ToneSynth.render(EarSide.LEFT, 60).channel(0).map { abs(it) }
        val seconds = sound.chunked(ToneSynth.PERIOD) { it.max() }
        assertEquals(seconds.sorted(), seconds)
        assertTrue(sound.take(ToneSynth.SPACING).max() < Short.MAX_VALUE * 0.02)
    }

    @Test fun neverOverTheLimit() {
        val loudest = ToneSynth.render(EarSide.BOTH, 60).samples.maxOf { abs(it.toInt()) }
        assertTrue(loudest <= (ToneSynth.PEAK * Short.MAX_VALUE).toInt())
        assertTrue(loudest > ToneSynth.PEAK * Short.MAX_VALUE * 0.95)
    }

    @Test fun pulsesFadeWithoutClicks() {
        val slope = PI / 2 / ToneSynth.FADE
        for (frame in 1 until ToneSynth.PERIOD * 2) {
            val step = abs(ToneSynth.envelope(frame) - ToneSynth.envelope(frame - 1))
            assertTrue("$frame $step", step <= slope * 1.01)
        }
        for (pulse in 0 until ToneSynth.PULSES) {
            val start = pulse * ToneSynth.SPACING
            assertEquals(0.0, ToneSynth.envelope(start), 1e-9)
            assertEquals(1.0, ToneSynth.envelope(start + ToneSynth.PULSE / 2), 1e-9)
            assertEquals(0.0, ToneSynth.envelope(start + ToneSynth.PULSE - 1), 1e-9)
            for (gap in ToneSynth.PULSE until ToneSynth.SPACING) assertEquals(0.toShort(), ToneSynth.sample(start + gap))
        }
    }

    @Test fun loopSeamIsSilent() {
        val tone = ToneSynth.render(EarSide.BOTH, 60)
        assertEquals(0, tone.channel(0)[tone.loopStart])
        assertEquals(0, tone.channel(0).last())
    }
}
