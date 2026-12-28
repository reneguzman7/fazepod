package dev.fazepod.design

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import dev.fazepod.model.Appearance

/** Neutral and flat. The accent marks only active values and actions. PaletteTest checks the contrast. */
@Immutable
internal data class Palette(
    val dark: Boolean,
    val background: Color,
    val card: Color,
    val control: Color,
    val track: Color,
    /** Borders of controls. */
    val outline: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    /** Text and icons on [accent] and on [warning]. */
    val onAccent: Color,
    val warning: Color,
)

internal val DarkPalette = Palette(
    dark = true,
    background = Color(0xFF111212),
    card = Color(0xFF1C1D1F),
    control = Color(0xFF343538),
    track = Color(0xFF505154),
    outline = Color(0xFF8E9194),
    text = Color(0xFFFFFFFF),
    muted = Color(0xFFC6C8CA),
    accent = Color(0xFFA4E9C2),
    onAccent = Color(0xFF000000),
    warning = Color(0xFFFF8579),
)

/** Black pixels stay off. The cards keep their gray, which is what separates them. */
internal val OledPalette = DarkPalette.copy(background = Color(0xFF000000))

internal val LightPalette = Palette(
    dark = false,
    background = Color(0xFFF1F2F4),
    card = Color(0xFFFFFFFF),
    control = Color(0xFFE0E2E5),
    track = Color(0xFFC6C9CD),
    outline = Color(0xFF6F7377),
    text = Color(0xFF141516),
    muted = Color(0xFF4D5155),
    accent = Color(0xFF0B6B41),
    onAccent = Color(0xFFFFFFFF),
    warning = Color(0xFFB3261E),
)

internal fun Appearance.isDark(phoneIsDark: Boolean): Boolean = this != Appearance.SYSTEM || phoneIsDark

internal fun paletteOf(appearance: Appearance, phoneIsDark: Boolean): Palette = when {
    appearance == Appearance.OLED -> OledPalette
    appearance.isDark(phoneIsDark) -> DarkPalette
    else -> LightPalette
}
