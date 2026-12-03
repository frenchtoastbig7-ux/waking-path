package com.sovereignedge.wakingpath.data

/**
 * Where a playthrough stands and what the app should put in front of the player, worked out from what they have
 * ticked off. Nothing here is stored: it is recomputed whenever the lists change.
 */
data class Standing(
    /** The first walkthrough step not yet done, in play order; null once the story is finished. */
    val next: Entry?,
    /** The step most recently ticked off. */
    val last: Entry?,
    /** The chapter of [next] and how far through it the player is. */
    val chapter: String,
    val chapterDone: Int,
    val chapterTotal: Int,
    val storyDone: Int,
    val storyTotal: Int,
    /** The level the player is taken to be in: the next step's, else the last finished one's, else none. */
    val region: String,
    /** Things worth doing while in [region], fewer or more depending on how the player wants to play. */
    val nearby: List<Entry>,
    /**
     * Unfinished things that are lost for good once a main quest still open in this act, or one of the next few, is
     * done, soonest first, each with
     * the quest that locks it.
     */
    val warnings: List<Pair<Entry, Entry>> = emptyList(),
)

object Companion {
    /** Kinds offered as nearby suggestions, in the order they are dealt out. */
    private val NEARBY = listOf(Kind.PUZZLE, Kind.SITE, Kind.FTP, Kind.FILE)

    /** How many main quests ahead a lockout is warned about. */
    const val WARN_AHEAD = 3

    /** [placed] is every non-reference entry with its done state for the playthrough, missions in play order. */
    fun standing(placed: List<Entry>, setup: Setup): Standing {
        // Expansion quests the player left out of this run are not part of the story.
        val missions = placed.filter { it.kind == Kind.STORY && setup.inStory(it.category) }
        val next = missions.firstOrNull { !it.done }
        val last = missions.filter { it.done }.maxByOrNull { it.doneAt }
        val chapter = next?.category ?: last?.category.orEmpty()
        val inChapter = missions.filter { it.category == chapter }
        val region = next?.region?.ifBlank { null } ?: last?.region.orEmpty()

        // Deal one of each kind in turn so the list is a mix, not eight collectibles.
        // Only groups the player made a goal of this run are suggested.
        val pools = NEARBY.filter { setup.goal(it) }.map { kind -> 
            // Optional places come before story-path ones: the walkthrough already points at those.
            placed.filter { it.kind == kind && !it.done && it.region == region && region.isNotEmpty() }
                .sortedBy { it.category == "Story path" }.toMutableList()
        }
        val nearby = mutableListOf<Entry>()
        val limit = setup.nearby
        while (nearby.size < limit && pools.any { it.isNotEmpty() }) {
            for (pool in pools) if (pool.isNotEmpty() && nearby.size < limit) nearby += pool.removeAt(0)
        }
        // Everything left in the current level counts as ahead, as well as the next few steps beyond it.
        val open = missions.filter { !it.done }
        val ahead = (open.take(WARN_AHEAD) + open.filter { it.category == next?.category }).distinct()
        val warnings = placed.filter { it.kind != Kind.STORY && !it.done && it.locksAfter.isNotBlank() && setup.goal(it.kind) }
            .mapNotNull { entry -> ahead.firstOrNull { it.title.equals(entry.locksAfter, ignoreCase = true) }?.let { entry to it } }
            .sortedBy { (_, quest) -> ahead.indexOf(quest) }
        return Standing(next, last, chapter, inChapter.count { it.done }, inChapter.size, missions.count { it.done }, missions.size, region, nearby, warnings)
    }
}
