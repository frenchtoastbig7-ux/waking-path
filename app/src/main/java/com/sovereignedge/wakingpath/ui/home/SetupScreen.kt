package com.sovereignedge.wakingpath.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.sovereignedge.wakingpath.ui.common.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import com.sovereignedge.wakingpath.ui.common.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Playthrough
import com.sovereignedge.wakingpath.data.Setup
import com.sovereignedge.wakingpath.data.Style
import com.sovereignedge.wakingpath.ui.SunsetBar
import com.sovereignedge.wakingpath.ui.common.AppIcon
import com.sovereignedge.wakingpath.ui.common.AppIconButton
import com.sovereignedge.wakingpath.ui.common.ConfirmDialog
import com.sovereignedge.wakingpath.ui.common.Tile
import com.sovereignedge.wakingpath.ui.entries.kindIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val STEPS = 5

/**
 * The guided setup for a playthrough, new or existing: one question per screen (how you want to play, what you are
 * going after, the build for each character, how much the app should say), then a summary. Every answer can be
 * changed later by running it again from the playthrough list.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SetupScreen(app: GuideApp, playthroughId: Long, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf<Playthrough?>(null) }
    var name by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var setup by rememberSaveable(stateSaver = Saver<Setup, String>(save = { it.toJson() }, restore = { Setup.parse(it) })) { mutableStateOf(Setup()) }
    // True once the stored playthrough has been read into the fields; after that, restored answers win.
    var filledIn by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // Whether the player has touched goals or suggestions themselves; until then they follow the chosen styles.
    var goalsTouched by rememberSaveable { mutableStateOf(playthroughId != 0L) }
    var confirmDelete by remember { mutableStateOf(false) }
    val isNew = playthroughId == 0L

    LaunchedEffect(playthroughId) {
        if (!isNew) withContext(Dispatchers.IO) { app.repo.playthroughNow(playthroughId) }?.let {
            loaded = it
            if (!filledIn) {
                name = it.name
                notes = it.notes
                setup = it.setup
                filledIn = true
            }
        }
    }
    val leave: () -> Unit = { if (step > 0) step-- else onDone() }
    BackHandler(onBack = leave)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "NEW PLAYTHROUGH" else "EDIT PLAYTHROUGH") },
                navigationIcon = { AppIconButton(if (step == 0) R.drawable.ic_close else R.drawable.ic_arrow_back, if (step == 0) "Cancel" else "Back", onClick = leave) },
            )
        },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().navigationBarsPadding().padding(horizontal = 20.dp)) {
            SunsetBar((step + 1f) / STEPS)
            Spacer(Modifier.height(18.dp))
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when (step) {
                    0 -> {
                        Heading("How do you want to play?", "Pick as many as fit. This sets sensible defaults for the next steps, which you can still change.")
                        OutlinedTextField(name, { name = it }, label = { Text("Name this run") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(12.dp))
                        Style.all.forEach { style ->
                            val on = style.id in setup.styles
                            Choice(style.label, style.effect, on) {
                                val styles = if (on) setup.styles - style.id else setup.styles + style.id
                                setup = if (goalsTouched) setup.copy(styles = styles)
                                else setup.copy(styles = styles, goals = Style.goalsFor(styles), nearby = Style.nearbyFor(styles))
                            }
                        }
                    }
                    1 -> {
                        Heading("What are you going after?", "The app tracks and suggests only the groups you tick. The walkthrough is always tracked.")
                        (Kind.NETWORK + Kind.PUZZLE).forEach { kind ->
                            val on = kind.name in setup.goals
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    goalsTouched = true
                                    setup = setup.copy(goals = if (on) setup.goals - kind.name else setup.goals + kind.name)
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(on, onCheckedChange = null)
                                Spacer(Modifier.width(12.dp))
                                AppIcon(kindIcon(kind), null, Modifier.size(22.dp))
                                Spacer(Modifier.width(12.dp))
                                Column {
                                    Text(kind.label, style = MaterialTheme.typography.titleMedium)
                                    Text(kind.blurb, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    2 -> {
                        Heading(
                            "Which ending are you after?",
                            "Three are known. One needs nothing extra; the other two need a side errand that starts in Chapter I.",
                        )
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Setup.ENDINGS.forEach { (id, label) ->
                                FilterChip(selected = setup.ending == id, onClick = { setup = setup.copy(ending = id) }, label = { Text(label) })
                            }
                        }
                        if (Setup.endingTip(setup.ending).isNotEmpty()) Text(Setup.endingTip(setup.ending), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(14.dp))
                        Text("Puzzle pages open at", style = MaterialTheme.typography.titleMedium)
                        Text("More help is always one tap away.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Setup.HELP.forEach { (id, label) ->
                                FilterChip(selected = setup.help == id, onClick = { setup = setup.copy(help = id) }, label = { Text(label.replaceFirstChar { it.uppercase() }) })
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        OutlinedTextField(
                            setup.notes, { setup = setup.copy(notes = it) },
                            label = { Text("Anything else about this run (optional)") },
                            placeholder = { Text("Blind run, no Skip button, chasing Speedrunner") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    3 -> {
                        Heading("How much should the guide say?", "This changes what you see, not what is in the guide. Full pages are always one tap away.")
                        Choice("Step by step", "Walkthrough steps open one action at a time.", setup.stepByStep) { setup = setup.copy(stepByStep = true) }
                        Choice("Summaries only", "Steps open on their page; you read as much as you want.", !setup.stepByStep) { setup = setup.copy(stepByStep = false) }
                        Spacer(Modifier.height(14.dp))
                        Text("Side places suggested at your current level", style = MaterialTheme.typography.titleMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Setup.NEARBY_CHOICES.forEach { (count, label) ->
                                FilterChip(selected = setup.nearby == count, onClick = { goalsTouched = true; setup = setup.copy(nearby = count) }, label = { Text(label) })
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                                Text("Hide the path ahead", style = MaterialTheme.typography.titleMedium)
                                Text("Step names past the next one, and places on the network map you haven't reached, stay hidden until you get there.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(setup.hideAhead, { setup = setup.copy(hideAhead = it) })
                        }
                    }
                    else -> {
                        Heading(name.ifBlank { "Your playthrough" }, "Here's what the app will do. Go back to change anything.")
                        Summary("Play style", setup.styleLine().ifBlank { "No particular style" })
                        Summary("Going after", (listOf(Kind.STORY) + Kind.NETWORK.filter { it.name in setup.goals }).joinToString(", ") { it.label })
                        Summary("Aims", setup.buildLine().ifBlank { "Nothing set" })
                        Summary(
                            "Guide",
                            listOf(
                                if (setup.stepByStep) "Steps one at a time" else "Step summaries",
                                Setup.NEARBY_CHOICES.first { it.first == setup.nearby }.second.lowercase() + " nearby suggestions",
                                if (setup.hideAhead) "path ahead hidden" else "path ahead visible",
                            ).joinToString(", "),
                        )
                        if (!isNew) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(notes, { notes = it }, label = { Text("Where you are right now (optional)") }, modifier = Modifier.fillMaxWidth())
                            TextButton(onClick = { confirmDelete = true }) { Text("Delete this playthrough", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (step > 0) OutlinedButton(onClick = { step-- }, modifier = Modifier.weight(1f).height(52.dp)) { Text("Back") }
                Button(
                    // An existing playthrough must be loaded before it can be saved over, or a new one would be made instead.
                    enabled = !saving && (isNew || loaded != null) && (step > 0 || name.isNotBlank()),
                    modifier = Modifier.weight(2f).height(52.dp),
                    onClick = {
                        if (step < STEPS - 1) step++ else if (!saving) scope.launch {
                            saving = true
                            val saved = (loaded ?: Playthrough(0, "", "", "", "", 0)).copy(
                                name = name, style = setup.styleLine(), build = setup.buildLine(), notes = notes, setup = setup,
                            )
                            val id = app.repo.savePlaythrough(saved)
                            // A new playthrough becomes the one being played.
                            if (isNew) app.settings.setActivePlaythrough(id)
                            onDone()
                        }
                    },
                ) { Text(if (step < STEPS - 1) "Next" else if (isNew) "Start playthrough" else "Save") }
            }
        }
    }

    if (confirmDelete) ConfirmDialog(
        title = "Delete this playthrough?",
        text = "Its progress and journal are deleted. The guide itself and your other playthroughs are not touched.",
        onConfirm = {
            scope.launch {
                app.repo.deletePlaythrough(playthroughId)
                app.ensureActivePlaythrough()
                onDone()
            }
        },
        onDismiss = { confirmDelete = false },
    )
}

@Composable
private fun Heading(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.headlineMedium)
    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(16.dp))
}

/** A large tappable option with a line saying what it does. */
@Composable
private fun Choice(title: String, body: String, selected: Boolean, onClick: () -> Unit) {
    Tile(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        tone = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.clickable(onClick = onClick).fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
            Text(body, style = MaterialTheme.typography.bodySmall, color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Summary(label: String, value: String) {
    Column(Modifier.padding(vertical = 6.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
