package dev.fazepod.design

import androidx.compose.ui.unit.dp
import dev.fazepod.model.BatteryLevel
import org.junit.Assert.assertEquals
import org.junit.Test

class LayoutTest {
    @Test fun largeTextMovesToMoreRows() {
        assertEquals(3, columnsFor(312.dp, 3, 96.dp, 1f))
        assertEquals(1, columnsFor(312.dp, 3, 96.dp, 2f))
        assertEquals(2, columnsFor(312.dp, 4, 84.dp, 1.3f))
        assertEquals(1, columnsFor(312.dp, 4, 84.dp, 2f))
    }

    @Test fun oneAndTwoCells() {
        assertEquals(1, columnsFor(100.dp, 1, 200.dp, 2f))
        assertEquals(2, columnsFor(300.dp, 2, 150.dp, 1f))
        assertEquals(1, columnsFor(299.dp, 2, 150.dp, 1f))
    }

    @Test fun levelMarks() {
        assertEquals("—", levelText(null))
        assertEquals("≈40%", levelText(BatteryLevel(40, null, true)))
        assertEquals("100", levelText(BatteryLevel(100, true, false), percent = false))
    }
}
