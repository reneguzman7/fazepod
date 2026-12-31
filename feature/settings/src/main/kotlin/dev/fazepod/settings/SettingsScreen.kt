package dev.fazepod.settings

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.fazepod.design.Choices
import dev.fazepod.design.PodsColors
import dev.fazepod.design.SwitchRow
import dev.fazepod.design.label
import dev.fazepod.design.rememberTick
import dev.fazepod.model.Appearance
import dev.fazepod.model.NoiseControlMode
import dev.fazepod.design.R as Shared

/** The same values as BatteryAlerts.OPTIONS in core:tools, which rejects any other. */
private val alertLevels = listOf(15, 20)

@Immutable
data class SettingsState(
    val pause: Boolean,
    val resume: Boolean,
    val simulated: Boolean,
    /** What the tile goes through now. */
    val cycle: List<NoiseControlMode>,
    /** What these earbuds offer. Every mode while the model is unknown, none without noise control. */
    val modes: List<NoiseControlMode>,
    val alert: Int?,
    /** Android lets FazePod show notifications. */
    val notifications: Boolean,
    val appearance: Appearance,
)

interface SettingsActions {
    fun pause(value: Boolean)
    fun resume(value: Boolean)
    fun cycle(value: List<NoiseControlMode>)
    fun alert(value: Int?)
    fun allowNotifications()
    fun appearance(value: Appearance)
    fun find()
    fun reconnect()
    fun guide()
    fun diagnostics()
    fun about()
}

/** Hosted inside FazePodTheme with the safe areas already applied. [device] picks and links the earbuds. */
@Composable
fun SettingsScreen(state: SettingsState, actions: SettingsActions, device: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text(stringResource(R.string.settings_title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium)

        Section(stringResource(R.string.section_device))
        device()
        LinkRow(stringResource(Shared.string.find_earbuds), actions::find)

        Section(stringResource(R.string.section_playback))
        SwitchRow(stringResource(R.string.auto_pause), state.pause, !state.simulated, actions::pause)
        SwitchRow(stringResource(R.string.auto_resume), state.resume, state.pause && !state.simulated, actions::resume)

        Section(stringResource(R.string.section_alerts))
        Alerts(state, actions)

        // One mode or none leaves nothing to go through.
        if (state.modes.size > 1) {
            Section(stringResource(R.string.section_tile))
            TileModes(state, actions)
        }

        Section(stringResource(R.string.section_appearance))
        Choices(
            listOf(
                Appearance.SYSTEM to stringResource(R.string.appearance_system),
                Appearance.DARK to stringResource(R.string.appearance_dark),
                Appearance.OLED to stringResource(R.string.appearance_oled),
            ),
            state.appearance,
            onSelect = actions::appearance,
        )

        if (Build.VERSION.SDK_INT >= 33) {
            Section(stringResource(R.string.section_language))
            LanguagePicker()
        }

        Section(stringResource(R.string.section_advanced))
        if (!state.simulated) {
            val tick = rememberTick()
            LinkRow(stringResource(Shared.string.reconnect)) {
                tick()
                actions.reconnect()
            }
            Hint(stringResource(R.string.reconnect_hint))
        }
        LinkRow(stringResource(R.string.open_diagnostics), actions::diagnostics)

        Section(stringResource(R.string.section_about))
        LinkRow(stringResource(R.string.show_guide), actions::guide)
        LinkRow(stringResource(R.string.about_title), actions::about)
    }
}

@Composable
private fun Alerts(state: SettingsState, actions: SettingsActions) {
    Hint(stringResource(R.string.alerts_hint))
    val off: Pair<Int?, String> = null to stringResource(R.string.alerts_off)
    val levels = alertLevels.map { it to stringResource(R.string.alerts_percent, it) }
    Choices<Int?>(listOf(off) + levels, state.alert) { actions.alert(it) }
    if (state.alert != null && !state.notifications) {
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.alerts_blocked), color = PodsColors.warning,
            style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        Button(onClick = actions::allowNotifications) { Text(stringResource(R.string.alerts_allow)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TileModes(state: SettingsState, actions: SettingsActions) {
    val tick = rememberTick()
    Hint(stringResource(R.string.tile_hint))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NoiseControlMode.entries.filter { it in state.modes }.forEach { mode ->
            FilterChip(
                selected = mode in state.cycle,
                onClick = {
                    changeCycle(state.cycle, state.modes, mode)?.let {
                        tick()
                        actions.cycle(it)
                    }
                },
                label = { Text(stringResource(mode.label)) },
            )
        }
    }
}

/** Android stores the choice and recreates the activity. An empty list follows the phone. */
@RequiresApi(33)
@Composable
private fun LanguagePicker() {
    val locales = LocalContext.current.getSystemService(LocaleManager::class.java)
    val current = locales.applicationLocales.takeIf { !it.isEmpty }?.get(0)?.toLanguageTag().orEmpty()
    Choices(
        listOf(
            "" to stringResource(R.string.language_system),
            "en" to stringResource(R.string.language_english),
            "es" to stringResource(R.string.language_spanish),
            "de" to stringResource(R.string.language_german),
            "pt-BR" to stringResource(R.string.language_portuguese_brazil),
            "zh-CN" to stringResource(R.string.language_chinese_simplified),
            "fr" to stringResource(R.string.language_french),
            "it" to stringResource(R.string.language_italian),
        ),
        current,
    ) { locales.applicationLocales = LocaleList.forLanguageTags(it) }
}
