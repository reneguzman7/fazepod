package dev.fazepod.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fazepod.bluetooth.*
import dev.fazepod.design.PodsColors
import dev.fazepod.design.ScreenHeader
import dev.fazepod.design.label
import dev.fazepod.model.*

/** A page of its own, hosted with the safe areas already applied. [tools] stays empty in the release build. */
@Composable
fun DiagnosticsScreen(
    pods: PodsController,
    name: String?,
    onClose: () -> Unit,
    tools: @Composable () -> Unit = {},
) {
    val state by pods.state.collectAsStateWithLifecycle()
    val fake by pods.fake.collectAsStateWithLifecycle()
    val address by pods.address.collectAsStateWithLifecycle()
    val sent by pods.lastHandshake.collectAsStateWithLifecycle()
    val capabilities by pods.capabilities.collectAsStateWithLifecycle()
    val profile by pods.activeProfile.collectAsStateWithLifecycle()
    val events = pods.diagnostics.events
    val latest by events.collectAsStateWithLifecycle(initialValue = null)
    val entries = remember(latest) { events.replayCache }
    var filter by remember { mutableStateOf<Source?>(null) }
    val context = LocalContext.current
    val clipboard = context.getSystemService(ClipboardManager::class.java)
    val active = state.phase == ConnectionPhase.CONNECTED
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(stringResource(R.string.diagnostics_title), onClose)
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
            item {
                Spacer(Modifier.height(16.dp))
                Text("${name ?: stringResource(R.string.device)}   ${address ?: stringResource(R.string.no_selection)}")
                Text("L2CAP   ${if (fake) stringResource(R.string.simulated) else state.phase.name}")
                Text(stringResource(R.string.control_line, capabilities.describe()))
                val model = state.model ?: profile?.model
                Text(stringResource(R.string.model_line, stringResource((model ?: AppleAudioModel.UNKNOWN).label)))
                state.failure?.let { failure ->
                    Text(stringResource(when (failure) {
                        LinkFailure.SOCKET_CLOSED -> R.string.failure_socket_closed
                        LinkFailure.CONNECT_TIMEOUT -> R.string.failure_connect_timeout
                        LinkFailure.HANDSHAKE_TIMEOUT -> R.string.failure_handshake_timeout
                        LinkFailure.UNSUPPORTED_API -> R.string.failure_unsupported_api
                    }), color = MaterialTheme.colorScheme.error)
                }
                Text(stringResource(R.string.last_handshake, sent))
                tools()
                TextButton(onClick = pods::handshake, enabled = !fake && active) {
                    Text(stringResource(R.string.resend_handshake))
                }
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    NoiseControlMode.entries.forEach { mode ->
                        TextButton(onClick = { pods.noise(mode) }, enabled = active) { Text(stringResource(mode.label)) }
                    }
                }
                HorizontalDivider()
                val export = stringResource(R.string.export_safe)
                TextButton(onClick = {
                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, pods.safeReport(ReportInfo.from(context)))
                    context.startActivity(Intent.createChooser(send, export))
                }) { Text(export) }
                Text(stringResource(R.string.export_safe_hint), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = {
                    clipboard.setPrimaryClip(ClipData.newPlainText("FazePod", events.replayCache.joinToString("\n")))
                }) { Text(stringResource(R.string.copy_raw, entries.size)) }
                Text(stringResource(R.string.raw_warning), style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState())) {
                    (listOf(null) + Source.entries).forEach { source ->
                        FilterChip(selected = filter == source, onClick = { filter = source },
                            label = { Text(source?.name ?: stringResource(R.string.filter_all)) })
                    }
                }
            }
            items(entries.asReversed().filter { filter == null || it.source == filter }) { entry ->
                Text(entry.toString(), Modifier.padding(vertical = 5.dp), fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (entry.source == Source.ERROR) MaterialTheme.colorScheme.error else PodsColors.muted)
            }
        }
    }
}

@Composable
private fun TransportCapabilities.describe(): String = when (this) {
    TransportCapabilities.Unknown -> stringResource(R.string.control_unknown)
    TransportCapabilities.FullAapControl -> stringResource(R.string.control_full)
    is TransportCapabilities.BleOnly -> stringResource(R.string.control_ble_only, reason.name)
}
