package dev.fazepod.settings

import androidx.annotation.RawRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.fazepod.design.PodsColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Exact copies of LICENSE and THIRD_PARTY_NOTICES.md, which CI compares. The notices hold the MIT and BSD texts. */
private enum class Document(val title: Int, @RawRes val text: Int) {
    GPL(R.string.license_gpl, R.raw.gpl_3_0),
    NOTICES(R.string.license_notices, R.raw.third_party_notices),
    APACHE(R.string.license_apache, R.raw.apache_2_0),
}

@Composable
fun LicensesScreen(onClose: () -> Unit) {
    val resources = LocalContext.current.resources
    val texts by produceState(emptyMap<Document, List<String>>(), resources) {
        value = withContext(Dispatchers.IO) {
            Document.entries.associateWith { document ->
                paragraphs(resources.openRawResource(document.text).bufferedReader().use { it.readText() })
            }
        }
    }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        Header(stringResource(R.string.licenses), onClose)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(24.dp)) {
            item { Text(stringResource(R.string.license_intro), color = PodsColors.muted) }
            for (document in Document.entries) {
                val opened = open == document.name
                item(document.name) {
                    DocumentRow(stringResource(document.title), opened) { open = document.name.takeUnless { opened } }
                }
                // One item per paragraph, so that only the visible part of a long text is laid out.
                if (opened) items(texts[document].orEmpty()) { Paragraph(it) }
            }
        }
    }
}

@Composable
private fun DocumentRow(title: String, opened: Boolean, onClick: () -> Unit) {
    val state = stringResource(if (opened) R.string.license_shown else R.string.license_hidden)
    Box(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = state },
        contentAlignment = Alignment.CenterStart,
    ) { Text(title, color = PodsColors.accent) }
}

@Composable
private fun Paragraph(text: String) {
    val title = text.startsWith("#")
    Text(
        if (title) text.trimStart('#', ' ') else text,
        if (title) Modifier.padding(top = 16.dp, bottom = 8.dp).semantics { heading() }
        else Modifier.padding(bottom = 8.dp),
        color = if (title) PodsColors.text else PodsColors.muted,
        style = if (title) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodySmall,
    )
}

private val ownLine = listOf("- ", "* ", "http", "Copyright ")

/**
 * Splits at blank lines and undoes the fixed line width, which a phone cannot show. A line stays apart after a
 * short one, and so do list items, links and copyright notices. Every word is kept.
 */
internal fun paragraphs(text: String): List<String> = text.split(Regex("\\n\\s*\\n")).map { block ->
    val lines = block.lines().map(String::trim).filter(String::isNotEmpty)
    lines.withIndex().joinToString("") { (index, line) ->
        val previous = lines.getOrNull(index - 1)
        when {
            previous == null -> line
            previous.length < 45 || ownLine.any { line.startsWith(it) } -> "\n$line"
            else -> " $line"
        }
    }
}.filter(String::isNotEmpty)
