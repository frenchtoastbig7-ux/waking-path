package com.sovereignedge.wakingpath.data

import org.json.JSONObject

/**
 * The map of the game's fake internet: every site, FTP server, file and program the player can reach, and which one
 * leads to which. It replaces the world map of the other guides, because Project DeepWeb has no world, only addresses.
 *
 * Nodes are keyed by [Node.id] (a short slug); a node's guide page, if it has one, is the entry with the same title.
 * An edge `from -> to` means "something on `from` gives you `to`" (a link, an address in a file, a password).
 */
class WebGraph(val nodes: List<Node>, val edges: List<Edge>) {

    enum class Type(val label: String) {
        SITE("Site"), FTP("FTP server"), FILE("File"), PROGRAM("Program"), CHAT("Chat"), PUZZLE("Puzzle");

        companion object {
            fun of(name: String) = entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SITE
        }
    }

    /**
     * One place on the network. [layer] is the depth the game puts it at ("Entry", "Level C", ...), [address] the
     * address the player types or follows, and [warning] a content warning shown before the page opens.
     */
    data class Node(
        val id: String,
        val title: String,
        val type: Type,
        val layer: String,
        val address: String,
        val summary: String,
        val main: Boolean,
        val warning: String,
        val dead: Boolean,
    )

    data class Edge(val from: String, val to: String, val via: String)

    private val byId = nodes.associateBy { it.id }

    fun node(id: String) = byId[id]

    fun children(id: String) = edges.filter { it.from == id }.mapNotNull { byId[it.to] }

    fun parents(id: String) = edges.filter { it.to == id }.mapNotNull { byId[it.from] }

    /** The layers in the order the game goes deeper; nodes keep that order inside the layout. */
    val layers: List<String> get() = nodes.map { it.layer }.distinct()

    /**
     * Where each node sits, as fractions of the drawing (x across, y down).
     *
     * Rows read top to bottom like going deeper. A node's row is the longest chain of links that leads to it, not the
     * shortest: a password shown on the first page but only usable in Level A belongs with Level A. Main-path nodes
     * count only main-path links, so a side trip never stretches the main path. Chains start at the first node and at
     * every node nothing in this graph leads to (in a one-level view, where that level is entered); a node with no
     * links at all goes on the last row.
     *
     * Columns: the main path runs down the middle; side places sit left or right of it, on the side of the parent
     * they hang from, nearest the middle first.
     */
    fun layout(): Map<String, Pair<Float, Float>> {
        if (nodes.isEmpty()) return emptyMap()
        val incoming = edges.map { it.to }.toSet()
        val outgoing = edges.map { it.from }.toSet()
        val roots = nodes.filter { it.id == nodes.first().id || (it.id !in incoming && it.id in outgoing) }.map { it.id }.toSet()
        val depth = HashMap<String, Int>()
        roots.forEach { depth[it] = 0 }
        repeat(nodes.size) {
            var moved = false
            for (edge in edges) {
                if (edge.to in roots) continue
                val from = depth[edge.from] ?: continue
                val target = byId[edge.to] ?: continue
                // A main node's row follows the main path only.
                if (target.main && byId[edge.from]?.main == false) continue
                if (from + 1 > (depth[edge.to] ?: -1) && from + 1 <= nodes.size) { depth[edge.to] = from + 1; moved = true }
            }
            if (!moved) return@repeat
        }
        // A main node reached only through side places still needs a row.
        repeat(nodes.size) {
            for (edge in edges) {
                val from = depth[edge.from] ?: continue
                if (edge.to !in depth) depth[edge.to] = from + 1
            }
        }
        val deepest = depth.values.maxOrNull() ?: 0
        nodes.forEach { if (it.id !in depth) depth[it.id] = deepest + 1 }

        // Columns as whole slots: 0 is the middle, negative left, positive right.
        val slot = HashMap<String, Int>()
        val rows = nodes.groupBy { depth.getValue(it.id) }.toSortedMap()
        for ((_, row) in rows) {
            fun parentSlot(id: String) = parents(id).mapNotNull { slot[it.id] }.takeIf { it.isNotEmpty() }?.average()
            val main = row.filter { it.main }
            main.forEachIndexed { i, n -> slot[n.id] = if (i == 0) 0 else if (i % 2 == 1) -(i + 1) / 2 else i / 2 }
            val used = slot.filterKeys { k -> row.any { it.id == k } }.values.toMutableSet()
            val side = row.filter { !it.main }.sortedBy { kotlin.math.abs(parentSlot(it.id) ?: 0.0) }
            for (n in side) {
                val want = parentSlot(n.id) ?: 1.0
                val right = want >= 0
                var s = if (right) 1 else -1
                // Start next to the parent's column, never in the middle, then move outward to a free slot.
                val start = want.toInt().let { if (right) maxOf(it, 1) else minOf(it, -1) }
                s = start
                while (s in used) s += if (right) 1 else -1
                slot[n.id] = s
                used += s
            }
        }
        val min = slot.values.minOrNull() ?: 0
        val max = slot.values.maxOrNull() ?: 0
        val span = (max - min + 2).toFloat()
        val rowIndex = rows.keys.withIndex().associate { (i, d) -> d to i }
        val rowCount = rows.size.toFloat()
        return nodes.associate { n ->
            n.id to ((slot.getValue(n.id) - min + 1) / span to (rowIndex.getValue(depth.getValue(n.id)) + 0.5f) / rowCount)
        }
    }

    /** How many columns [layout] uses: the drawing's width in node slots. */
    fun columns(): Int = layout().values.map { it.first }.distinct().size.coerceAtLeast(1)

    companion object {
        val EMPTY = WebGraph(emptyList(), emptyList())

        /** Reads the pack's `graph` object. Edges to unknown nodes are dropped so one typo cannot break the map. */
        fun parse(root: JSONObject?): WebGraph {
            if (root == null) return EMPTY
            val nodesJson = root.optJSONArray("nodes")
            val nodes = (0 until (nodesJson?.length() ?: 0)).mapNotNull { i ->
                val n = nodesJson!!.optJSONObject(i) ?: return@mapNotNull null
                val id = n.optString("id").trim()
                if (id.isEmpty()) return@mapNotNull null
                Node(
                    id = id,
                    title = n.optString("title", id),
                    type = Type.of(n.optString("type")),
                    layer = n.optString("layer"),
                    address = n.optString("address"),
                    summary = n.optString("summary"),
                    main = n.optBoolean("main", false),
                    warning = n.optString("warning"),
                    dead = n.optBoolean("dead", false),
                )
            }.distinctBy { it.id }
            val ids = nodes.map { it.id }.toSet()
            val edgesJson = root.optJSONArray("edges")
            val edges = (0 until (edgesJson?.length() ?: 0)).mapNotNull { i ->
                val e = edgesJson!!.optJSONObject(i) ?: return@mapNotNull null
                val from = e.optString("from"); val to = e.optString("to")
                if (from !in ids || to !in ids || from == to) null else Edge(from, to, e.optString("via"))
            }
            return WebGraph(nodes, edges)
        }
    }
}
