package com.sovereignedge.wakingpath.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import com.sovereignedge.wakingpath.ui.common.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import com.sovereignedge.wakingpath.ui.common.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.compositeOver
import com.sovereignedge.wakingpath.ui.Wallpaper
import com.sovereignedge.wakingpath.ui.Desktop
import com.sovereignedge.wakingpath.ui.common.AddressBox
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sovereignedge.wakingpath.GuideApp
import com.sovereignedge.wakingpath.R
import com.sovereignedge.wakingpath.data.Companion
import com.sovereignedge.wakingpath.data.Entry
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Layers
import com.sovereignedge.wakingpath.data.Setup
import com.sovereignedge.wakingpath.data.WebGraph
import com.sovereignedge.wakingpath.ui.LocalNeedPlaythrough
import com.sovereignedge.wakingpath.ui.common.AppIcon
import com.sovereignedge.wakingpath.ui.common.AppIconButton
import com.sovereignedge.wakingpath.ui.common.Pill
import kotlinx.coroutines.launch

/** Size of one node box and the gaps between rows and columns, in dp at zoom 1. */
private const val NODE_W = 132f
private const val NODE_H = 44f
private const val COL_GAP = 28f
private const val ROW_GAP = 56f

/**
 * The home screen: the game's fake internet as a map. Each box is a site, server, file or program; a line means one
 * gives you the other. Places the player has found light up; with "hide the path ahead" on, only what they have
 * found and what it directly leads to are named, so the map grows as they play instead of spoiling the route.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    app: GuideApp,
    modifier: Modifier,
    onOpenList: (Kind, String) -> Unit,
    onOpenEntry: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNow: () -> Unit,
    onNewPlaythrough: () -> Unit,
    onOpenAi: () -> Unit,
) {
    val settings by app.settings.state.collectAsStateWithLifecycle()
    val playthrough = settings.activePlaythrough
    val playthroughs by remember { app.repo.playthroughs() }.collectAsStateWithLifecycle(emptyList())
    val active = playthroughs.firstOrNull { it.id == playthrough }
    val placed by remember(playthrough) { app.repo.placed(playthrough) }.collectAsStateWithLifecycle(emptyList())
    val needPlaythrough = LocalNeedPlaythrough.current
    val scope = rememberCoroutineScope()
    val setup = active?.setup ?: Setup()

    // The map opens on the level the player is in; "" shows everything. null until the first choice is made.
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var openNode by rememberSaveable { mutableStateOf<String?>(null) }

    val standing = remember(placed, active) { Companion.standing(placed, setup) }
    val fullGraph = app.graph
    val layer = picked ?: standing.region.takeIf { r -> active != null && fullGraph.nodes.any { it.layer == r } }.orEmpty()
    val graph = remember(fullGraph, layer) {
        if (layer.isEmpty()) fullGraph else {
            val keep = fullGraph.nodes.filter { it.layer == layer }
            WebGraph(keep, fullGraph.edges.filter { e -> keep.any { it.id == e.from } && keep.any { it.id == e.to } })
        }
    }
    // A node's page is the entry with the same title (any kind but Reference). Where a walkthrough step shares a
    // site's name, the site's own page wins: later entries overwrite earlier ones, so steps go first.
    val pages = remember(placed) { placed.sortedByDescending { it.kind == Kind.STORY }.associateBy { it.title.lowercase() } }
    fun pageOf(node: WebGraph.Node): Entry? = pages[node.title.lowercase()]
    // Worked out on the whole network, so a level view knows what earlier levels already opened up.
    val found = remember(fullGraph, placed) { fullGraph.nodes.filter { pageOf(it)?.done == true }.map { it.id }.toSet() }
    val known = remember(fullGraph, found, setup.hideAhead, active, standing.region) {
        if (!setup.hideAhead || active == null) fullGraph.nodes.map { it.id }.toSet()
        else {
            // The start, everything found and one link beyond it, plus what the walkthrough has already taken the player
            // through: every earlier level, and the main path of the level they are in.
            val start = fullGraph.nodes.firstOrNull()?.id
            val here = Layers.ALL.indexOf(standing.region)
            val passed = fullGraph.nodes.filter { n ->
                val at = Layers.ALL.indexOf(n.layer)
                here >= 0 && at >= 0 && (at < here || (at == here && n.main))
            }.map { it.id }
            (found + listOfNotNull(start) + passed + fullGraph.edges.filter { it.from in found }.map { it.to }).toSet()
        }
    }

    Box(modifier.fillMaxSize()) {
        // The desktop: the network sits on the wallpaper AppRoot draws under the tabs; everything else is a window over it.
        if (graph.nodes.isEmpty()) {
            Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No map yet", style = MaterialTheme.typography.titleMedium)
                Text("The built-in guide has no network map in this build.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            NetworkCanvas(graph, found, known, standing.next?.title, Modifier.fillMaxSize()) { openNode = it.id }
        }

        // ---------- Top: where you are ----------
        Column(Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = Desktop.Window.copy(alpha = 0.92f),
                    contentColor = Desktop.Ink,
                    border = BorderStroke(1.dp, Desktop.WindowEdge),
                    modifier = Modifier.weight(1f, fill = false),
                ) {
                    val next = standing.next
                    Column(Modifier.clickable { if (active == null) onNewPlaythrough() else onOpenNow() }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Text(
                            active?.name ?: "Waking Path",
                            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // A terminal prompt: yellow for who is asking, white for the answer.
                        Text(
                            buildAnnotatedString {
                                withStyle(SpanStyle(color = Desktop.Prompt)) { append("you> ") }
                                append(
                                    when {
                                        active == null -> "tap to start"
                                        next != null -> "next \u2192 ${next.title}"
                                        else -> "main path complete"
                                    },
                                )
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Surface(shape = MaterialTheme.shapes.medium, color = Desktop.Window.copy(alpha = 0.92f), contentColor = Desktop.Ink, border = BorderStroke(1.dp, Desktop.WindowEdge)) {
                    AppIconButton(R.drawable.ic_settings, "Settings", onClick = onOpenSettings)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LayerChip("Everything", layer.isEmpty()) { picked = "" }
                Layers.ALL.filter { l -> fullGraph.nodes.any { it.layer == l } }.forEach { l ->
                    LayerChip(l, layer == l) { picked = if (layer == l) "" else l }
                }
            }
        }

        ExtendedFloatingActionButton(
            onClick = onOpenAi,
            icon = { AppIcon(R.drawable.ic_sparkle, null, Modifier.size(20.dp)) },
            text = { Text("AI") },
            containerColor = Desktop.Window,
            contentColor = Desktop.Ink,
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }

    val node = openNode?.let { id -> fullGraph.node(id) }
    if (node != null) {
        val page = pageOf(node)
        val isKnown = node.id in known
        ModalBottomSheet(onDismissRequest = { openNode = null }) {
            NodeSheet(
                node, page, isKnown, fullGraph,
                onOpenPage = { page?.let { openNode = null; onOpenEntry(it.id) } },
                onToggleFound = {
                    if (page != null) {
                        if (playthrough == 0L) needPlaythrough() else scope.launch { app.repo.setEntryDone(playthrough, page.id, !page.done) }
                    }
                },
                onOpenLayer = { openNode = null; onOpenList(Kind.SITE, node.layer) },
            )
        }
    }
}

@Composable
private fun NodeSheet(
    node: WebGraph.Node,
    page: Entry?,
    known: Boolean,
    graph: WebGraph,
    onOpenPage: () -> Unit,
    onToggleFound: () -> Unit,
    onOpenLayer: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(node.type.label.uppercase(), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
            if (node.layer.isNotEmpty()) Pill(node.layer.uppercase(), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
            if (node.main) Pill("MAIN PATH", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(10.dp))
        if (!known) {
            Text("Not found yet", style = MaterialTheme.typography.titleLarge)
            Text(
                "This place is further along than you are. Its name stays hidden while \"hide the path ahead\" is on (playthrough setup).",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Text(node.title, style = MaterialTheme.typography.titleLarge)
        if (node.address.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            AddressBox(node.address)
        }
        if (node.warning.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("Content warning: ${node.warning}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (node.dead) {
            Spacer(Modifier.height(8.dp))
            Text("This address doesn't load in the game. Nothing to find here.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (node.summary.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(node.summary, style = MaterialTheme.typography.bodyMedium)
        }
        val from = graph.edges.filter { it.to == node.id }.mapNotNull { e -> graph.node(e.from)?.let { it to e.via } }
        if (from.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Reached from", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            from.forEach { (n, via) -> Text("• ${n.title}" + if (via.isNotBlank()) " ($via)" else "", style = MaterialTheme.typography.bodySmall) }
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (page != null) {
                Button(onClick = onOpenPage) { Text("Open page") }
                OutlinedButton(onClick = onToggleFound) { Text(if (page.done) "Mark not found" else "Mark found") }
            } else if (node.layer.isNotEmpty()) {
                OutlinedButton(onClick = onOpenLayer) { Text("More in ${node.layer}") }
            }
        }
    }
}

/**
 * Draws the graph with pinch-zoom and drag. Rows go deeper down the screen; the main path is drawn solid and bright,
 * side branches dashed. [found] nodes are lit; nodes not in [known] are drawn as anonymous dots.
 */
