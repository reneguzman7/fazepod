package dev.fazepod.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.fazepod.design.PodsColors
import dev.fazepod.design.ScreenHeader

@Composable
internal fun Header(title: String, onClose: () -> Unit) = ScreenHeader(title, onClose)

@Composable
internal fun Section(title: String) {
    Spacer(Modifier.height(24.dp))
    Text(title, Modifier.semantics { heading() }, color = PodsColors.accent,
        style = MaterialTheme.typography.labelLarge)
    Spacer(Modifier.height(4.dp))
}

@Composable
internal fun Hint(text: String) {
    Text(text, color = PodsColors.muted, style = MaterialTheme.typography.bodySmall)
}

/** Opens something else. The accent tells it apart from plain text. */
@Composable
internal fun LinkRow(label: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) { Text(label, color = PodsColors.accent) }
}
