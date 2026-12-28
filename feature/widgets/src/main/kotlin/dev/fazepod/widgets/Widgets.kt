package dev.fazepod.widgets

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.state.GlanceStateDefinition

private fun sizes(widths: List<Int>, heights: List<Int>): SizeMode =
    SizeMode.Responsive(widths.flatMap { width -> heights.map { DpSize(width.dp, it.dp) } }.toSet())

internal abstract class PodsWidget : GlanceAppWidget() {
    /** [PodsWidgets] keeps one snapshot for every widget. */
    override val stateDefinition: GlanceStateDefinition<*>? = null

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val first = PodsWidgets.prepare(context)
        provideContent {
            val frame by PodsWidgets.frames.collectAsState()
            GlanceTheme { Content((frame ?: first).snapshot) }
        }
    }

    @Composable
    abstract fun Content(snapshot: WidgetSnapshot)
}

internal class BatteryWidget : PodsWidget() {
    override val sizeMode: SizeMode = sizes(listOf(130, ROOMY), listOf(40, TALL_LEVELS))

    @Composable
    override fun Content(snapshot: WidgetSnapshot) {
        BatteryContent(snapshot)
    }
}

internal class ControlWidget : PodsWidget() {
    // From 300 dp three buttons fit next to the levels, and from 344 dp four.
    override val sizeMode: SizeMode = sizes(listOf(250, 300, 344), listOf(BUTTON, STACKED_HEIGHT))

    @Composable
    override fun Content(snapshot: WidgetSnapshot) {
        ControlContent(snapshot)
    }
}

class BatteryWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BatteryWidget()
}

class ControlWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ControlWidget()
}
