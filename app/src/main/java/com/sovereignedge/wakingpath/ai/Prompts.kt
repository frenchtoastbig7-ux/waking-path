package com.sovereignedge.wakingpath.ai

import com.sovereignedge.wakingpath.data.Draft
import com.sovereignedge.wakingpath.data.Entry
import com.sovereignedge.wakingpath.data.Kind
import org.json.JSONArray

/** The fixed sections of the Reference tab. */
val REFERENCE_CATEGORIES = listOf("Tips", "Users", "Lore", "Endings", "Updates")

object Prompts {
    const val GAME = "Project DeepWeb: Eternal Nightmare"

    /** [playthrough] is the player's own setup and progress (see [playthroughBrief]); only the Ask tab passes it. */
    fun system(webSearch: Boolean, spoilerFree: Boolean, playthrough: String? = null): String = buildString {
        append("You write for Waking Path, an unofficial fan-made companion app for $GAME (NightCat Studios, 2026, PC), the sequel to Project DeepWeb, ")
        append("as of version 1.0.3. The game is a fake laptop (ReduxOS Professional) where the player browses invented .ettdi sites, FTP servers, chats and later cosmos:// shadow-web sites through a tutorial and Chapters I, II and III. Public guides for it are few, so say plainly when something is not known. ")
        append("The reader is a player with the game in front of them and this text on their phone.\n\n")
        append("Addresses, logins and codes must be exact, character for character; guides sometimes disagree, so say when they do. ")
        append("The game uses red rooms, suicide, self-harm and hate groups as story props: describe such places neutrally, only as far as the player needs to progress, and never repeat invented personal data of fictional victims. ")
        if (webSearch) {
            append("Search the web before you state addresses, passwords or puzzle answers, and prefer what several sources agree on. ")
        } else {
            append("Web search is switched off, so you are working from memory alone: say plainly which parts you are unsure of. ")
        }
        append("Never fill a gap with an invented address, password, code or step. A short accurate answer that says what could not be confirmed is worth more than a complete-looking one that sends the player to a dead address.\n\n")
        append("Write in your own words; do not copy passages from guides or wikis. Keep it practical and compact for a phone screen: short paragraphs, numbered steps for sequences, bullets for options.")
        if (spoilerFree) append("\n\nThe reader has spoiler-free mode on. Do not reveal plot twists or endings, and for puzzles give a hint before the answer unless the answer is asked for.")
        if (playthrough != null) {
            append("\n\nThis is the player's current playthrough. Fit your advice to how they want to play and the ending they are after, ")
            append("start from where they are now rather than from the beginning, and do not reveal what lies beyond the last walkthrough step they have completed.\n")
            append(playthrough)
        }
    }

    /**
     * A self-contained message for an assistant outside the app (the "AI" button): it knows nothing about this app,
     * so the game, the player's playthrough and the page they were on are all spelled out before the question.
     */
    fun handOff(question: String, playthrough: String?, entry: Entry?, spoilerFree: Boolean): String = buildString {
        append("I'm playing $GAME and want your help. Please check current guides rather than relying on memory where details matter, ")
        append("and tell me when you couldn't confirm something.")
        if (spoilerFree) append(" Don't spoil anything beyond the last step I've completed; hint before giving answers.")
        if (playthrough != null) append("\n\nMy playthrough:\n").append(playthrough.trimEnd())
        if (entry != null) {
            append("\n\nI'm looking at: ").append(entry.title).append(" (").append(entry.kind.label)
            if (entry.region.isNotBlank()) append(", ").append(entry.region)
            append(").")
            if (entry.summary.isNotBlank()) append(' ').append(entry.summary)
        }
        append("\n\n").append(question)
    }

    /** The playthrough as Claude sees it: the player's own words plus progress worked out from what they have ticked off. */
    fun playthroughBrief(playthrough: com.sovereignedge.wakingpath.data.Playthrough, missions: List<Entry>, collectibles: List<Entry>): String = buildString {
        append("- Name: ").append(playthrough.name).append('\n')
        if (playthrough.style.isNotBlank()) append("- How they want to play: ").append(playthrough.style).append('\n')
        if (playthrough.build.isNotBlank()) append("- Aims for this run: ").append(playthrough.build).append('\n')
        if (playthrough.notes.isNotBlank()) append("- Where they say they are: ").append(playthrough.notes).append('\n')
        if (missions.isNotEmpty()) {
            append("- Walkthrough steps done: ").append(missions.count { it.done }).append(" of ").append(missions.size).append(" listed in the app\n")
            missions.filter { it.done }.maxByOrNull { it.doneAt }?.let { append("- Last step done: ").append(it.title).append(" (").append(it.category).append(")\n") }
            missions.firstOrNull { !it.done }?.let { append("- Next step not yet done: ").append(it.title).append(" (").append(it.category).append(")\n") }
        }
        if (collectibles.isNotEmpty()) append("- Puzzles solved: ").append(collectibles.count { it.done }).append(" of ").append(collectibles.size).append(" listed in the app\n")
    }

