package com.sovereignedge.wakingpath.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.sovereignedge.wakingpath.data.PuzzleHelp

/** The in-game address, tap to copy: players type these into the game's browser character by character. */
@Composable
fun AddressBox(address: String, modifier: Modifier = Modifier) {
    val clipboard = LocalClipboardManager.current
    // Drawn like a browser's address bar: the buttons are decoration, the address is what gets copied.
    Surface(
        shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth().clickable { clipboard.setText(AnnotatedString(address)) },
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("\u2190 \u2192 \u27F3", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f))
                Text(address, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace), color = MaterialTheme.colorScheme.primary)
            }
            Text("Tap to copy", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Stands in front of a page that describes disturbing material until the player chooses to read on. */
@Composable
fun ContentWarning(warning: String, onShow: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Content warning", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                "In the game this place deals with: $warning. The page below only says what you need to get past it.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer,
            )
            OutlinedButton(onClick = onShow) { Text("Show the page") }
        }
    }
}

/**
 * A puzzle's help, one step at a time: the nudge, then the hint, then the answer. [startAt] is how many steps the
 * player's setup opens straight away (0 = nothing beyond where the puzzle is).
 */
@Composable
fun PuzzleSteps(help: PuzzleHelp, startAt: Int, pageKey: Long) {
    var shown by rememberSaveable(pageKey) { mutableIntStateOf(startAt.coerceIn(0, help.steps.size)) }
    if (help.where.isNotBlank()) {
        Text("Where", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Markdown(help.where)
        Spacer(Modifier.height(12.dp))
    }
    help.steps.forEachIndexed { i, (label, text) ->
        if (i < shown) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = if (label == "Answer") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary)
            Markdown(text)
            Spacer(Modifier.height(12.dp))
        }
    }
    if (shown < help.steps.size) {
        Button(onClick = { shown++ }) { Text("Show the ${help.steps[shown].first.lowercase()}") }
        Spacer(Modifier.height(12.dp))
    }
}
