package dev.fazepod.popup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.fazepod.design.Choices
import dev.fazepod.design.PodsColors
import dev.fazepod.design.SwitchRow

@Composable
fun PopupSettings(
    options: PopupOptions,
    canOverlay: Boolean,
    message: String?,
    change: (PopupOptions) -> Unit,
    grant: () -> Unit,
    preview: () -> Unit,
) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.popup_title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium)
        Text(stringResource(R.string.popup_description), color = PodsColors.muted)
        Button(preview, Modifier.fillMaxWidth()) { Text(stringResource(R.string.preview)) }
        if (options.enabled && !(options.overlay && canOverlay)) {
            Text(stringResource(R.string.inside_only), color = PodsColors.accent, style = MaterialTheme.typography.bodySmall)
        }
        SwitchRow(stringResource(R.string.overlay), options.overlay && canOverlay, options.enabled) {
            if (it && !canOverlay) grant() else change(options.copy(overlay = it))
        }
        SwitchRow(stringResource(R.string.on_lid_open), options.enabled) { change(options.copy(enabled = it)) }
        SwitchRow(stringResource(R.string.on_connect), options.onConnect, options.enabled) {
            change(options.copy(onConnect = it))
        }
        Text(stringResource(R.string.overlay_hint), color = PodsColors.muted, style = MaterialTheme.typography.bodySmall)
        if (message != null) Text(message, color = MaterialTheme.colorScheme.primary)
        HorizontalDivider()
        Text(stringResource(R.string.customization), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(options.alias, { change(options.copy(alias = it.take(48))) },
            Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.alias_label)) },
            placeholder = { Text(stringResource(R.string.alias_placeholder)) })
        Text(stringResource(R.string.duration))
        Choices(listOf(3, 5, 8).map { it to stringResource(R.string.seconds, it) }, options.seconds) {
            change(options.copy(seconds = it))
        }
        SwitchRow(stringResource(R.string.animations), options.animate) { change(options.copy(animate = it)) }
    }
}
