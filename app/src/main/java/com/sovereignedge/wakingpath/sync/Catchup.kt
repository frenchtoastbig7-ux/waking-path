package com.sovereignedge.wakingpath.sync

import com.sovereignedge.wakingpath.data.Entry
import com.sovereignedge.wakingpath.data.Kind
import org.json.JSONArray

/**
 * What an unlocked achievement proves about a playthrough. An achievement is far coarser than the game's own
 * progress: it can say "this mission is finished" (and so every story mission before it), or "these entries are
 * done", and most say nothing the guide tracks. The table ships in `assets/content/achievements.json`.
 */
data class AchievementRule(
    val name: String,
    /** Other spellings the store may show, such as an uncensored title. */
    val also: List<String>,
    val requirement: String,
    /** Title of the story mission this achievement proves finished, or empty. */
    val mission: String,
    /** Specific guide entries it proves done. */
    val entries: List<Pair<Kind, String>>,
) {
    val proves get() = mission.isNotEmpty() || entries.isNotEmpty()

    fun unlockedIn(have: Set<String>) = Catchup.key(name) in have || also.any { Catchup.key(it) in have }

    companion object {
        /** Rows that cannot be read are skipped, so one bad row never blocks a sync. */
        fun parse(json: String): List<AchievementRule> = runCatching {
            val array = JSONArray(json)
            (0 until array.length()).mapNotNull { index ->
                val row = array.optJSONObject(index) ?: return@mapNotNull null
                val name = row.optString("name").trim()
                if (name.isEmpty()) return@mapNotNull null
                val proves = row.optJSONObject("proves")
                val entries = proves?.optJSONArray("entries")?.let { list ->
                    (0 until list.length()).mapNotNull { i ->
                        val item = list.optJSONObject(i) ?: return@mapNotNull null
                        val kind = Kind.entries.firstOrNull { it.name == item.optString("kind") } ?: return@mapNotNull null
                        item.optString("title").trim().takeIf { it.isNotEmpty() }?.let { kind to it }
                    }
                }.orEmpty()
                val also = row.optJSONArray("also")?.let { list -> (0 until list.length()).map { list.optString(it) }.filter { it.isNotBlank() } }.orEmpty()
                AchievementRule(name, also, row.optString("requirement"), proves?.optString("mission").orEmpty().trim(), entries)
            }
        }.getOrDefault(emptyList())
    }
}

/** One thing a sync would tick, and the achievement that proves it. */
data class CatchupItem(val entry: Entry, val because: String)

object Catchup {
    /** Achievement names are compared without case, spacing or punctuation: stores differ on quotes and dashes. */
    fun key(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

    /** The main quests, in play order. */
    fun story(missions: List<Entry>): List<Entry> = missions.filter { it.kind == Kind.STORY }

    /**
     * Which storyline a main quest belongs to: the base game, or one of the expansions. Finishing an expansion quest
     * proves nothing about the base game's quests listed before it, so reach is counted per storyline.
     */
    fun line(entry: Entry): String = entry.category.takeIf { it == "Hearts of Stone" || it == "Blood and Wine" } ?: "base"

    /**
     * The entries not yet ticked that the [unlocked] achievements prove are done. [placed] is every entry with its
     * done state for the playthrough, in the app's order (missions in play order).
     */
    fun plan(unlocked: Collection<String>, rules: List<AchievementRule>, placed: List<Entry>): List<CatchupItem> {
        val have = unlocked.map(::key).toSet()
        val story = story(placed)
        val found = LinkedHashMap<Long, CatchupItem>()
        // The furthest quest proven in each storyline, so each earlier quest of that line is credited to the
        // achievement that reaches furthest.
        val reach = HashMap<String, Pair<Int, String>>()
        for (rule in rules) {
            if (!rule.unlockedIn(have) || rule.mission.isEmpty()) continue
            val index = story.indexOfFirst { it.title.equals(rule.mission, ignoreCase = true) }
            if (index < 0) continue
            val line = line(story[index])
            if (index > (reach[line]?.first ?: -1)) reach[line] = index to rule.name
        }
        for ((line, furthest) in reach) {
            for (i in 0..furthest.first) {
                val quest = story[i]
                if (line(quest) == line && !quest.done) found[quest.id] = CatchupItem(quest, furthest.second)
            }
        }
        for (rule in rules) {
            if (!rule.unlockedIn(have)) continue
            for ((kind, title) in rule.entries) {
                val entry = placed.firstOrNull { it.kind == kind && it.title.equals(title, ignoreCase = true) } ?: continue
                if (!entry.done) found.getOrPut(entry.id) { CatchupItem(entry, rule.name) }
            }
        }
        return found.values.toList()
    }
}
