package com.sovereignedge.wakingpath.ui.sync
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.sovereignedge.wakingpath.ui.common.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import com.sovereignedge.wakingpath.ui.common.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.sync.CatchupItem
import com.sovereignedge.wakingpath.ui.common.AppIconButton
import com.sovereignedge.wakingpath.ui.common.GroupLabel
import com.sovereignedge.wakingpath.ui.common.Tile

@Composable
internal fun Message(title: String, body: String, action: String, onAction: () -> Unit) {
    Column(Modifier.padding(16.dp)) {
        Tile(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(20.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(body, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = onAction) { Text(action) }
            }
        }
    }
}

/** What a sync would tick, grouped by the achievement that proves it, for the player to confirm. Used by Steam sync. */
@Composable
internal fun SyncReview(who: String, unlocked: Int, items: List<CatchupItem>, onApply: (Set<Long>) -> Unit, onCancel: () -> Unit) {
    var chosen by remember(items) { mutableStateOf(items.map { it.entry.id }.toSet()) }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                listOfNotNull(who.takeIf { it.isNotBlank() }, "$unlocked achievements unlocked").joinToString("  ·  "),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (items.isEmpty()) "Nothing new to tick: either you are already caught up, or none of your achievements marks a point in the story yet."
                else "These are proven done by your achievements. Untick any you would rather leave.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.weight(1f)) {
            items.groupBy { it.because }.forEach { (achievement, items) ->
                item(key = "h:$achievement") { GroupLabel("From “$achievement”") }
                items(items, key = { it.entry.id }) { item ->
                    val id = item.entry.id
                    Row(
                        Modifier.fillMaxWidth().clickable { chosen = if (id in chosen) chosen - id else chosen + id }.padding(horizontal = 12.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = id in chosen, onCheckedChange = { chosen = if (it) chosen + id else chosen - id })
                        Column {
                            Text(item.entry.title, style = MaterialTheme.typography.bodyLarge)
                            Text(item.entry.category, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp)) {
            OutlinedButton(onClick = onCancel) { Text("Cancel") }
            Spacer(Modifier.weight(1f))
            Button(enabled = chosen.isNotEmpty(), onClick = { onApply(chosen) }) { Text("Tick ${chosen.size}") }
        }
    }
}
