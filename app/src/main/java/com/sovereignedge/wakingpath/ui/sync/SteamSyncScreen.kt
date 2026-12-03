package com.sovereignedge.wakingpath.ui.sync

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.sovereignedge.wakingpath.ui.common.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.sync.SteamSync
import com.sovereignedge.wakingpath.ui.common.AppIconButton
import com.sovereignedge.wakingpath.ui.common.Tile

/** Catch a playthrough up from a public Steam profile: ask for the profile, review what would be ticked, apply. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SteamSyncScreen(app: GuideApp, onBack: () -> Unit) {
    val state by app.steam.state.collectAsStateWithLifecycle()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    var profile by rememberSaveable { mutableStateOf("") }
    val leave = { if (state !is SteamSync.State.Working) app.steam.reset(); onBack() }

    Scaffold(
        topBar = { TopAppBar(title = { Text("STEAM SYNC") }, navigationIcon = { AppIconButton(R.drawable.ic_arrow_back, "Back", onClick = leave) }) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when (val s = state) {
                SteamSync.State.Idle -> Column(Modifier.padding(16.dp).verticalScroll(rememberScrollState())) {
                    Tile(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(20.dp)) {
                            Text("Catch up from your achievements", style = MaterialTheme.typography.titleLarge)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Paste your Steam profile link, custom URL name or Steam ID. The app reads which Project DeepWeb achievements that profile has unlocked; " +
                                    "finishing a level proves every walkthrough step before it is done, so those can be ticked for you.",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(12.dp))
                            Text(
                                "Steam only shows achievements for profiles whose game details are public. No sign-in and no password: the app reads the same public page anyone can see, and keeps nothing afterwards.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(16.dp))
                            OutlinedTextField(
                                profile, { profile = it },
                                label = { Text("Steam profile") },
                                placeholder = { Text("steamcommunity.com/id/yourname") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(Modifier.height(12.dp))
                            if (settings.activePlaythrough == 0L) {
                                Text("Start a playthrough first: sync ticks steps in the playthrough you have open.", style = MaterialTheme.typography.bodyMedium)
                            } else {
                                Button(enabled = profile.isNotBlank(), onClick = { app.steam.start(profile, settings.activePlaythrough) }) { Text("Read achievements") }
                            }
                        }
                    }
                    Text(
                        "Not affiliated with Valve or Steam.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, start = 4.dp),
                    )
                }
                is SteamSync.State.Working -> Column(Modifier.fillMaxSize().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(48.dp))
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text(s.what, style = MaterialTheme.typography.bodyLarge)
                }
                is SteamSync.State.Review -> SyncReview(s.who, s.unlocked, s.items, onApply = { app.steam.apply(s, it) }, onCancel = { app.steam.reset() })
                is SteamSync.State.Done -> Message(
                    if (s.ticked == 0) "Nothing was changed" else "Ticked ${s.ticked} ${if (s.ticked == 1) "entry" else "entries"}",
                    "Achievements only mark big milestones, so tick anything since your last one by hand. You can undo any tick on its page.",
                    "Done",
                ) { app.steam.reset(); onBack() }
                is SteamSync.State.Failed -> Message("Sync did not finish", s.message, "Try again") { app.steam.reset() }
            }
        }
    }
}
