package dev.fazepod.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.fazepod.design.*
import dev.fazepod.model.*
import dev.fazepod.design.R as Shared

/**
 * [onReconnect] is null unless the earbuds play audio without control. [setup] is what still blocks the screen.
 * [footer] closes it, and stays empty in the release build.
 */
@Composable
fun Dashboard(
    state: AirPodsState,
    commands: CommandState,
    model: AppleAudioModel?,
    capabilities: TransportCapabilities,
    name: String?,
    onNoise: (NoiseControlMode) -> Unit,
    onAwareness: (Boolean) -> Unit,
    onFind: (() -> Unit)?,
    onReconnect: (() -> Unit)?,
    simulated: Boolean,
    setup: @Composable () -> Unit,
    footer: @Composable () -> Unit,
) {
    val connected = state.phase == ConnectionPhase.CONNECTED
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Status(state.phase, simulated, onReconnect)
        Device(model, name, silhouetteOf(model, state))
        setup()
        limitation(state.phase, capabilities)?.let { Banner(it) }
        Spacer(Modifier.height(32.dp))
        val slots = batterySlots(model, state)
        val single = BatterySlot.SINGLE in slots
        Batteries(slots, state)
        if (!single && state.ears.wornCount == 1 && state.ears.left == null) {
            Note(stringResource(R.string.one_in_ear))
        }
        if (!connected && state.model != null) Note(stringResource(R.string.nearby_unconfirmed))
        if (onFind != null) {
            Spacer(Modifier.height(20.dp))
            OutlinedButton(onClick = onFind, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(stringResource(if (single) Shared.string.find_headphones else Shared.string.find_earbuds))
            }
        }
        Spacer(Modifier.height(32.dp))
        if (showsControls(state.phase, capabilities)) {
            Controls(state, commands, model, single, connected, onNoise, onAwareness)
        } else if (limitation(state.phase, capabilities) == null) {
            Text(stringResource(R.string.controls_unsupported), color = PodsColors.muted)
        }
        footer()
    }
}

@Composable
private fun Status(phase: ConnectionPhase, simulated: Boolean, onReconnect: (() -> Unit)?) {
    val status = stringResource(when (phase) {
        ConnectionPhase.CONNECTED -> R.string.phase_connected
        ConnectionPhase.DISCONNECTED -> R.string.phase_disconnected
        ConnectionPhase.BLUETOOTH_OFF -> R.string.phase_bluetooth_off
        ConnectionPhase.CONNECTING -> R.string.phase_connecting
        ConnectionPhase.RETRYING -> R.string.phase_retrying
        ConnectionPhase.UNSUPPORTED -> R.string.phase_unsupported
    })
    val text = if (simulated) stringResource(R.string.simulation_status, status) else status
    val color = if (phase == ConnectionPhase.CONNECTED) PodsColors.accent else PodsColors.muted
    // Only this text is live. The button stays outside, so that showing it does not read the status again.
    val live = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
    Adaptive(2, 130.dp) { columns ->
        if (columns == 2) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                AppName()
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(text, live, color = color, textAlign = TextAlign.End,
                        style = MaterialTheme.typography.labelLarge)
                    if (onReconnect != null) Reconnect(onReconnect)
                }
            }
        } else {
            Column {
                AppName()
                Text(text, live, color = color, style = MaterialTheme.typography.labelLarge)
                if (onReconnect != null) Reconnect(onReconnect)
            }
        }
    }
}

@Composable
private fun Reconnect(onClick: () -> Unit) {
    val tick = rememberTick()
    OutlinedButton(
        onClick = {
            tick()
            onClick()
        },
        modifier = Modifier.padding(top = 4.dp).heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 16.dp),
    ) { Text(stringResource(Shared.string.reconnect)) }
}

