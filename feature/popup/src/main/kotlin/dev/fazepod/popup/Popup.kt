package dev.fazepod.popup

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import dev.fazepod.design.*
import dev.fazepod.model.*
import kotlinx.coroutines.launch
import dev.fazepod.design.R as Shared

data class PopupOptions(
    val enabled: Boolean = true,
    val overlay: Boolean = false,
    val onConnect: Boolean = true,
    val animate: Boolean = true,
    val seconds: Int = 5,
    val alias: String = "",
)

data class PopupData(
    val title: String,
    val batteries: AirPodsState,
    val preview: Boolean = false,
    val nearby: Boolean = false,
)

@Composable
fun BatteryPopup(data: PopupData?, animate: Boolean, dismiss: () -> Unit) {
    var last by remember { mutableStateOf(data) }
    if (data != null) SideEffect { last = data }
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = data != null
    AnimatedVisibility(
        visibleState = visibility,
        enter = if (animate) slideInVertically(tween(300)) { it } + fadeIn() else EnterTransition.None,
        exit = if (animate) slideOutVertically(tween(190)) { it } + fadeOut(tween(160)) else ExitTransition.None,
    ) {
        val item = data ?: last ?: return@AnimatedVisibility
        val ink = PodsColors.text
        val density = LocalDensity.current
        val drag = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        val pane = stringResource(R.string.battery_pane)
        val close = stringResource(Shared.string.close)
        Surface(
            Modifier.padding(10.dp).widthIn(max = 460.dp).fillMaxWidth()
                .graphicsLayer { translationY = drag.value }
                .pointerInput(dismiss) {
                    detectVerticalDragGestures(
                        onDragCancel = { scope.launch { drag.animateTo(0f) } },
                        onDragEnd = {
                            if (drag.value > with(density) { 52.dp.toPx() }) dismiss()
                            else scope.launch { drag.animateTo(0f) }
                        }
                    ) { change, dy ->
                        change.consume()
                        scope.launch { drag.snapTo((drag.value + dy).coerceAtLeast(0f)) }
                    }
                }
                .semantics { paneTitle = pane },
            shape = RoundedCornerShape(36.dp),
            color = PodsColors.card,
            contentColor = PodsColors.text,
        ) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(11.dp))
                Box(Modifier.size(36.dp, 4.dp).background(PodsColors.track, CircleShape))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Column(Modifier.padding(horizontal = 46.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(item.title, fontSize = 21.sp, lineHeight = 25.sp,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(when {
                            item.preview -> stringResource(R.string.preview)
                            item.nearby -> stringResource(R.string.nearby)
                            else -> stringResource(R.string.connected)
                        }, color = PodsColors.muted, style = MaterialTheme.typography.labelMedium)
                    }
                    IconButton(dismiss, Modifier.align(Alignment.CenterEnd)) {
                        Canvas(Modifier.size(32.dp).background(PodsColors.control, CircleShape)
                            .semantics { contentDescription = close }.padding(10.dp)) {
                            drawLine(ink, Offset.Zero, Offset(size.width, size.height), 2.dp.toPx(), StrokeCap.Round)
                            drawLine(ink, Offset(size.width, 0f), Offset(0f, size.height), 2.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
                Batteries(item.batteries, animate)
            }
        }
    }
}

/** Side by side, or one under another when the text is large or the screen is low. */
@Composable
private fun Batteries(state: AirPodsState, animate: Boolean) {
    val slots = batterySlots(state.model, state)
    val low = LocalConfiguration.current.screenHeightDp < 400
    val scroll = rememberScrollState()
    // Without anything to scroll, a drag must reach the card, which closes with it.
    val overflows = scroll.maxValue in 1 until Int.MAX_VALUE
    Box(Modifier.verticalScroll(scroll, enabled = overflows)) {
        Adaptive(slots.size, 78.dp) { columns ->
            if (columns == slots.size && !low) {
                Row(Modifier.fillMaxWidth()) {
                    slots.forEach { Battery(it, state, animate, Modifier.weight(1f)) }
                }
            } else {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    slots.forEach { BatteryRow(it, state, animate) }
                }
            }
        }
    }
}

@Composable
private fun Battery(slot: BatterySlot, state: AirPodsState, animate: Boolean, modifier: Modifier) {
    val level = state.level(slot)
    val remembered = state.isRemembered(slot)
    val spoken = LocalContext.current.spokenBattery(slot, level, remembered)
    val single = slot == BatterySlot.SINGLE
    val side = if (single) 132.dp else 102.dp
    Column(modifier.clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally) {
        Hardware(slot, state.model, Modifier.sizeIn(maxWidth = side, maxHeight = side).fillMaxWidth().aspectRatio(1f))
        Spacer(Modifier.height(10.dp))
        Gauge(level, remembered, animate, if (single) 56.dp else 38.dp)
        Spacer(Modifier.height(6.dp))
        Text(levelText(level), color = levelColor(remembered), fontSize = if (single) 32.sp else 18.sp,
            fontWeight = FontWeight.Medium)
        Text(stringResource(slot.label), color = PodsColors.muted, style = MaterialTheme.typography.bodySmall)
        if (remembered) LastKnown()
    }
}

@Composable
private fun BatteryRow(slot: BatterySlot, state: AirPodsState, animate: Boolean) {
    val level = state.level(slot)
    val remembered = state.isRemembered(slot)
    val spoken = LocalContext.current.spokenBattery(slot, level, remembered)
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically) {
        Hardware(slot, state.model, Modifier.size(44.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(stringResource(slot.label), color = PodsColors.muted, style = MaterialTheme.typography.bodyMedium)
            if (remembered) LastKnown()
        }
        Spacer(Modifier.width(12.dp))
        Text(levelText(level), color = levelColor(remembered), fontSize = 18.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(12.dp))
        Gauge(level, remembered, animate, 38.dp)
    }
}

/** A remembered level is dimmed, because it is not a live one. */
@Composable
private fun levelColor(remembered: Boolean): Color = if (remembered) PodsColors.muted else PodsColors.text

@Composable
private fun LastKnown() {
    Text(stringResource(Shared.string.last_known), color = PodsColors.muted, textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelSmall)
}

/** Decorative. The battery around it is spoken as one phrase. */
@Composable
private fun Gauge(level: BatteryLevel?, remembered: Boolean, animate: Boolean, side: Dp) {
    val fraction = (level?.percent ?: 0) / 100f
    val amount = remember { Animatable(if (animate) 0f else fraction) }
    LaunchedEffect(fraction, animate) {
        if (animate) amount.animateTo(fraction, tween(480)) else amount.snapTo(fraction)
    }
    val color = when {
        remembered -> PodsColors.muted
        level != null && level.percent <= 15 && level.charging != true -> PodsColors.warning
        else -> PodsColors.accent
    }
    val charging = level?.charging == true
    val track = PodsColors.track
    val alpha = if (charging && animate) {
        rememberInfiniteTransition(label = "Charging").animateFloat(
            .5f, 1f, infiniteRepeatable(tween(720), RepeatMode.Reverse), label = "Pulse"
        ).value
    } else 1f
    Canvas(Modifier.size(side).padding(2.dp)) {
        val stroke = Stroke(3.2.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(track, style = stroke)
        drawArc(color, -90f, amount.value * 360f, false, style = stroke)
        if (charging) {
            val w = size.width
            val bolt = Path().apply {
                moveTo(w*.57f, w*.18f)
                lineTo(w*.30f, w*.54f)
                lineTo(w*.46f, w*.54f)
                lineTo(w*.41f, w*.82f)
                lineTo(w*.70f, w*.44f)
                lineTo(w*.54f, w*.44f)
                close()
            }
            drawPath(bolt, color, alpha)
        }
    }
}
