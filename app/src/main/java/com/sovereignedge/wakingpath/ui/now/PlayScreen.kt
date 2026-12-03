package com.sovereignedge.wakingpath.ui.now

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.sovereignedge.wakingpath.ui.common.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import com.sovereignedge.wakingpath.ui.common.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.data.Companion
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Setup
import com.sovereignedge.wakingpath.data.Walkthrough
import com.sovereignedge.wakingpath.ui.LocalNeedPlaythrough
import com.sovereignedge.wakingpath.ui.SunsetBar
import com.sovereignedge.wakingpath.ui.common.AppIconButton
import com.sovereignedge.wakingpath.ui.common.Markdown
import com.sovereignedge.wakingpath.ui.common.Tile
import com.sovereignedge.wakingpath.ui.common.inline
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One screenful of play mode: a small label over one piece of the walkthrough in large type. */
private data class Card(val label: String, val text: String)

/**
 * Play mode: a quest's walkthrough one objective at a time, in type large enough to read from the sofa, with the
 * screen kept awake. The last card gathers what can be missed and offers to mark the quest complete, which moves
 * the story on.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayScreen(app: GuideApp, entryId: Long, startStep: Int, onBack: () -> Unit, onOpenPage: () -> Unit) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val playthrough = settings.activePlaythrough
    val entry by remember(entryId, playthrough) { app.repo.entry(entryId, playthrough) }.collectAsStateWithLifecycle(null)
    val needPlaythrough = LocalNeedPlaythrough.current
    val scope = rememberCoroutineScope()
    // -1 until the page has loaded, so a requested starting step can be turned into a card position once.
    var index by rememberSaveable(entryId) { mutableIntStateOf(-1) }
    var showStuck by rememberSaveable(entryId) { mutableStateOf(false) }

    // A phone that dims mid-shootout is no companion.
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    val current = entry
    val walkthrough = remember(current?.body) { Walkthrough.parse(current?.body.orEmpty()) }
    val cards = remember(walkthrough) {
        buildList {
            if (walkthrough.start.isNotBlank()) add(Card("WHERE IT STARTS", walkthrough.start))
            walkthrough.steps.forEachIndexed { i, step -> add(Card("STEP ${i + 1} OF ${walkthrough.steps.size}", step)) }
        }
    }
    // One extra position after the last card: the wrap-up.
    val last = cards.size
    // Where the numbered steps begin among the cards (after the "where it starts" card, if there is one).
    val firstStep = if (walkthrough.start.isNotBlank()) 1 else 0
    val playthroughs by remember { app.repo.playthroughs() }.collectAsStateWithLifecycle(emptyList())
    if (index < 0 && current != null) index = if (startStep in 1..walkthrough.steps.size) firstStep + startStep - 1 else 0
    BackHandler { if (index > 0) index-- else onBack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(current?.title?.uppercase().orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { AppIconButton(R.drawable.ic_close, "Leave play mode", onClick = onBack) },
                actions = { AppIconButton(R.drawable.ic_book, "Read the full page", onClick = onOpenPage) },
            )
        },
    ) { padding ->
        if (current == null) return@Scaffold
        Column(Modifier.padding(padding).fillMaxSize().navigationBarsPadding().padding(horizontal = 20.dp)) {
            SunsetBar(if (last == 0) 1f else index.coerceAtLeast(0).toFloat() / last)
            Spacer(Modifier.height(20.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when {
                    cards.isEmpty() -> {
                        // No numbered objectives (the player's own notes, say): show the page as it is.
                        Markdown(current.body.ifBlank { current.summary })
                    }
                    index in 0 until last -> {
                        val card = cards[index]
                        Text(card.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        Text(inline(card.text), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 24.sp, lineHeight = 34.sp))
                        if (walkthrough.stuck.isNotBlank()) {
                            Spacer(Modifier.height(20.dp))
                            if (showStuck) {
                                Tile(Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp)) {
                                        Text("WHERE PLAYERS GET STUCK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                                        Text(inline(walkthrough.stuck), style = MaterialTheme.typography.bodyLarge)
                                    }
                                }
                            } else {
                                TextButton(onClick = { showStuck = true }) { Text("Stuck?") }
                            }
                        }
                    }
                    else -> {
                        Text("BEFORE YOU MOVE ON", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.height(12.dp))
                        if (walkthrough.missable.isNotBlank()) {
                            Text("Don't miss", style = MaterialTheme.typography.titleMedium)
                            Text(inline(walkthrough.missable), style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(16.dp))
                        }
                        if (walkthrough.stuck.isNotBlank()) {
                            Text("If it went wrong", style = MaterialTheme.typography.titleMedium)
                            Text(inline(walkthrough.stuck), style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(16.dp))
                        }
                        if (walkthrough.other.isNotBlank()) Markdown(walkthrough.other)
                        if (walkthrough.missable.isBlank() && walkthrough.stuck.isBlank() && walkthrough.other.isBlank()) {
                            Text("That's the last objective.", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }

            val finishing = cards.isEmpty() || index >= last
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (index > 0 && cards.isNotEmpty()) OutlinedButton(onClick = { index--; showStuck = false }, modifier = Modifier.weight(1f).height(56.dp)) { Text("Back") }
                Button(
                    modifier = Modifier.weight(2f).height(56.dp),
                    onClick = {
                        when {
                            !finishing -> { index++; showStuck = false }
                            current.done || !current.kind.checkable -> onBack()
                            playthrough == 0L -> needPlaythrough()
                            else -> scope.launch {
                                app.repo.setEntryDone(playthrough, entryId, true)
                                if (current.kind == Kind.STORY) {
                                    // Say where the story goes from here.
                                    val next = withContext(Dispatchers.IO) {
                                        val active = app.repo.playthroughNow(playthrough)
                                        Companion.standing(app.repo.entriesNow(Kind.STORY, playthrough), active?.setup ?: Setup()).next
                                    }
                                    app.generator.message.value = if (next != null) "Done. Next up: ${next.title}" else "That was the last step. Main path complete."
                                }
                                onBack()
                            }
                        }
                    },
                ) {
                    Text(
                        when {
                            !finishing -> if (index == last - 1) "Last one done" else "Next"
                            current.done || !current.kind.checkable -> "Close"
                            current.kind == Kind.STORY -> "Step done"
                            else -> "Mark done"
                        },
                    )
                }
            }
        }
    }
}
