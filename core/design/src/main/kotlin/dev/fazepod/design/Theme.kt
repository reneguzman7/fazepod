package dev.fazepod.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import dev.fazepod.model.Appearance

private val LocalPalette = staticCompositionLocalOf { DarkPalette }

/** Colors of the current theme. Drawing code must read them first, while still in composition. */
object PodsColors {
    val accent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.accent
    /** On [accent] and on [warning]. */
    val onAccent: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.onAccent
    val background: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.background
    val card: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.card
    val control: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.control
    val track: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.track
    /** On [background], [card] and [control]. */
    val text: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.text
    val muted: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.muted
    val warning: Color @Composable @ReadOnlyComposable get() = LocalPalette.current.warning
}

/** Whether light icons are needed in the system bars. */
@Composable
fun Appearance.isDark(): Boolean = isDark(isSystemInDarkTheme())

/** Apply once per composition root, which means the activity and the overlay window. */
@Composable
fun FazePodTheme(appearance: Appearance = Appearance.DARK, content: @Composable () -> Unit) {
    val palette = paletteOf(appearance, isSystemInDarkTheme())
    val scheme = remember(palette) { palette.scheme() }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Names every role that a Material component could use, because the defaults are purple. */
private fun Palette.scheme(): ColorScheme = (if (dark) darkColorScheme() else lightColorScheme()).copy(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = accent,
    onPrimaryContainer = onAccent,
    secondary = accent,
    onSecondary = onAccent,
    secondaryContainer = accent,
    onSecondaryContainer = onAccent,
    tertiary = accent,
    onTertiary = onAccent,
    tertiaryContainer = accent,
    onTertiaryContainer = onAccent,
    background = background,
    onBackground = text,
    surface = background,
    onSurface = text,
    surfaceVariant = control,
    onSurfaceVariant = muted,
    surfaceTint = accent,
    inverseSurface = text,
    inverseOnSurface = background,
    inversePrimary = background,
    error = warning,
    onError = onAccent,
    errorContainer = warning,
    onErrorContainer = onAccent,
    outline = outline,
    outlineVariant = control,
    surfaceBright = control,
    surfaceDim = background,
    surfaceContainerLowest = background,
    surfaceContainerLow = card,
    surfaceContainer = card,
    surfaceContainerHigh = card,
    surfaceContainerHighest = control,
)
