package com.sovereignedge.wakingpath.ui.entries

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import com.sovereignedge.wakingpath.ui.common.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.ai.Generator
import com.sovereignedge.wakingpath.ai.Progress
import com.sovereignedge.wakingpath.ai.REFERENCE_CATEGORIES
import com.sovereignedge.wakingpath.data.Draft
import com.sovereignedge.wakingpath.data.Entry
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Source
import com.sovereignedge.wakingpath.ui.LocalNeedPlaythrough
import com.sovereignedge.wakingpath.ui.SunsetBar
import com.sovereignedge.wakingpath.ui.common.AppIcon
import com.sovereignedge.wakingpath.ui.common.AppIconButton
import com.sovereignedge.wakingpath.ui.common.BigTitleBar
import com.sovereignedge.wakingpath.ui.common.EmptyState
import com.sovereignedge.wakingpath.ui.common.GroupLabel
import com.sovereignedge.wakingpath.ui.common.SpoilerRow
import com.sovereignedge.wakingpath.ui.common.Spoilers
import com.sovereignedge.wakingpath.ui.common.Tile
import com.sovereignedge.wakingpath.ui.common.rememberStoryAhead
import kotlinx.coroutines.launch

fun kindIcon(kind: Kind): Int = when (kind) {
    Kind.STORY -> R.drawable.ic_flag
    Kind.SITE -> R.drawable.ic_explore
    Kind.FTP -> R.drawable.ic_loot
    Kind.FILE -> R.drawable.ic_copy
    Kind.PUZZLE -> R.drawable.ic_star
    Kind.PROGRAM -> R.drawable.ic_style
    Kind.REFERENCE -> R.drawable.ic_book
}

