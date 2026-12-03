package com.sovereignedge.wakingpath.ui.entries

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.AlertDialog
import com.sovereignedge.wakingpath.ui.common.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import com.sovereignedge.wakingpath.ui.common.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.ai.Generator
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.PuzzleHelp
import com.sovereignedge.wakingpath.ui.common.AddressBox
import com.sovereignedge.wakingpath.ui.common.ContentWarning
import com.sovereignedge.wakingpath.ui.common.PuzzleSteps
import com.sovereignedge.wakingpath.data.Source
import com.sovereignedge.wakingpath.data.Walkthrough
import com.sovereignedge.wakingpath.ui.LocalNeedPlaythrough
import com.sovereignedge.wakingpath.ui.common.rememberStoryAhead
import com.sovereignedge.wakingpath.ui.common.AppIconButton
import com.sovereignedge.wakingpath.ui.common.ConfirmDialog
import com.sovereignedge.wakingpath.ui.common.Markdown
import com.sovereignedge.wakingpath.ui.common.Pill
import com.sovereignedge.wakingpath.ui.common.Tile
import kotlinx.coroutines.launch

/** One guide page. The text comes from the built-in guide or the player's own notes; an AI draft is an optional extra. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(app: GuideApp, entryId: Long, onBack: () -> Unit, onOpenSettings: () -> Unit, onOpenAi: () -> Unit, onPlay: (step: Int) -> Unit) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val playthrough = settings.activePlaythrough
    val needPlaythrough = LocalNeedPlaythrough.current
    val entry by remember(entryId, playthrough) { app.repo.entry(entryId, playthrough) }.collectAsStateWithLifecycle(null)
    val playthroughs by remember { app.repo.playthroughs() }.collectAsStateWithLifecycle(emptyList())
    val running by app.generator.running.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val jobKey = Generator.bodyKey(entryId)
    val job = running[jobKey]
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var confirmRewrite by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val write = { app.generator.writeBody(entryId) }
    val ahead = rememberStoryAhead(app)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { AppIconButton(R.drawable.ic_arrow_back, "Back", onClick = onBack) },
                actions = {
                    AppIconButton(R.drawable.ic_sparkle, "Ask your own AI about this", onClick = onOpenAi)
                    AppIconButton(R.drawable.ic_delete, "Delete") { confirmDelete = true }
                },
            )
        },
    ) { padding ->
        val current = entry ?: return@Scaffold
        // Story still ahead stays covered until the player chooses to read it.
        if (ahead(current)) {
            Column(Modifier.padding(padding).fillMaxSize().padding(horizontal = 4.dp)) {
                Text(
                    "This step is further on than where you are, and your playthrough hides the story ahead.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                com.sovereignedge.wakingpath.ui.common.SpoilerRow { com.sovereignedge.wakingpath.ui.common.Spoilers.reveal(current.id) }
            }
            return@Scaffold
        }
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Pill(
                listOf(current.region, current.category, current.level.takeIf { it > 0 }?.let { "Level $it" }.orEmpty()).filter { it.isNotBlank() }.joinToString("  ·  "),
                MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer,
            )
            if (current.missable.isNotBlank() && !current.done) {
                Spacer(Modifier.height(10.dp))
                Tile(Modifier.fillMaxWidth(), tone = MaterialTheme.colorScheme.errorContainer) {
                    Column(Modifier.padding(14.dp)) {
                        Text(
                            "MISSABLE" + current.locksAfter.takeIf { it.isNotBlank() }?.let { "  ·  LOCKS AFTER ${it.uppercase()}" }.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(current.missable, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(current.title, style = MaterialTheme.typography.headlineMedium)
            if (current.summary.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(current.summary, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (current.address.isNotBlank()) {
                Spacer(Modifier.height(12.dp))
                AddressBox(current.address)
            }
            if (current.kind.checkable) {
                Spacer(Modifier.height(16.dp))
                Tile(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(when (current.kind) { Kind.STORY -> "Done"; Kind.PUZZLE -> "Solved"; else -> "Found" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Switch(checked = current.done, onCheckedChange = { done ->
                            if (playthrough == 0L) needPlaythrough() else scope.launch { app.repo.setEntryDone(playthrough, entryId, done) }
                        })
                    }
                }
            }
            Spacer(Modifier.height(20.dp))

            when {
                job != null -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(job.status, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { app.generator.cancel(jobKey) }) { Text("Stop") }
                    }
                    if (job.partial.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Markdown(job.partial)
                    }
                }
                current.body.isBlank() -> {
                    Text(
                        "No write-up for this yet. Add your own notes, or ask your own AI with the sparkle button above.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { editing = true }) { Text("Write my notes") }
                        // An optional extra: only offered once the player has added an API key in Settings.
                        if (settings.hasApiKey) OutlinedButton(onClick = write) { Text("Draft with AI") }
                    }
                }
                else -> {
                    // Walkthroughs with numbered objectives can be followed one step at a time.
                    if (remember(current.body) { Walkthrough.parse(current.body).steps.size >= 2 }) {
                        Button(onClick = { onPlay(0) }) { Text("Play step by step") }
                        Spacer(Modifier.height(16.dp))
                    }
                    val setup = playthroughs.firstOrNull { it.id == playthrough }?.setup
                    val puzzle = remember(current.body) { if (current.kind == Kind.PUZZLE) PuzzleHelp.parse(current.body) else null }
                    var cleared by rememberSaveable(entryId) { mutableStateOf(false) }
                    when {
                        current.warning.isNotBlank() && !cleared -> ContentWarning(current.warning) { cleared = true }
                        puzzle != null -> {
                            val start = when (setup?.help) { "hint" -> 2; "answer" -> 3; else -> 1 }
                            PuzzleSteps(puzzle, start, entryId)
                            if (puzzle.rest.isNotBlank()) Markdown(puzzle.rest)
                        }
                        else -> Markdown(current.body)
                    }
                    Spacer(Modifier.height(20.dp))
                    Text(
                        when (current.source) {
                            Source.PACK -> "From the built-in guide. If a step doesn't match your game, edit it to keep your own version."
                            Source.USER -> "Your own notes."
                            Source.AI -> "Drafted by AI and not checked by a person. Edit it if a step doesn't match your game."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { editing = true }) { Text("Edit") }
                        if (settings.hasApiKey) TextButton(onClick = { confirmRewrite = true }) { Text("Rewrite with AI") }
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (confirmDelete) ConfirmDialog(
        title = "Delete this entry?",
        text = "It is removed from the list along with its page and any notes you wrote on it.",
        onConfirm = { scope.launch { app.repo.deleteEntry(entryId) }; onBack() },
        onDismiss = { confirmDelete = false },
    )
    if (confirmRewrite) ConfirmDialog(
        title = "Rewrite this page?",
        text = "An AI draft replaces the current text when it is finished.",
        confirmLabel = "Rewrite",
        onConfirm = write,
        onDismiss = { confirmRewrite = false },
    )
    if (editing) entry?.let { current ->
        NotesDialog(
            initial = current.body,
            onDismiss = { editing = false },
            onSave = { text -> scope.launch { app.repo.setBody(entryId, text.trim(), Source.USER) }; editing = false },
        )
    }
}

/** The page text as plain Markdown, for the player to write or correct. */
@Composable
private fun NotesDialog(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    // Saveable, so a half-written note survives a rotation.
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("NOTES") },
        text = {
            Column {
                OutlinedTextField(text, { text = it }, minLines = 8, maxLines = 14, modifier = Modifier.fillMaxWidth())
                Text(
                    "Plain text works. Lines starting with - or 1. become lists, and ## makes a heading.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