@Composable
private fun AppName() {
    Text("FazePod", Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
}

/** Without a paired name, as in the simulator, the model names the device. */
@Composable
private fun Device(model: AppleAudioModel?, name: String?, silhouette: Int) {
    val title = name ?: model?.let { stringResource(it.label) } ?: return
    Spacer(Modifier.height(24.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.width(16.dp))
        Icon(painterResource(silhouette), contentDescription = null, Modifier.size(88.dp))
    }
}

@Composable
private fun Banner(reason: UnsupportedReason) {
    Spacer(Modifier.height(20.dp))
    Surface(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(18.dp),
        color = PodsColors.card,
        contentColor = PodsColors.text,
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.limited_title), style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(4.dp))
            Text(stringResource(when (reason) {
                UnsupportedReason.API_BLOCKED -> R.string.limited_api_blocked
                UnsupportedReason.STACK_REJECTED -> R.string.limited_stack_rejected
            }), color = PodsColors.muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Batteries(slots: List<BatterySlot>, state: AirPodsState) {
    Adaptive(slots.size, 96.dp) { columns ->
        if (columns == slots.size) {
            Row(Modifier.fillMaxWidth()) {
                slots.forEach { Battery(it, state, wide = false, Modifier.weight(1f)) }
            }
        } else {
            Column { slots.forEach { Battery(it, state, wide = true, Modifier.fillMaxWidth()) } }
        }
    }
}

@Composable
private fun Controls(
    state: AirPodsState,
    commands: CommandState,
    model: AppleAudioModel?,
    single: Boolean,
    connected: Boolean,
    onNoise: (NoiseControlMode) -> Unit,
    onAwareness: (Boolean) -> Unit,
) {
    val modes = noiseModes(model, state.noise)
    if (modes.isNotEmpty()) {
        Text(stringResource(R.string.noise_control), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Adaptive(modes.size, 84.dp) { columns ->
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                modes.chunked(columns).forEach { row ->
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        row.forEach { mode ->
                            ModeTile(mode, mode == (commands.noise ?: state.noise), connected, Modifier.weight(1f)) {
                                onNoise(mode)
                            }
                        }
                    }
                }
            }
        }
    }
    commands.notice?.let { notice ->
        Note(stringResource(when (notice) {
            CommandNotice.OFF_NOT_CONFIRMED -> R.string.notice_off
            CommandNotice.NOT_CONFIRMED -> R.string.notice_not_confirmed
            CommandNotice.NOT_WORN -> if (single) R.string.notice_not_worn_single else R.string.notice_not_worn
        }), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    if (!showsAwareness(model, state)) return
    Spacer(Modifier.height(20.dp))
    SwitchRow(stringResource(R.string.conversation_awareness), (commands.awareness ?: state.awareness) == true,
        connected, onAwareness)
}

@Composable
private fun ModeTile(
    mode: NoiseControlMode,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val tick = rememberTick()
    Surface(
        selected = selected,
        onClick = {
            if (!selected) tick()
            onClick()
        },
        modifier = modifier.fillMaxHeight().alpha(if (enabled) 1f else .45f).semantics { role = Role.RadioButton },
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) PodsColors.accent else PodsColors.card,
        contentColor = if (selected) PodsColors.onAccent else PodsColors.text,
    ) {
        Column(
            Modifier.padding(horizontal = 4.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(painterResource(mode.icon), contentDescription = null, Modifier.size(26.dp))
            Spacer(Modifier.height(8.dp))
            val fullLabel = stringResource(mode.label)
            Text(
                stringResource(mode.shortLabel),
                Modifier.clearAndSetSemantics { contentDescription = fullLabel },
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

/** Spoken as one phrase. [wide] puts the number next to its name, for large text. */
@Composable
private fun Battery(slot: BatterySlot, state: AirPodsState, wide: Boolean, modifier: Modifier) {
    val level = state.level(slot)
    val remembered = state.isRemembered(slot)
    val charging = level?.charging == true && !remembered
    val wear = wearOf(slot, state.ears).takeIf { !charging }
    val worn = wear?.let { stringResource(it.text) }
    val estimated = wear?.estimated == true
    val spokenWear = if (worn != null && estimated) stringResource(R.string.spoken_wear_estimate, worn) else worn
    val spoken = listOfNotNull(LocalContext.current.spokenBattery(slot, level, remembered), spokenWear).joinToString()
    val number = @Composable {
        Text(levelText(level), style = if (slot == BatterySlot.SINGLE) MaterialTheme.typography.displayMedium
        else MaterialTheme.typography.headlineMedium)
    }
    val detail = @Composable {
        if (charging) {
            Text(stringResource(R.string.charging), color = PodsColors.accent,
                style = MaterialTheme.typography.labelMedium)
        } else if (worn != null) {
            Text((if (estimated) "≈ " else "") + worn, color = PodsColors.muted,
                style = MaterialTheme.typography.labelMedium)
        } else if (remembered) {
            Text(stringResource(Shared.string.last_known), color = PodsColors.muted,
                style = MaterialTheme.typography.labelMedium)
        }
    }
    val described = modifier.clearAndSetSemantics { contentDescription = spoken }
    val name = stringResource(slot.label)
    if (wide) {
        Row(described.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.bodyMedium, color = PodsColors.muted)
                detail()
            }
            Spacer(Modifier.width(12.dp))
            number()
        }
    } else {
        Column(described) {
            Text(name, style = MaterialTheme.typography.bodyMedium, color = PodsColors.muted)
            number()
            detail()
        }
    }
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(top = 10.dp), color = PodsColors.muted, style = MaterialTheme.typography.bodySmall)
}