/**
 * A list of guide pages: the built-in guide's, plus anything the player adds. It serves the Story, Explore and Reference tabs and, with
 * [region] set, the list a player reaches by tapping a region on the map and picking a topic.
 * With more than one of [kinds] the player switches between them with chips.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryListScreen(
    app: GuideApp,
    kinds: List<Kind>,
    region: String?,
    title: String,
    modifier: Modifier,
    onOpen: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onBack: (() -> Unit)? = null,
    initial: Kind = kinds.first(),
) {
    // The choice survives the list of kinds changing (a region gaining a type); only a kind that has gone falls back.
    var chosen by rememberSaveable { mutableStateOf(initial) }
    val kind = if (chosen in kinds) chosen else if (initial in kinds) initial else kinds.first()
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val playthrough = settings.activePlaythrough
    val needPlaythrough = LocalNeedPlaythrough.current
    val all by remember(kind, playthrough) { app.repo.entries(kind, playthrough) }.collectAsStateWithLifecycle(emptyList())
    // With "hide the story ahead" on, quests past the next one are covered until tapped.
    val ahead = rememberStoryAhead(app)
    val playthroughs by remember { app.repo.playthroughs() }.collectAsStateWithLifecycle(emptyList())
    val active = playthroughs.firstOrNull { it.id == playthrough }
    val running by app.generator.running.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var section by rememberSaveable { mutableStateOf(REFERENCE_CATEGORIES.first()) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }

    val category = if (kind == Kind.REFERENCE) section else null
    val jobKey = Generator.listKey(kind, region, category)
    val job = running[jobKey]
    val scoped = all.filter { (region == null || it.region == region) && (category == null || it.category == category) }
    val shown = if (query.isBlank()) scoped else scoped.filter {
        it.title.contains(query, ignoreCase = true) || it.summary.contains(query, ignoreCase = true) || it.category.contains(query, ignoreCase = true)
    }
    // Rows are grouped the way the game's map groups them: by chapter for the story, by sub-category otherwise.
    val groups = shown.groupBy { it.category }
    var adding by rememberSaveable { mutableStateOf(false) }
    var collapsed by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val generate = { app.generator.generateList(kind, region, category) }
    val done = scoped.count { it.done }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            BigTitleBar(
                title = title,
                subtitle = when {
                    scoped.isEmpty() -> if (region != null) kind.label else kind.blurb
                    kind.checkable -> "${if (region != null) kind.label + "  ·  " else ""}$done of ${scoped.size} done"
                    else -> "${scoped.size} entries"
                },
                scrollBehavior = scrollBehavior,
                navigationIcon = { if (onBack != null) AppIconButton(R.drawable.ic_arrow_back, "Back", onClick = onBack) },
                actions = {
                    if (scoped.isNotEmpty()) AppIconButton(R.drawable.ic_search, "Search") { searching = !searching; if (!searching) query = "" }
                    AppIconButton(R.drawable.ic_add, "Add my own") { adding = true }
                    // An optional extra: only offered once the player has added an API key in Settings.
                    if (settings.hasApiKey) AppIconButton(R.drawable.ic_sparkle, "Look for more with AI", enabled = job == null) { generate() }
                    AppIconButton(R.drawable.ic_settings, "Settings", onClick = onOpenSettings)
                },
            )
        },
    ) { padding ->
        Column(Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize()) {
            if (kinds.size > 1) ChipRow(kinds.map { it.label }, kind.label) { label -> chosen = kinds.first { it.label == label } }
            if (kind == Kind.REFERENCE) ChipRow(REFERENCE_CATEGORIES, section) { section = it }
            if (searching) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search ${kind.label.lowercase()}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (job != null) JobRow(job, onStop = { app.generator.cancel(jobKey) })

            if (scoped.isEmpty()) {
                if (job == null) EmptyList(kind, region, category, settings.hasApiKey, onAdd = { adding = true }, onGenerate = generate)
            } else {
                LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.fillMaxSize()) {
                    if (kind.checkable && query.isBlank()) item(key = "progress") {
                        Tile(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Column(Modifier.padding(20.dp)) {
                                Text("${done * 100 / scoped.size}%", style = MaterialTheme.typography.headlineMedium)
                                Text("$done of ${scoped.size} done in this playthrough", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(12.dp))
                                SunsetBar(done.toFloat() / scoped.size)
                                // The story list is in play order, so the first unticked quest is where the player is.
                                if (kind == Kind.STORY && region == null) all.firstOrNull { !it.done }?.let { next ->
                                    Spacer(Modifier.height(14.dp))
                                    Text("NEXT UP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    Text(next.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.clickable { onOpen(next.id) })
                                }
                                if (kind == Kind.STORY && region == null) {
                                    Spacer(Modifier.height(8.dp))
                                    // The same switch as in the playthrough's setup, kept here where the story is read.
                                    val hiding = active?.setup?.hideAhead == true
                                    val flip = { on: Boolean ->
                                        val current = active
                                        if (current == null) needPlaythrough() else scope.launch { app.repo.savePlaythrough(current.copy(setup = current.setup.copy(hideAhead = on))) }
                                        Unit
                                    }
                                    Row(
                                        Modifier.fillMaxWidth().toggleable(value = hiding, role = Role.Switch, onValueChange = flip),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Hide the story ahead", style = MaterialTheme.typography.titleSmall)
                                            Text(
                                                if (hiding) "Later steps are covered. Tap one to reveal it." else "Every step's name and write-up is shown.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        Switch(checked = hiding, onCheckedChange = null)
                                    }
                                }
                            }
                        }
                    }
                    groups.forEach { (name, rows) ->
                        // A tap on a heading folds its chapter or group away; a search shows every match regardless.
                        val folded = kind != Kind.REFERENCE && query.isBlank() && "${kind.name}:$name" in collapsed
                        // Type-prefixed keys: a header and a row must never collide.
                        if (kind != Kind.REFERENCE) item(key = "h:$name") {
                            GroupHeader(
                                if (kind.checkable) "$name  ·  ${rows.count { it.done }}/${rows.size}" else name,
                                open = !folded,
                                onToggle = { val k = "${kind.name}:$name"; collapsed = if (k in collapsed) collapsed - k else collapsed + k },
                            )
                        }
                        if (!folded) items(rows, key = { "e:${it.id}" }) { entry ->
                            if (ahead(entry)) SpoilerRow { Spoilers.reveal(entry.id) } else EntryRow(entry, kind.checkable, showRegion = kind != Kind.REFERENCE && region == null, onOpen = { onOpen(entry.id) }, onToggle = { ticked ->
                                // Ticks belong to a playthrough, so the first tick asks for one to be set up.
                                if (playthrough == 0L) needPlaythrough() else scope.launch { app.repo.setEntryDone(playthrough, entry.id, ticked) }
                            })
                        }
                    }
                    if (shown.isEmpty()) item(key = "none") {
                        Text("Nothing matches \"$query\".", modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (adding) AddEntryDialog(
        kind, region, category,
        onDismiss = { adding = false },
        onAdd = { draft ->
            scope.launch {
                if (app.repo.addDrafts(kind, listOf(draft), Source.USER) == 0) app.generator.message.value = "\"${draft.title}\" is already listed."
            }
            adding = false
        },
    )
}

/**
 * One region's lists. The player arrives on the type they picked and can switch to any other type that has something in the
 * region (the story is always offered), so they don't have to go back to the map to change type.
 */
