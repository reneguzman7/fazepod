package dev.fazepod.widgets

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.fazepod.design.BatterySlot
import dev.fazepod.design.icon
import dev.fazepod.design.isRemembered
import dev.fazepod.design.label
import dev.fazepod.design.level
import dev.fazepod.design.levelText
import dev.fazepod.design.silhouetteOf
import dev.fazepod.design.spokenBattery
import dev.fazepod.model.NoiseControlMode
import dev.fazepod.design.R as Shared

/** From this height, in dp, each level has its name above and the status below. */
internal const val TALL_LEVELS = 72
/** From this width, in dp, the compact widget has room for the percent sign. */
internal const val ROOMY = 170

private const val MAX_FONT_SCALE = 1.2f

@Composable
internal fun BatteryContent(snapshot: WidgetSnapshot) {
    val size = LocalSize.current
    Panel(snapshot) {
        Levels(snapshot, size.height >= TALL_LEVELS.dp, size.width >= ROOMY.dp, GlanceModifier.fillMaxWidth())
    }
}

@Composable
internal fun ControlContent(snapshot: WidgetSnapshot) {
    val size = LocalSize.current
    val modes = snapshot.modes
    Panel(snapshot) {
        when (wideLayout(size.width.value, size.height.value, modes.size)) {
            WideLayout.LEVELS ->
                Levels(snapshot, size.height >= TALL_LEVELS.dp, true, GlanceModifier.fillMaxWidth())
            WideLayout.SIDE_BY_SIDE ->
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Levels(snapshot, false, false, GlanceModifier.defaultWeight())
                    modes.forEachIndexed { index, mode ->
                        Spacer(GlanceModifier.width((if (index == 0) 2 * GAP else GAP).dp))
                        ModeButton(mode, mode == snapshot.mode, GlanceModifier.width(BUTTON.dp))
                    }
                }
            WideLayout.STACKED -> Column(GlanceModifier.fillMaxWidth()) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    snapshot.slots.forEach { slot ->
                        InlineLevel(snapshot, slot, true, GlanceModifier)
                        Spacer(GlanceModifier.width(8.dp))
                    }
                    Row(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.End) { Status(snapshot) }
                }
                Spacer(GlanceModifier.height(GAP.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    modes.forEachIndexed { index, mode ->
                        if (index > 0) Spacer(GlanceModifier.width(GAP.dp))
                        ModeButton(mode, mode == snapshot.mode, GlanceModifier.defaultWeight())
                    }
                }
            }
        }
    }
}

/** The whole surface opens the app. */
@Composable
private fun Panel(snapshot: WidgetSnapshot, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val description = describe(context, snapshot)
    Box(
        GlanceModifier.fillMaxSize().appWidgetBackground().background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(android.R.dimen.system_app_widget_background_radius)
            .clickable(openApp(context))
            .semantics { contentDescription = description }
            .padding(horizontal = PADDING.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun Levels(snapshot: WidgetSnapshot, tall: Boolean, percent: Boolean, modifier: GlanceModifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            snapshot.slots.forEach { slot ->
                val cell = GlanceModifier.defaultWeight()
                if (tall) TallLevel(snapshot, slot, percent, cell) else InlineLevel(snapshot, slot, percent, cell)
            }
        }
        if (tall) Spacer(GlanceModifier.height(2.dp))
        Status(snapshot)
    }
}

@Composable
private fun TallLevel(snapshot: WidgetSnapshot, slot: BatterySlot, percent: Boolean, modifier: GlanceModifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Mark(snapshot, slot)
            if (snapshot.readings.level(slot)?.charging == true) {
                Glyph(R.drawable.widget_bolt, 10, GlanceTheme.colors.primary)
            }
        }
        Level(snapshot, slot, percent, 16f)
    }
}

@Composable
private fun InlineLevel(snapshot: WidgetSnapshot, slot: BatterySlot, percent: Boolean, modifier: GlanceModifier) {
    Row(
        modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Mark(snapshot, slot)
        Spacer(GlanceModifier.width(2.dp))
        Level(snapshot, slot, percent, 14f)
    }
}

