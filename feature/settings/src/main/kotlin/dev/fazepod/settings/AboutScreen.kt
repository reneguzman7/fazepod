package dev.fazepod.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.fazepod.design.PodsColors

/**
 * Shows the legal notices that section 5(d) of the GPL asks of an interactive program.
 * An empty [privacyUrl] hides the link. Google Play requires it before the first release.
 */
@Composable
fun AboutScreen(
    version: String,
    sourceUrl: String,
    privacyUrl: String,
    onLicenses: () -> Unit,
    onClose: () -> Unit,
) {
    val browser = LocalUriHandler.current
    var failed by remember { mutableStateOf<String?>(null) }
    fun open(url: String) {
        failed = try {
            browser.openUri(url)
            null
        } catch (_: RuntimeException) {
            url // The exception for a phone without a browser depends on the Compose version.
        }
    }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.about_title), onClose)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(24.dp)) {
            Text(stringResource(R.string.about_version, version))
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.about_free))
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.about_copyright))
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.about_gpl), color = PodsColors.muted)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.about_no_warranty), color = PodsColors.muted)
            Spacer(Modifier.height(16.dp))
            LinkRow(stringResource(R.string.licenses), onLicenses)
            LinkRow(stringResource(R.string.about_source)) { open(sourceUrl) }
            if (privacyUrl.isNotBlank()) LinkRow(stringResource(R.string.privacy)) { open(privacyUrl) }
            failed?.let { Hint(stringResource(R.string.about_link_failed, it)) }
            Section(stringResource(R.string.about_credits_title))
            Text(stringResource(R.string.about_credits), color = PodsColors.muted)
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.trademark_notice), color = PodsColors.muted)
        }
    }
}