@Composable
fun RegionListScreen(app: GuideApp, region: String, initial: Kind, onOpen: (Long) -> Unit, onOpenSettings: () -> Unit, onBack: () -> Unit) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val placed by remember(settings.activePlaythrough) { app.repo.placed(settings.activePlaythrough) }.collectAsStateWithLifecycle(null)
    val here = placed?.filter { it.region == region }?.map { it.kind }?.toSet() ?: return
    val kinds = Kind.LAYERED.filter { it == Kind.STORY || it == initial || it in here }
    EntryListScreen(app, kinds, region, region, Modifier, onOpen, onOpenSettings, onBack, initial)
}

@Composable
private fun ChipRow(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { name -> FilterChip(selected = selected == name, onClick = { onSelect(name) }, label = { Text(name) }) }
    }
}

@Composable
private fun JobRow(job: Progress, onStop: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(12.dp))
        Text(job.status, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        TextButton(onClick = onStop) { Text("Stop") }
    }
}

@Composable
private fun EmptyList(kind: Kind, region: String?, category: String?, hasKey: Boolean, onAdd: () -> Unit, onGenerate: () -> Unit) {
    val what = when (kind) {
        Kind.STORY -> "walkthrough steps"
        Kind.REFERENCE -> category?.lowercase() ?: "reference pages"
        else -> kind.label.lowercase()
    } + if (region != null) " in $region" else ""
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyState(
            icon = kindIcon(kind),
            title = "Nothing listed yet",
            body = "The built-in guide has no $what yet. Add your own as you find them, and they are tracked like the rest.",
            modifier = Modifier.weight(1f, fill = false).fillMaxWidth().height(300.dp),
        )
        Button(onClick = onAdd) {
            AppIcon(R.drawable.ic_add, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add my own")
        }
        if (hasKey) TextButton(onClick = onGenerate) { Text("Look for some with AI") }
    }
}

/** A new entry typed by the player: a quest they found, a treasure, a note to self. */
@Composable
private fun AddEntryDialog(kind: Kind, region: String?, fixedCategory: String?, onDismiss: () -> Unit, onAdd: (Draft) -> Unit) {
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(fixedCategory ?: "") }
    var summary by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ADD TO ${kind.label.uppercase()}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (fixedCategory == null) OutlinedTextField(
                    category, { category = it },
                    label = { Text(if (kind == Kind.STORY) "Chapter or strand" else "Type") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(summary, { summary = it }, label = { Text("Where it is or what it involves") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Text(
                    if (region != null) "Saved under $region. You can write the full notes on its page." else "You can write the full notes on its page.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = { onAdd(Draft(category.ifBlank { "My notes" }, title, summary, region ?: "")) }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** A group heading that folds its rows away when tapped. */
@Composable
private fun GroupHeader(text: String, open: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Collapse" else "Expand", onClick = onToggle).padding(end = 20.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        GroupLabel(text, Modifier.weight(1f))
        Icon(
            painterResource(R.drawable.ic_chevron), null,
            Modifier.padding(bottom = 8.dp).size(18.dp).rotate(if (open) 90f else 0f),
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}

/** A ticked row, slimmed to one line so what is left to do stands out. */
@Composable
private fun DoneRow(entry: Entry, onOpen: () -> Unit, onToggle: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(40.dp).clickable(onClick = onOpen).padding(start = 8.dp, end = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = true, onCheckedChange = onToggle, modifier = Modifier.scale(0.85f))
        Text(
            entry.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textDecoration = TextDecoration.LineThrough,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun EntryRow(entry: Entry, checkable: Boolean, showRegion: Boolean, onOpen: () -> Unit, onToggle: (Boolean) -> Unit) {
    if (checkable && entry.done) return DoneRow(entry, onOpen, onToggle)
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = if (checkable) 8.dp else 24.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (checkable) Checkbox(checked = entry.done, onCheckedChange = onToggle)
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(
                entry.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (entry.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (entry.done) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (showRegion && entry.region.isNotBlank()) {
                Text(entry.region.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
            }
            if (entry.summary.isNotBlank()) {
                Text(entry.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        // A chevron marks rows that have a full write-up behind them.
        if (entry.body.isNotBlank()) AppIcon(R.drawable.ic_chevron, "Has a write-up", Modifier.padding(start = 8.dp).size(18.dp))
    }
}
