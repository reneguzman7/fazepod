package dev.fazepod.widgets

import org.junit.Assert.assertEquals
import org.junit.Test

class WideLayoutTest {
    @Test fun withoutButtonsOnlyLevels() = assertEquals(WideLayout.LEVELS, wideLayout(344f, 84f, 0))

    @Test fun aTallWidgetStacksUpToFourButtons() = assertEquals(WideLayout.STACKED, wideLayout(250f, 84f, 4))

    @Test fun aLowWidgetNeedsWidthForButtonsOfFullSize() {
        assertEquals(WideLayout.LEVELS, wideLayout(250f, 48f, 3))
        assertEquals(WideLayout.SIDE_BY_SIDE, wideLayout(300f, 48f, 3))
        assertEquals(WideLayout.LEVELS, wideLayout(300f, 48f, 4))
        assertEquals(WideLayout.SIDE_BY_SIDE, wideLayout(344f, 48f, 4))
        assertEquals(WideLayout.LEVELS, wideLayout(344f, 40f, 4))
    }
}
