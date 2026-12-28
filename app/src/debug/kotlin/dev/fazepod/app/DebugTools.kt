package dev.fazepod.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.fazepod.bluetooth.PodsController
import dev.fazepod.design.label
import dev.fazepod.model.AppleAudioModel
import dev.fazepod.model.ConnectionPhase

/** Simulated earbuds, in the tools slot of Diagnostics. */
@Composable
internal fun DebugTools(pods: PodsController) {
    val fake by pods.fake.collectAsStateWithLifecycle()
    val state by pods.state.collectAsStateWithLifecycle()
    Column {
        Toggle(stringResource(R.string.debug_simulator), fake, pods::simulation)
        if (fake) ModelPicker(state.model, pods::simulateModel)
    }
}

@Composable
private fun Toggle(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun ModelPicker(current: AppleAudioModel?, select: (AppleAudioModel) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(stringResource(R.string.debug_model, stringResource((current ?: AppleAudioModel.UNKNOWN).label)))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            AppleAudioModel.entries.forEach { model ->
                DropdownMenuItem(text = { Text(stringResource(model.label)) }, onClick = {
                    select(model)
                    expanded = false
                })
            }
        }
    }
}

/** Walks the simulated connection through its phases, below the dashboard. */
@Composable
internal fun DebugFooter(pods: PodsController) {
    val fake by pods.fake.collectAsStateWithLifecycle()
    val state by pods.state.collectAsStateWithLifecycle()
    if (!fake) return
    val (label, next) = when (state.phase) {
        ConnectionPhase.CONNECTED -> R.string.debug_disconnect to ConnectionPhase.DISCONNECTED
        ConnectionPhase.DISCONNECTED -> R.string.debug_retry to ConnectionPhase.RETRYING
        else -> R.string.debug_connect to ConnectionPhase.CONNECTED
    }
    TextButton(onClick = { pods.simulate(next) }, Modifier.padding(top = 20.dp)) { Text(stringResource(label)) }
}
