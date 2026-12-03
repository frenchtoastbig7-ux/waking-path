package com.sovereignedge.wakingpath.ui.now

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.sovereignedge.wakingpath.ui.common.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import com.sovereignedge.wakingpath.ui.common.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.data.Companion
import com.sovereignedge.wakingpath.data.Entry
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Setup
import com.sovereignedge.wakingpath.data.Walkthrough
import com.sovereignedge.wakingpath.ui.SunsetBar
import com.sovereignedge.wakingpath.ui.common.AppIconButton
import com.sovereignedge.wakingpath.ui.common.BigTitleBar
import com.sovereignedge.wakingpath.ui.common.GroupLabel
import com.sovereignedge.wakingpath.ui.common.Pill
import com.sovereignedge.wakingpath.ui.common.TextPromptDialog
import com.sovereignedge.wakingpath.ui.common.Tile
import kotlinx.coroutines.launch

/**
 * The companion tab: where the player is in the story, the mission to do next, what is worth doing while they are in
 * that part of the map, and the last few lines of their journal. Everything on it follows from what they have ticked.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowScreen(
    app: GuideApp,
    modifier: Modifier,
    onOpenEntry: (Long) -> Unit,
    onPlay: (Long) -> Unit,
    onOpenJournal: () -> Unit,
    onOpenAi: () -> Unit,
    onOpenSettings: () -> Unit,
    onManagePlaythroughs: () -> Unit,
    onNewPlaythrough: () -> Unit,
    onEditPlaythrough: () -> Unit,
) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val playthroughs by remember { app.repo.playthroughs() }.collectAsStateWithLifecycle(emptyList())
    val active = playthroughs.firstOrNull { it.id == settings.activePlaythrough }
    val placed by remember(settings.activePlaythrough) { app.repo.placed(settings.activePlaythrough) }.collectAsStateWithLifecycle(emptyList())
    val journal by remember(settings.activePlaythrough) { app.repo.journal(settings.activePlaythrough) }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var addingNote by remember { mutableStateOf(false) }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            BigTitleBar(
                title = "Now",
                subtitle = active?.let { listOf(it.name, it.style).filter { part -> part.isNotBlank() }.joinToString("  ·  ") } ?: "Your companion through the story",
                scrollBehavior = scrollBehavior,
                actions = {
                    AppIconButton(R.drawable.ic_sparkle, "Ask your own AI", onClick = onOpenAi)
                    if (active != null) AppIconButton(R.drawable.ic_person, "Playthroughs", onClick = onManagePlaythroughs)
                    AppIconButton(R.drawable.ic_settings, "Settings", onClick = onOpenSettings)
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().verticalScroll(rememberScrollState())) {
            if (active == null) {
                Tile(Modifier.fillMaxWidth().padding(16.dp)) {
                    Column(Modifier.padding(20.dp)) {
                        Text("START A PLAYTHROUGH", style = MaterialTheme.typography.titleLarge)
                        Text(
                            "This tab follows one run of the game: it keeps your place in the story, points you at what's worth doing where you are, and keeps a journal as you go.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = onNewPlaythrough) { Text("+ New Playthrough") }
                    }
                }
                return@Column
            }

            val setup = active.setup
            val standing = Companion.standing(placed, setup)
            val next = standing.next
            val tick = { entry: Entry, done: Boolean ->
                scope.launch {
                    app.repo.setEntryDone(active.id, entry.id, done)
                    // Finishing the current quest moves the story on; say where it went.
                    if (done && entry.id == next?.id) {
                        val after = Companion.standing(placed.map { if (it.id == entry.id) it.copy(doneAt = 1) else it }, setup).next
                        app.generator.message.value = if (after != null) "Done. Next up: ${after.title}" else "That was the last step. Main path complete."
                    }
                }
                Unit
            }

            // ---------- Missable ----------
            if (standing.warnings.isNotEmpty()) {
                Tile(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), tone = MaterialTheme.colorScheme.errorContainer) {
                    Column(Modifier.padding(20.dp)) {
                        Text("BEFORE YOU GO ON", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onErrorContainer)
                        Text("These are lost for good once a step ahead is done.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                        Spacer(Modifier.height(8.dp))
                        standing.warnings.take(6).forEach { (entry, quest) ->
                            Column(Modifier.fillMaxWidth().clickable { onOpenEntry(entry.id) }.padding(vertical = 6.dp)) {
                                Text(entry.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
                                Text(
                                    "${entry.kind.label} · locks after ${quest.title}" + entry.missable.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (standing.warnings.size > 6) Text("and ${standing.warnings.size - 6} more", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }

            // ---------- Up next ----------
            Tile(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), tone = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(20.dp)) {
                    if (standing.chapter.isNotBlank()) {
                        Text(
                            "${standing.chapter.uppercase()}  ·  ${standing.chapterDone}/${standing.chapterTotal}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.height(8.dp))
                        SunsetBar(if (standing.chapterTotal == 0) 0f else standing.chapterDone.toFloat() / standing.chapterTotal)
                        Spacer(Modifier.height(16.dp))
                    }
                    if (next == null) {
                        Text("MAIN PATH COMPLETE", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "All ${standing.storyTotal} walkthrough steps are ticked off. The network still has side sites, secrets and achievements to find.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        val walkthrough = remember(next.id, next.body) { Walkthrough.parse(next.body) }
                        Text("UP NEXT", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(next.title, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.clickable { onOpenEntry(next.id) })
                        if (next.region.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Pill(next.region, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                        if (next.summary.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(next.summary, style = MaterialTheme.typography.bodyLarge)
                        }
                        if (walkthrough.start.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text("HOW YOU GET HERE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(walkthrough.start, style = MaterialTheme.typography.bodyMedium)
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Players who asked for summaries get the page; the rest get play mode when there are steps.
                            if (walkthrough.steps.isNotEmpty() && setup.stepByStep) Button(onClick = { onPlay(next.id) }) { Text("Play step by step") }
                            else Button(onClick = { onOpenEntry(next.id) }) { Text("Open") }
                            OutlinedButton(onClick = { tick(next, true) }) { Text("Mark done") }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Story ${standing.storyDone} of ${standing.storyTotal}" + (standing.last?.let { "  ·  last: ${it.title}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // ---------- Nearby ----------
            if (standing.region.isNotBlank() && setup.nearby > 0) {
                GroupLabel("While you're in ${standing.region}")
                if (standing.nearby.isEmpty()) {
                    Text(
                        "Nothing left here among the things you're going after.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                } else {
                    standing.nearby.forEach { entry ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onOpenEntry(entry.id) }.padding(start = 8.dp, end = 20.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = false, onCheckedChange = { tick(entry, true) })
                            Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                Text(entry.kind.label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                                Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                if (entry.summary.isNotBlank()) {
                                    Text(entry.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                    Text(
                        "From the groups you're going after. Tick one off and the next takes its place.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                    )
                }
            }

            // ---------- Goals ----------
            val goals = (Kind.NETWORK + Kind.PUZZLE).filter { setup.goal(it) }.mapNotNull { kind ->
                placed.filter { it.kind == kind }.takeIf { it.isNotEmpty() }?.let { rows -> Triple(kind, rows.count { it.done }, rows.size) }
            }
            if (goals.isNotEmpty()) {
                GroupLabel("What you're going after")
                Tile(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                        goals.forEach { (kind, done, total) ->
                            Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(kind.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                Text("$done/$total", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            SunsetBar(done.toFloat() / total, Modifier.height(4.dp))
                        }
                    }
                }
            }

            // ---------- This run ----------
            GroupLabel("This run")
            Tile(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Column(Modifier.clickable(onClick = onEditPlaythrough).fillMaxWidth().padding(20.dp)) {
                    val line = setup.buildLine()
                    if (line.isBlank() && active.notes.isBlank()) {
                        Text("Tap to choose your ending and how much help puzzles show.", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (line.isNotBlank()) Text(line.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    val tip = Setup.endingTip(setup.ending)
                    if (tip.isNotEmpty()) Text(tip, style = MaterialTheme.typography.bodyMedium)
                    if (active.notes.isNotBlank()) Text(active.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // ---------- Journal ----------
            GroupLabel("Journal")
            if (journal.isEmpty()) {
                Text("Nothing logged yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 24.dp))
            } else {
                journal.take(3).forEach { line -> JournalLine(line, Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) }
            }
            Row(Modifier.padding(horizontal = 12.dp)) {
                TextButton(onClick = { addingNote = true }) { Text("Add a note") }
                TextButton(onClick = onOpenJournal) { Text("Open journal") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (addingNote && active != null) TextPromptDialog(
        title = "Journal note",
        label = "What happened?",
        confirmLabel = "Add",
        onDismiss = { addingNote = false },
        onConfirm = { text -> scope.launch { app.repo.addJournalNote(active.id, text) } },
    )
}
