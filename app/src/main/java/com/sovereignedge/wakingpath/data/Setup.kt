package com.sovereignedge.wakingpath.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * The choices made when a playthrough is set up. They steer what the app puts in front of the player: which groups
 * count as goals, how much help a puzzle shows at first, how many side places the Now tab suggests, whether steps
 * open one at a time, and whether the path ahead stays hidden.
 */
data class Setup(
    /** Ways of playing this run, by [Style.id]; any number of them. */
    val styles: List<String> = emptyList(),
    /** The groups the player cares about this run, as [Kind] names. The walkthrough is always tracked. */
    val goals: Set<String> = Kind.LAYERED.map { it.name }.toSet(),
    /** Which ending they are going for: one of [ENDINGS] by id, or "" for undecided. */
    val ending: String = "",
    /** How much a puzzle page shows before a tap: one of [HELP] by id. */
    val help: String = "nudge",
    /** Anything else about this run, in the player's own words. */
    val notes: String = "",
    /** True to open steps one at a time; false for players who only want the summary. */
    val stepByStep: Boolean = true,
    /** How many side places the Now tab suggests: 0 turns suggestions off. */
    val nearby: Int = 4,
    /** Keep the names and summaries of steps beyond the next one hidden. */
    val hideAhead: Boolean = true,
) {
    fun goal(kind: Kind) = kind == Kind.STORY || kind.name in goals

    /** Every walkthrough step counts in this game: there are no expansions to switch off. */
    @Suppress("UNUSED_PARAMETER")
    fun inStory(category: String) = true

    /** The play styles as one line, e.g. "First run + Every achievement". Shown under the playthrough's name. */
    fun styleLine(): String = styles.mapNotNull { id -> Style.all.firstOrNull { it.id == id }?.label }.joinToString(" + ")

    /** The run's aims as one line, for the playthrough list and for an assistant the question is handed to. */
    fun buildLine(): String = listOfNotNull(
        ENDINGS.firstOrNull { it.first == ending && ending.isNotEmpty() }?.second?.let { "going for $it" },
        HELP.firstOrNull { it.first == help }?.second?.let { "puzzles open at: $it" },
        notes.trim().takeIf { it.isNotEmpty() },
    ).joinToString("  ·  ")

    fun toJson(): String = JSONObject()
        .put("styles", JSONArray(styles)).put("goals", JSONArray(goals.toList()))
        .put("ending", ending).put("help", help).put("notes", notes)
        .put("stepByStep", stepByStep).put("nearby", nearby).put("hideAhead", hideAhead).toString()

    companion object {
        val ENDINGS = listOf(
            "" to "Undecided", "void" to "Into the Void", "escape" to "Escape", "sisyphean" to "Sisyphean Labour",
        )
        val HELP = listOf("nudge" to "a nudge", "hint" to "a hint", "answer" to "the answer")
        val NEARBY_CHOICES = listOf(0 to "Off", 2 to "A couple", 4 to "A few", 8 to "Lots")

        /** One line on what an ending asks of the run. */
        fun endingTip(ending: String) = when (ending) {
            "void" -> "The plain ending: reach the last site without the pills. Nothing earlier needs doing."
            "escape", "sisyphean" -> "Both need the pills from the MIND site: start that in Chapter I and finish it in Chapter III. The choice itself comes at the very end."
            else -> ""
        }

        private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { getString(it) }

        fun parse(json: String): Setup {
            if (json.isBlank()) return Setup()
            return runCatching {
                val o = JSONObject(json)
                Setup(
                    styles = o.optJSONArray("styles").strings(),
                    goals = o.optJSONArray("goals").strings().toSet(),
                    ending = o.optString("ending"),
                    help = o.optString("help", "nudge"),
                    notes = o.optString("notes"),
                    stepByStep = o.optBoolean("stepByStep", true),
                    nearby = o.optInt("nearby", 4),
                    hideAhead = o.optBoolean("hideAhead", true),
                )
            }.getOrDefault(Setup())
        }
    }
}

/** A way of playing, and what choosing it sets up by default. The player can change every default afterwards. */
data class Style(val id: String, val label: String, val effect: String, val goals: List<Kind>, val nearby: Int) {
    companion object {
        val all = listOf(
            Style("first", "First run", "Follow the main path with the next step hidden until you ask; a couple of side suggestions.", listOf(Kind.STORY, Kind.PUZZLE), 2),
            Style("explore", "Explorer", "Every site, server and file worth opening, with suggestions for whatever is near where you are.", listOf(Kind.STORY) + Kind.NETWORK, 8),
            Style("complete", "Every achievement", "Side paths, secrets and all three endings.", Kind.LAYERED, 8),
            Style("speed", "Quick replay", "Just the main path, addresses and codes up front.", listOf(Kind.STORY), 0),
        )

        /** The goals a set of styles implies: everything any of them cares about. With none chosen, everything. */
        fun goalsFor(ids: List<String>): Set<String> =
            all.filter { it.id in ids }.flatMap { it.goals }.map { it.name }.toSet().ifEmpty { Kind.LAYERED.map { it.name }.toSet() }

        /** The most generous suggestion count among the chosen styles; a few when none is chosen. */
        fun nearbyFor(ids: List<String>): Int = all.filter { it.id in ids }.maxOfOrNull { it.nearby } ?: 4
    }
}
