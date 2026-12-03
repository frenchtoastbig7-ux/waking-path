package com.sovereignedge.wakingpath.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.sovereignedge.wakingpath.ui.common.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.data.Playthrough
import com.sovereignedge.wakingpath.ui.common.AppIconButton

/** Switch between playthroughs, edit one or start another. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaythroughSheet(app: GuideApp, onDismiss: () -> Unit, onEdit: (Playthrough) -> Unit, onNew: () -> Unit) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val playthroughs by remember { app.repo.playthroughs() }.collectAsStateWithLifecycle(emptyList())
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("PLAYTHROUGHS", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(horizontal = 24.dp))
            Text(
                "Progress is kept separately for each one. Guide pages and pins are shared.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(8.dp))
            playthroughs.forEach { playthrough ->
                Row(
                    Modifier.fillMaxWidth().clickable { app.settings.setActivePlaythrough(playthrough.id) }.padding(start = 12.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = playthrough.id == settings.activePlaythrough, onClick = { app.settings.setActivePlaythrough(playthrough.id) })
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(playthrough.name, style = MaterialTheme.typography.titleMedium)
                        val setup = listOf(playthrough.style, playthrough.build).filter { it.isNotBlank() }.joinToString("  ·  ")
                        if (setup.isNotBlank()) Text(setup, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                    AppIconButton(R.drawable.ic_edit, "Edit ${playthrough.name}") { onEdit(playthrough) }
                }
            }
            Button(onClick = onNew, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) { Text("+ New Playthrough") }
        }
    }
}