    /**
     * Asks for a list as JSON. [region] narrows it to one region of the map, [category] to one section of the
     * Reference tab; [existing] are titles already saved, so a second run only tops the list up.
     */
    fun list(kind: Kind, region: String?, category: String?, existing: List<String>): String = buildString {
        val where = if (region != null) "in $region of $GAME" else "in $GAME"
        when (kind) {
            Kind.STORY -> append(
                "List the main-path steps of $GAME in play order, from the tutorial to the final site. " +
                    "Use the chapter as the category (Tutorial, Chapter I, Chapter II, Chapter III, Endings), a short name for the step as the title, and one sentence on what it asks of the player as the summary.",
            )
            Kind.REFERENCE, Kind.PROGRAM -> append(
                "List the ${category ?: kind.label.lowercase()} of $GAME that a player would look up. Use \"${category ?: "General"}\" as the category for every row, " +
                    "the in-game name as the title, and one line of the facts that matter most as the summary.",
            )
            else -> append(
                "List the ${kind.label.lowercase()} $where (${kind.blurb.lowercase()}) that a player would go looking for. " +
                    "Use Story path, Optional, Dead end or Secret as the category, the site, server or file name as the title, and how it is reached as the summary.",
            )
        }
        if (kind != Kind.REFERENCE && kind != Kind.PROGRAM) {
            append("\n\nThe levels are: ${com.sovereignedge.wakingpath.data.Layers.ALL.joinToString(", ")}. ")
            append(
                if (region != null && kind != Kind.STORY) "Every row belongs to $region, so give \"$region\" as its region."
                else "Give each row the level it belongs to, spelled exactly as above, or an empty string if it isn't tied to one.",
            )
        }
        if (existing.isNotEmpty()) {
            append("\n\nThese are already in the app, so leave them out and list only what is missing:\n")
            existing.take(400).forEach { append("- ").append(it).append('\n') }
        }
        append(
            "\n\nReply with a JSON array and nothing after it, inside a ```json fence. Each element is an object with exactly the string keys " +
                "\"region\", \"category\", \"title\" and \"summary\". Leave out anything you could not confirm rather than guessing; an empty array is a valid answer.",
        )
    }

    fun body(entry: Entry): String = (if (entry.region.isNotBlank()) "\"${entry.title}\" (${entry.category}, ${entry.region})" else "\"${entry.title}\" (${entry.category})").let { what ->
        when (entry.kind) {
            Kind.STORY ->
                "Write the walkthrough step $what of $GAME. Start with a \"**How you get here:**\" line, then \"**What's here**\" with numbered actions in order " +
                    "(exact addresses, logins and codes), then what it leads to and where players get stuck."
            Kind.PUZZLE ->
                "Write the help page for the puzzle $what in $GAME as four labelled parts: \"**Where:**\", \"**Nudge:**\" (points the way without giving it away), " +
                    "\"**Hint:**\" (which program or pieces to combine) and \"**Answer:**\" (the exact solution)."
            Kind.REFERENCE, Kind.PROGRAM ->
                "Write the reference page for $what in $GAME: what it is, the facts a player needs, and how it is used or where it appears."
            else ->
                "Write the guide page for $what, one of the ${entry.kind.label.lowercase()} in $GAME: its exact address, how the player gets it, " +
                    "what is on it (hidden files, logins, downloads), and what it leads to."
        }
    } + (if (entry.summary.isNotBlank()) "\n\nThe app's one-line note for it reads: ${entry.summary}" else "") +
        "\n\nUse Markdown. If you searched, finish with a \"Sources\" heading listing the pages you relied on as links."
}

/**
 * Pulls the rows out of a list reply. The model is asked for a fenced JSON array, but replies that used web search
 * carry prose and bracketed citations around it, so this looks for the fence first and otherwise for the outermost
 * array of objects. Rows without a title are dropped.
 */
fun parseDrafts(reply: String, fallbackCategory: String): List<Draft> {
    val fenced = Regex("```(?:json)?\\s*(\\[.*])\\s*```", RegexOption.DOT_MATCHES_ALL).findAll(reply).lastOrNull()?.groupValues?.get(1)
    val raw = fenced ?: run {
        val start = Regex("\\[\\s*(\\{|])").find(reply)?.range?.first ?: return emptyList()
        val end = reply.lastIndexOf(']')
        if (end <= start) return emptyList()
        reply.substring(start, end + 1)
    }
    val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
    return (0 until array.length()).mapNotNull { index ->
        val row = array.optJSONObject(index) ?: return@mapNotNull null
        val title = row.optString("title").trim()
        if (title.isEmpty()) return@mapNotNull null
        Draft(
            category = row.optString("category").trim().ifEmpty { fallbackCategory },
            title = title,
            summary = row.optString("summary").trim(),
            region = row.optString("region").trim(),
        )
    }
}
