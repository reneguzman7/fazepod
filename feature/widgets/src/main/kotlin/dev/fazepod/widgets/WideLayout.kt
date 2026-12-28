package dev.fazepod.widgets

internal enum class WideLayout { LEVELS, SIDE_BY_SIDE, STACKED }

// All in dp.
internal const val BUTTON = 48
internal const val GAP = 4
internal const val PADDING = 10
/** Narrowest room where three levels stay readable next to the buttons. */
internal const val LEVELS_WIDTH = 108
internal const val STACKED_HEIGHT = 84

/** Buttons never shrink below 48 dp. Without room for them, only the levels stay. */
internal fun wideLayout(width: Float, height: Float, buttons: Int): WideLayout {
    if (buttons == 0) return WideLayout.LEVELS
    val row = buttons * BUTTON + (buttons - 1) * GAP + 2 * PADDING
    return when {
        height >= STACKED_HEIGHT && width >= row -> WideLayout.STACKED
        height >= BUTTON && width >= row + 2 * GAP + LEVELS_WIDTH -> WideLayout.SIDE_BY_SIDE
        else -> WideLayout.LEVELS
    }
}
