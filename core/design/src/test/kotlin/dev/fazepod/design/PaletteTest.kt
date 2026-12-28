package dev.fazepod.design

import androidx.compose.ui.graphics.Color
import dev.fazepod.model.Appearance
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class PaletteTest {
    private val palettes = mapOf("dark" to DarkPalette, "oled" to OledPalette, "light" to LightPalette)

    /** Contrast ratio of WCAG 2. */
    private fun contrast(a: Color, b: Color): Double {
        fun linear(channel: Float): Double =
            if (channel <= .04045f) channel / 12.92 else ((channel + .055) / 1.055).pow(2.4)
        fun luminance(color: Color) =
            .2126 * linear(color.red) + .7152 * linear(color.green) + .0722 * linear(color.blue)
        val first = luminance(a)
        val second = luminance(b)
        return (max(first, second) + .05) / (min(first, second) + .05)
    }

    private fun check(least: Double, name: String, front: Color, back: Color) {
        val ratio = contrast(front, back)
        assertTrue("$name is $ratio", ratio >= least)
    }

    @Test fun theFormulaIsRight() {
        assertEquals(21.0, contrast(Color(0xFF000000), Color(0xFFFFFFFF)), .001)
        assertEquals(4.54, contrast(Color(0xFF767676), Color(0xFFFFFFFF)), .01)
    }

    @Test fun textIsReadable() = palettes.forEach { (name, palette) ->
        val surfaces = mapOf("background" to palette.background, "card" to palette.card, "control" to palette.control)
        val texts = mapOf(
            "text" to palette.text, "muted" to palette.muted, "accent" to palette.accent, "warning" to palette.warning,
        )
        for ((back, surface) in surfaces) {
            for ((front, color) in texts) check(4.5, "$name $front on $back", color, surface)
        }
        check(4.5, "$name on accent", palette.onAccent, palette.accent)
        check(4.5, "$name on warning", palette.onAccent, palette.warning)
    }

    @Test fun controlsAndGaugesAreVisible() = palettes.forEach { (name, palette) ->
        for (surface in listOf(palette.background, palette.card, palette.control)) {
            check(3.0, "$name outline", palette.outline, surface)
        }
        check(3.0, "$name gauge", palette.accent, palette.track)
        check(3.0, "$name low gauge", palette.warning, palette.track)
    }

    @Test fun surfacesDifferWithoutShadows() = palettes.forEach { (name, palette) ->
        check(1.1, "$name card", palette.card, palette.background)
        check(1.2, "$name control", palette.control, palette.card)
    }

    @Test fun onlySystemFollowsThePhone() {
        assertEquals(LightPalette, paletteOf(Appearance.SYSTEM, phoneIsDark = false))
        assertEquals(DarkPalette, paletteOf(Appearance.SYSTEM, phoneIsDark = true))
        for (phone in listOf(true, false)) {
            assertEquals(DarkPalette, paletteOf(Appearance.DARK, phone))
            assertEquals(OledPalette, paletteOf(Appearance.OLED, phone))
            for (appearance in Appearance.entries) {
                assertEquals(paletteOf(appearance, phone).dark, appearance.isDark(phone))
            }
        }
        assertEquals(Color(0xFF000000), OledPalette.background)
    }
}