@Composable
private fun Mark(snapshot: WidgetSnapshot, slot: BatterySlot) {
    val color = GlanceTheme.colors.onSurfaceVariant
    when (slot) {
        BatterySlot.LEFT -> Label(R.string.widget_left_short, color)
        BatterySlot.RIGHT -> Label(R.string.widget_right_short, color)
        BatterySlot.CASE -> Glyph(Shared.drawable.ic_device_case, 13, color)
        BatterySlot.SINGLE -> Glyph(silhouetteOf(snapshot.model, snapshot.readings), 16, color)
    }
}

@Composable
private fun Level(snapshot: WidgetSnapshot, slot: BatterySlot, percent: Boolean, size: Float) {
    val level = snapshot.readings.level(slot)
    val color = when {
        snapshot.readings.isRemembered(slot) -> GlanceTheme.colors.onSurfaceVariant
        level?.charging == true -> GlanceTheme.colors.primary
        snapshot.connected -> GlanceTheme.colors.onSurface
        else -> GlanceTheme.colors.onSurfaceVariant
    }
    Text(
        levelText(level, percent),
        style = TextStyle(color = color, fontSize = font(size), fontWeight = FontWeight.Medium),
        maxLines = 1,
    )
}

@Composable
private fun Status(snapshot: WidgetSnapshot) {
    Text(
        status(LocalContext.current, snapshot),
        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = font(11f)),
        maxLines = 1,
    )
}

@Composable
private fun ModeButton(mode: NoiseControlMode, selected: Boolean, modifier: GlanceModifier) {
    val context = LocalContext.current
    val label = context.getString(mode.label)
    val description = if (selected) context.getString(R.string.widget_mode_active, label) else label
    val colors = GlanceTheme.colors
    val button = modifier.height(BUTTON.dp).cornerRadius(16.dp)
        .background(if (selected) colors.primary else colors.secondaryContainer)
        .clickable(actionRunCallback<NoiseAction>(actionParametersOf(NoiseAction.MODE to mode.name)))
        .semantics { contentDescription = description }
    Box(button, contentAlignment = Alignment.Center) {
        Glyph(mode.icon, 24, if (selected) colors.onPrimary else colors.onSecondaryContainer)
    }
}

@Composable
private fun Label(text: Int, color: ColorProvider) {
    Text(
        LocalContext.current.getString(text),
        style = TextStyle(color = color, fontSize = font(11f)),
        maxLines = 1,
    )
}

/** Decorative. The surface or the button carries the description. */
@Composable
private fun Glyph(icon: Int, size: Int, color: ColorProvider) {
    Image(ImageProvider(icon), null, GlanceModifier.size(size.dp), colorFilter = ColorFilter.tint(color))
}

/** A cell has a fixed size, so a very large font would cut a level in half and show a wrong number. */
@Composable
private fun font(size: Float): TextUnit {
    val scale = LocalContext.current.resources.configuration.fontScale
    return (if (scale > MAX_FONT_SCALE) size * MAX_FONT_SCALE / scale else size).sp
}

private fun status(context: Context, snapshot: WidgetSnapshot): String = when {
    snapshot.simulated -> context.getString(R.string.widget_simulation)
    snapshot.connected -> snapshot.name ?: context.getString(R.string.widget_connected)
    else -> context.getString(R.string.widget_not_connected)
}

private fun describe(context: Context, snapshot: WidgetSnapshot): String {
    val readings = snapshot.readings
    val levels = snapshot.slots.joinToString {
        context.spokenBattery(it, readings.level(it), readings.isRemembered(it))
    }
    return "${status(context, snapshot)}. $levels"
}

private fun openApp(context: Context): Action {
    val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        ?: Intent(Intent.ACTION_MAIN).setPackage(context.packageName)
    return actionStartActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), actionParametersOf())
}
