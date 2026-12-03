package com.sovereignedge.wakingpath.data

import android.content.Context
import org.json.JSONObject

/**
 * The guide that ships inside the app: `assets/content/pack.json`, written for this app and loaded into the database
 * the first time the app runs and again whenever an update brings a newer pack. This is what makes the app work with
 * no network and no AI.
 */
object ContentPack {
    private const val PATH = "content/pack.json"

    class Pack(val version: Int, val rows: List<Pair<Kind, Draft>>, val graph: WebGraph = WebGraph.EMPTY)

    fun read(context: Context): Pack = parse(context.assets.open(PATH).bufferedReader().use { it.readText() })

    /** Rows with an unknown kind or no title are dropped, so one bad row cannot stop the rest from loading. */
    fun parse(json: String): Pack {
        val root = JSONObject(json)
        val entries = root.optJSONArray("entries")
        val rows = (0 until (entries?.length() ?: 0)).mapNotNull { index ->
            val row = entries!!.optJSONObject(index) ?: return@mapNotNull null
            val kind = Kind.entries.firstOrNull { it.name == row.optString("kind") } ?: return@mapNotNull null
            val title = row.optString("title").trim()
            if (title.isEmpty()) return@mapNotNull null
            kind to Draft(
                category = row.optString("category"),
                title = title,
                summary = row.optString("summary"),
                region = row.optString("region"),
                body = row.optString("body"),
                address = row.optString("address"),
                warning = row.optString("warning"),
                level = row.optInt("level", 0),
                missable = row.optJSONObject("missable")?.optString("note").orEmpty(),
                locksAfter = row.optJSONObject("missable")?.optString("locks_after").orEmpty(),
            )
        }
        return Pack(root.optInt("version", 0), rows, WebGraph.parse(root.optJSONObject("graph")))
    }
}
