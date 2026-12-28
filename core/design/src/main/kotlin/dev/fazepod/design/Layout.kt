package dev.fazepod.design

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.times

/** How many of [count] cells fit side by side. [cell] is the width that one needs at the normal text size. */
fun columnsFor(width: Dp, count: Int, cell: Dp, fontScale: Float): Int {
    val needed = fontScale * cell
    return when {
        count * needed <= width -> count
        count > 2 && 2 * needed <= width -> 2
        else -> 1
    }
}

/** Gives [content] the columns that fit, so that large text moves to another row instead of being cut. */
@Composable
fun Adaptive(count: Int, cell: Dp, content: @Composable (columns: Int) -> Unit) {
    val fontScale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) { content(columnsFor(maxWidth, count, cell, fontScale)) }
}
