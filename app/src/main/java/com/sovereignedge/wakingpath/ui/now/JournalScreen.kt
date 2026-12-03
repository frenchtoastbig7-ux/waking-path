package com.sovereignedge.wakingpath.ui.now

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.sovereignedge.wakingpath.data.JournalEntry
import com.sovereignedge.wakingpath.ui.common.AppIcon
import com.sovereignedge.wakingpath.ui.common.AppIconButton
import com.sovereignedge.wakingpath.ui.common.EmptyState
import com.sovereignedge.wakingpath.ui.common.GroupLabel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val TIME = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val DAY = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL)

private fun JournalEntry.moment() = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault())

/** One journal line: the time, then what happened. The player's own notes are set apart from what the app logged. */
@Composable
fun JournalLine(line: JournalEntry, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        Text(line.moment().format(TIME), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(72.dp))
        Text(
            if (line.type == "note") "“${line.text}”" else line.text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (line.type == "note") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
    }
}

/** The whole history of the active playthrough, newest day first, with a box to add a note. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(app: GuideApp, onBack: () -> Unit, onOpenEntry: (Long) -> Unit) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val playthrough = settings.activePlaythrough
    val journal by remember(playthrough) { app.repo.journal(playthrough) }.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var draft by rememberSaveable { mutableStateOf("") }
    val today = LocalDate.now()

    Scaffold(
        topBar = { TopAppBar(title = { Text("JOURNAL") }, navigationIcon = { AppIconButton(R.drawable.ic_arrow_back, "Back", onClick = onBack) }) },
    ) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize().navigationBarsPadding()) {
            if (journal.isEmpty()) {
                EmptyState(R.drawable.ic_book, "Nothing logged yet", "Steps and finds are written here as you tick them off. You can add your own notes below.", Modifier.weight(1f))
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                    journal.groupBy { it.moment().toLocalDate() }.forEach { (day, lines) ->
                        item(key = "d:$day") {
                            GroupLabel(
                                when (day) {
                                    today -> "Today"
                                    today.minusDays(1) -> "Yesterday"
                                    else -> day.format(DAY)
                                },
                            )
                        }
                        items(lines, key = { "j:${it.id}" }) { line ->
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickable(enabled = line.entryId != 0L) { onOpenEntry(line.entryId) }
                                    .padding(start = 24.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                JournalLine(line, Modifier.weight(1f))
                                // Only the player's own notes can be removed here; logged lines follow the ticks.
                                if (line.type == "note") AppIconButton(R.drawable.ic_close, "Delete note") { scope.launch { app.repo.deleteJournalEntry(line.id) } }
                                else Spacer(Modifier.width(48.dp))
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Add a note to the journal") },
                    enabled = playthrough != 0L,
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                FilledIconButton(
                    enabled = draft.isNotBlank() && playthrough != 0L,
                    onClick = {
                        val text = draft
                        draft = ""
                        scope.launch { app.repo.addJournalNote(playthrough, text) }
                    },
                ) { AppIcon(R.drawable.ic_send, "Add note") }
            }
        }
    }
}