@Composable
private fun NetworkCanvas(
    graph: WebGraph,
    found: Set<String>,
    known: Set<String>,
    nextTitle: String?,
    modifier: Modifier,
    onTap: (WebGraph.Node) -> Unit,
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val colors = MaterialTheme.colorScheme
    val layout = remember(graph) { graph.layout() }
    // The drawing's size at zoom 1: wide enough for the busiest row, tall enough for every row.
    val rows = remember(layout) { layout.values.map { it.second }.distinct().size.coerceAtLeast(1) }
    val widest = remember(layout) { layout.values.map { it.first }.distinct().size.coerceAtLeast(1) }
    val world = with(density) { Size(((widest + 1) * (NODE_W + COL_GAP)).dp.toPx(), (rows * (NODE_H + ROW_GAP) + 160).dp.toPx()) }
    val box = with(density) { Size(NODE_W.dp.toPx(), NODE_H.dp.toPx()) }
    val topInset = 0f
    val header = with(density) { 150.dp.toPx() }

    var zoom by remember(graph) { mutableFloatStateOf(1f) }
    var pan by remember(graph) { mutableStateOf(Offset.Zero) }
    var first by remember(graph) { mutableStateOf(true) }

    fun rectOf(id: String, canvas: Size): Rect? {
        val (fx, fy) = layout[id] ?: return null
        val centre = Offset(fx * world.width, topInset + fy * (world.height - topInset))
        val origin = Offset(canvas.width / 2f, 0f) - Offset(world.width / 2f, 0f)
        val c = (origin + centre) * zoom + pan
        return Rect(c - Offset(box.width * zoom / 2, box.height * zoom / 2), Size(box.width * zoom, box.height * zoom))
    }

    Canvas(
        modifier
            // The drawing has no per-place controls for a screen reader; say where the same places can be opened.
            .semantics { contentDescription = "Network map, a drawing of ${graph.nodes.size} places. The same places are listed under Explore." }
            .pointerInput(graph) {
                detectTransformGestures { centroid, delta, factor, _ ->
                    val next = (zoom * factor).coerceIn(0.25f, 3f)
                    // Zoom about the fingers, then move by the drag.
                    pan = centroid - (centroid - pan) * (next / zoom) + delta
                    zoom = next
                }
            }
            .pointerInput(graph, layout) {
                detectTapGestures { tap ->
                    val canvas = Size(size.width.toFloat(), size.height.toFloat())
                    graph.nodes.firstOrNull { n -> rectOf(n.id, canvas)?.inflate(8f)?.contains(tap) == true }?.let(onTap)
                }
            },
    ) {
        if (first) {
            // Start readable rather than whole: labels legible, the start node centred just under the header.
            zoom = 0.8f
            // The top row's middle node: the first page, or where this level is entered.
            val top = graph.nodes.minWithOrNull(compareBy<WebGraph.Node>({ layout[it.id]?.second ?: 1f }, { kotlin.math.abs((layout[it.id]?.first ?: 0f) - 0.5f) }))
            val startRect = top?.let { rectOf(it.id, size) }
            pan = if (startRect == null) Offset.Zero else Offset(size.width / 2f - startRect.center.x, header - startRect.top)
            first = false
        }
        // Drawn on the wallpaper, so lines and labels use the desktop's own colours rather than the theme's.
        val ink = Desktop.Ink
        val dim = Color.White.copy(alpha = 0.38f)
        // Edges first, so boxes sit on top of them.
        graph.edges.forEach { e ->
            val a = rectOf(e.from, size) ?: return@forEach
            val b = rectOf(e.to, size) ?: return@forEach
            val main = graph.node(e.from)?.main == true && graph.node(e.to)?.main == true
            val lit = e.from in found
            val color = when {
                lit && main -> colors.primary
                lit -> colors.primary.copy(alpha = 0.6f)
                main -> Color.White.copy(alpha = 0.7f)
                else -> dim
            }
            val stroke = Stroke(
                width = (if (main) 2.5f else 1.5f) * density.density * zoom.coerceAtLeast(0.6f),
                pathEffect = if (main) null else PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
            )
            val from = Offset(a.center.x, a.bottom)
            val to = Offset(b.center.x, b.top)
            // A link that skips rows bows out to the side, so it runs past the boxes in between instead of through them.
            val skips = (b.top - a.bottom) > box.height * zoom * 2.5f
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(from.x, from.y)
                if (skips) {
                    val side = if (to.x >= from.x) 1f else -1f
                    val bow = (box.width * 0.75f) * zoom * side
                    cubicTo(from.x + bow, from.y + (to.y - from.y) * 0.2f, to.x + bow, to.y - (to.y - from.y) * 0.2f, to.x, to.y)
                } else lineTo(to.x, to.y)
            }
            drawPath(path, color, style = stroke)
        }
        graph.nodes.forEach { n ->
            val r = rectOf(n.id, size) ?: return@forEach
            if (r.right < 0 || r.left > size.width || r.bottom < 0 || r.top > size.height) return@forEach
            val isFound = n.id in found
            val isKnown = n.id in known
            val isNext = nextTitle != null && n.title.equals(nextTitle, ignoreCase = true)
            if (!isKnown) {
                drawCircle(dim, radius = 5f * density.density * zoom, center = r.center)
                return@forEach
            }
            // Each place is a small rounded window: an opaque dark-red body with a thin edge, and a short coloured
            // line along one side the way the desktop's programs mark themselves. Green along the bottom for found,
            // teal for the next step, bright red along the top for a content warning.
            val line = 2.5f * density.density * zoom.coerceAtLeast(0.6f)
            val corner = 8f * density.density * zoom
            val radius = CornerRadius(corner)
            drawRoundRect(if (isFound) Desktop.WindowLit else Desktop.Window, r.topLeft, r.size, radius)
            drawRoundRect(
                when {
                    isNext -> Desktop.Prompt
                    n.dead -> dim.copy(alpha = 0.18f)
                    n.main -> Color.White.copy(alpha = 0.5f)
                    else -> Desktop.WindowEdge
                },
                r.topLeft, r.size, radius, style = Stroke(width = (if (isNext) 2f else 1f) * density.density),
            )
            val inset = corner * 1.1f
            if (isFound || isNext) drawRoundRect(if (isNext && !isFound) Desktop.Prompt else colors.primary, Offset(r.left + inset, r.bottom - line * 1.6f), Size(r.width - inset * 2, line), CornerRadius(line / 2))
            if (n.warning.isNotEmpty()) drawRoundRect(colors.error, Offset(r.left + inset, r.top + line * 0.6f), Size(r.width - inset * 2, line), CornerRadius(line / 2))
            if (zoom > 0.3f) {
                val label = measurer.measure(
                    AnnotatedString(n.title),
                    style = TextStyle(
                        fontSize = (11.5f * zoom).coerceAtLeast(7f).sp,
                        color = if (n.dead) dim else if (isFound) Color(0xFFB4F7C6) else ink,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    constraints = Constraints(maxWidth = (r.width - 20 * density.density * zoom).toInt().coerceAtLeast(1)),
                )
                drawText(label, topLeft = Offset(r.left + 10 * density.density * zoom, r.center.y - label.size.height / 2f))
            }
        }
    }
}


/** A level button on the desktop: a rounded dark-red tab, lit when chosen. */
@Composable
private fun LayerChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = if (selected) Color(0xFF3A0E14) else Desktop.Window.copy(alpha = 0.88f),
        contentColor = if (selected) Color.White else Desktop.InkDim,
        border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.8f) else Desktop.WindowEdge),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.2.sp), modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
    }
}
