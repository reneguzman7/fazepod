package dev.fazepod.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.fazepod.design.Adaptive
import dev.fazepod.design.PodsColors
import dev.fazepod.design.rememberTick
import dev.fazepod.model.AirPodsState
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.EarSide
import dev.fazepod.model.FindRisk
import dev.fazepod.model.FindStart
import kotlinx.coroutines.delay
import dev.fazepod.design.R as Shared

/**
 * Nothing sounds near an ear without a deliberate answer, and nothing keeps sounding once the screen is left.
 * [onStart] reports a missing output before it asks for that answer. [volume] is the media volume from 0 to 1.
 */
@Composable
fun FinderScreen(
    state: AirPodsState,
    model: AppleAudioModel?,
    playing: EarSide?,
    risk: (EarSide) -> FindRisk,
    onStart: (EarSide, Boolean) -> FindStart,
    onStop: () -> Unit,
    onClose: () -> Unit,
    volume: () -> Float = { 1f },
) {
    val sides = finderSides(model, state)
    val single = sides.size == 1
    val tick = rememberTick()
    var asking by remember { mutableStateOf<EarSide?>(null) }
    var problem by remember { mutableStateOf<Int?>(null) }

    val stop by rememberUpdatedState(onStop)
    // Covers both closing the screen and leaving the app.
    LifecycleStartEffect(Unit) {
        onStopOrDispose { stop() }
    }

    fun start(side: EarSide, confirmed: Boolean) {
        val result = onStart(side, confirmed)
        if (result == FindStart.NEEDS_CONFIRMATION) {
            onStop() // Nothing plays behind the question.
            asking = side
        }
        problem = result.problem
    }

    Column(Modifier.fillMaxSize()) {
        Header(stringResource(if (single) Shared.string.find_headphones else Shared.string.find_earbuds), onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp)) {
            Text(stringResource(if (single) R.string.finder_intro_single else R.string.finder_intro),
                color = PodsColors.muted)
            Spacer(Modifier.height(24.dp))
            Sides(sides, playing) { side ->
                tick()
                if (side == playing) onStop() else start(side, confirmed = false)
            }
            problem?.let {
                Spacer(Modifier.height(16.dp))
                Message(stringResource(it), PodsColors.warning)
            }
            if (volumeIsLow(volume)) {
                Spacer(Modifier.height(16.dp))
                Message(stringResource(R.string.finder_low_volume), PodsColors.text)
            }
            Spacer(Modifier.height(24.dp))
            if (single) {
                Hint(stringResource(R.string.finder_silent_single))
            } else {
                Hint(stringResource(R.string.finder_silent))
                Spacer(Modifier.height(8.dp))
                Hint(stringResource(R.string.finder_one))
            }
        }
        Button(
            onClick = {
                tick()
                onStop()
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).heightIn(min = 64.dp),
            enabled = playing != null,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PodsColors.warning, contentColor = PodsColors.onAccent,
            ),
        ) { Text(stringResource(R.string.finder_stop), style = MaterialTheme.typography.titleMedium) }
    }

    asking?.let { side ->
        Confirmation(
            worn = risk(side) == FindRisk.WORN,
            onCancel = { asking = null },
            onPlay = {
                asking = null
                tick()
                start(side, confirmed = true)
            },
        )
    }
}

/** Android has no public event for the media volume, so it is read twice a second while the screen is in front. */
@Composable
private fun volumeIsLow(volume: () -> Float): Boolean {
    val owner = LocalLifecycleOwner.current
    val read by rememberUpdatedState(volume)
    var low by remember { mutableStateOf(isLow(volume())) }
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                low = isLow(read())
                delay(500)
            }
        }
    }
    return low
}

@Composable
private fun Message(text: String, color: Color) {
    Text(text, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = color)
}

/** Left and right next to each other while they fit, both below. */
@Composable
private fun Sides(sides: List<EarSide>, playing: EarSide?, onClick: (EarSide) -> Unit) {
    val single = sides.size == 1
    Adaptive(2, 150.dp) { columns ->
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            sides.filter { it != EarSide.BOTH }.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { side ->
                        SideButton(stringResource(side.label(single)), side == playing,
                            Modifier.weight(1f).fillMaxHeight()) { onClick(side) }
                    }
                }
            }
            SideButton(stringResource(EarSide.BOTH.label(single)), playing == EarSide.BOTH,
                Modifier.fillMaxWidth()) { onClick(EarSide.BOTH) }
        }
    }
}

@Composable
private fun SideButton(label: String, sounding: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { role = Role.Button },
        shape = RoundedCornerShape(18.dp),
        color = if (sounding) PodsColors.accent else PodsColors.card,
        contentColor = if (sounding) PodsColors.onAccent else PodsColors.text,
    ) {
        Column(
            Modifier.heightIn(min = 112.dp).padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
            if (sounding) {
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.finder_sounding), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

/** The filled button is the safe one. The other says what the user is vouching for. */
@Composable
private fun Confirmation(worn: Boolean, onCancel: () -> Unit, onPlay: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        confirmButton = { Button(onClick = onCancel) { Text(stringResource(R.string.finder_cancel)) } },
        dismissButton = {
            TextButton(onClick = onPlay) {
                Text(stringResource(if (worn) R.string.finder_anyway else R.string.finder_nobody))
            }
        },
        title = { Text(stringResource(if (worn) R.string.finder_worn_title else R.string.finder_unknown_title)) },
        text = {
            Text(stringResource(if (worn) R.string.finder_worn_text else R.string.finder_unknown_text),
                Modifier.verticalScroll(rememberScrollState()))
        },
    )
}
