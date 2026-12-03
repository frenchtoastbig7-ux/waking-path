package com.sovereignedge.wakingpath.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/**
 * What a guide page is about. [STORY] rows are the walkthrough in play order, which is how the app knows where the
 * player is. Sites, servers and files are places on the game's fake internet; puzzles carry their help in steps.
 * Everything except [PROGRAM] and [REFERENCE] can be ticked off.
 */
enum class Kind(val label: String, val blurb: String) {
    STORY("Walkthrough", "The main path, level by level"),
    SITE("Sites", "Every .ettdi address worth knowing"),
    FTP("Servers", "FTP servers, their logins and files"),
    FILE("Files", "Notes, chat logs and downloads that matter"),
    PUZZLE("Puzzles", "Help in steps: nudge, hint, answer"),
    PROGRAM("Programs", "The desktop's tools and how to use them"),
    REFERENCE("Reference", "Users, lore, endings and tips");

    val checkable: Boolean get() = this != REFERENCE && this != PROGRAM

    companion object {
        /** The places on the network. */
        val NETWORK = listOf(SITE, FTP, FILE)

        /** Everything that sits at a depth of the network: the story, then the places and puzzles. */
        val LAYERED = listOf(STORY) + NETWORK + PUZZLE

        fun of(name: String): Kind = entries.firstOrNull { it.name == name } ?: SITE
    }
}

/**
 * One guide page: a mission, a collectible or a reference article. [body] is Markdown, empty until written.
 * Pages are shared by every playthrough; only [doneAt] belongs to the playthrough the row was read for.
 */
data class Entry(
    val id: Long,
    val kind: Kind,
    /** The network level it belongs to (see [Layers]), or empty. Called region for the shared Pocket code. */
    val region: String,
    val category: String,
    val title: String,
    val summary: String,
    val body: String,
    val sort: Int,
    /** When this was ticked off in the playthrough it was read for, or 0. */
    val doneAt: Long = 0,
    /** Where the text came from: the built-in guide, the player, or an AI draft. */
    val source: Source = Source.PACK,
    /** The in-game address (an .ettdi site or ftp:// server), or empty. */
    val address: String = "",
    /** A content warning shown before the page opens, or empty. */
    val warning: String = "",
    /** The quest level the game suggests, or 0. */
    val level: Int = 0,
    /** What can be lost for good here, or empty. */
    val missable: String = "",
    /** The main quest after which [missable] is gone, or empty when it is not tied to the story. */
    val locksAfter: String = "",
) {
    val done: Boolean get() = doneAt != 0L
}

/**
 * Who wrote an entry. Updates to the built-in guide replace [PACK] rows only, so anything the player wrote or had an
 * AI draft is never overwritten by an app update.
 */
enum class Source { PACK, USER, AI }

/** A pin on the map. [x] and [y] are fractions of the map's width and height, so they survive a new image of the same map. */
data class Marker(
    val id: Long,
    val category: String,
    val title: String,
    val note: String,
    val x: Float,
    val y: Float,
    val doneAt: Long = 0,
) {
    val done: Boolean get() = doneAt != 0L
}

/** One run through the game: how the player wants to play it, and (through the progress table) how far they are. */
data class Playthrough(
    val id: Long,
    val name: String,
    /** How they want to play, e.g. "Story first" or their own words. */
    val style: String,
    /** The character build they are aiming for, in their own words. */
    val build: String,
    /** Free-form "where I am right now" note. */
    val notes: String,
    val created: Long,
    /** The guided-setup choices. [style] and [build] are kept as one-line summaries of it. */
    val setup: Setup = Setup(),
)

/** One line of a playthrough's history: something ticked off (written by the app) or a note typed by the player. */
data class JournalEntry(
    val id: Long,
    val at: Long,
    /** "done" for a ticked entry, "start" for the playthrough beginning, "note" for the player's own words. */
    val type: String,
    val text: String,
    /** The guide page it is about, or 0. */
    val entryId: Long,
)

/** A row on its way into the guide: from the built-in pack, typed by the player, or returned by an AI. */
data class Draft(
    val category: String, val title: String, val summary: String, val region: String = "", val body: String = "",
    val address: String = "", val warning: String = "", val level: Int = 0, val missable: String = "", val locksAfter: String = "",
)

private class GuideDb(context: Context) : SQLiteOpenHelper(context, "guide.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE entries (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                kind TEXT NOT NULL,
                region TEXT NOT NULL DEFAULT '',
                category TEXT NOT NULL,
                title TEXT NOT NULL,
                summary TEXT NOT NULL DEFAULT '',
                body TEXT NOT NULL DEFAULT '',
                sort INTEGER NOT NULL DEFAULT 0,
                source TEXT NOT NULL DEFAULT 'PACK',
                map TEXT NOT NULL DEFAULT '',
                build TEXT NOT NULL DEFAULT '',
                level INTEGER NOT NULL DEFAULT 0,
                missable TEXT NOT NULL DEFAULT '',
                locks_after TEXT NOT NULL DEFAULT ''
            )""",
        )
        db.execSQL("CREATE INDEX entries_kind ON entries(kind, sort)")
        db.execSQL(
            """CREATE TABLE markers (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                category TEXT NOT NULL,
                title TEXT NOT NULL,
                note TEXT NOT NULL DEFAULT '',
                x REAL NOT NULL,
                y REAL NOT NULL
            )""",
        )
        db.execSQL(
            """CREATE TABLE playthroughs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                style TEXT NOT NULL DEFAULT '',
                build TEXT NOT NULL DEFAULT '',
                notes TEXT NOT NULL DEFAULT '',
                created INTEGER NOT NULL,
                setup TEXT NOT NULL DEFAULT ''
            )""",
        )
        // What has been ticked off, per playthrough. type is 'e' for an entry and 'm' for a map pin.
        db.execSQL(
            """CREATE TABLE progress (
                playthrough_id INTEGER NOT NULL,
                type TEXT NOT NULL,
                item_id INTEGER NOT NULL,
                at INTEGER NOT NULL,
                PRIMARY KEY (playthrough_id, type, item_id)
            )""",
        )
        createJournal(db)
        createDismissed(db)
        // Decisions made in a playthrough: which option of each choice in the guide's choices file.
        db.execSQL(
            """CREATE TABLE choices (
                playthrough_id INTEGER NOT NULL,
                choice_id TEXT NOT NULL,
                option_id TEXT NOT NULL,
                at INTEGER NOT NULL,
                PRIMARY KEY (playthrough_id, choice_id)
            )""",
        )
    }

    /** Built-in pages the player deleted, so a later guide update does not bring them back. Titles are normalised. */
    private fun createDismissed(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE dismissed (kind TEXT NOT NULL, title TEXT NOT NULL, PRIMARY KEY (kind, title))")
    }

    private fun createJournal(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE journal (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                playthrough_id INTEGER NOT NULL,
                at INTEGER NOT NULL,
                type TEXT NOT NULL,
                text TEXT NOT NULL,
                entry_id INTEGER NOT NULL DEFAULT 0
            )""",
        )
        db.execSQL("CREATE INDEX journal_playthrough ON journal(playthrough_id, at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the first schema; later versions add their steps here.
    }
}

/** Plain SQLite with Flows that re-query whenever anything is written (the same pattern as the other Pocket apps). */
class Repo(context: Context) {
    private val helper = GuideDb(context.applicationContext)
    private val db get() = helper.writableDatabase
    // Dropping the oldest keeps tryEmit from ever failing: a write that lands while one screen is still querying must
    // still reach the screens that are idle, and every signal means the same thing ("query again").
    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private fun changed() {
        changes.tryEmit(Unit)
    }

    /**
     * Re-runs [query] after every write. The first run is triggered from onSubscription, that is, once this collector
     * is already listening, so a write that lands while the first query is running is not lost.
     */
    private fun <T> observe(query: () -> T): Flow<T> =
        changes.onSubscription { emit(Unit) }.map { query() }.conflate().flowOn(Dispatchers.IO)

    // ---------- Entries ----------

    /** Entries of [kind] with their done state in [playthrough] (0 = no playthrough, nothing is done). */
    fun entries(kind: Kind, playthrough: Long): Flow<List<Entry>> = observe { entriesNow(kind, playthrough) }
    fun entry(id: Long, playthrough: Long): Flow<Entry?> = observe { queryEntries("e.id = ?", id.toString(), playthrough).firstOrNull() }
    /** Everything but Reference, for the network map and the story position. */
    fun placed(playthrough: Long): Flow<List<Entry>> = observe { queryEntries("e.kind != ?", Kind.REFERENCE.name, playthrough) }
    fun entryNow(id: Long): Entry? = queryEntries("e.id = ?", id.toString(), 0).firstOrNull()
    fun entriesNow(kind: Kind, playthrough: Long = 0): List<Entry> = queryEntries("e.kind = ?", kind.name, playthrough)

    private fun queryEntries(where: String, arg: String, playthrough: Long): List<Entry> =
        db.rawQuery(
            "SELECT e.*, COALESCE(p.at, 0) AS done_at FROM entries e " +
                "LEFT JOIN progress p ON p.type = 'e' AND p.item_id = e.id AND p.playthrough_id = ? WHERE $where ORDER BY e.sort, e.id",
            arrayOf(playthrough.toString(), arg),
        ).use { c -> buildList { while (c.moveToNext()) add(c.toEntry()) } }

    private fun Cursor.toEntry() = Entry(
        id = getLong(getColumnIndexOrThrow("id")),
        kind = Kind.of(getString(getColumnIndexOrThrow("kind"))),
        region = getString(getColumnIndexOrThrow("region")),
        category = getString(getColumnIndexOrThrow("category")),
        title = getString(getColumnIndexOrThrow("title")),
        summary = getString(getColumnIndexOrThrow("summary")),
        body = getString(getColumnIndexOrThrow("body")),
        sort = getInt(getColumnIndexOrThrow("sort")),
        doneAt = getLong(getColumnIndexOrThrow("done_at")),
        source = runCatching { Source.valueOf(getString(getColumnIndexOrThrow("source"))) }.getOrDefault(Source.PACK),
        address = getString(getColumnIndexOrThrow("map")),
        warning = getString(getColumnIndexOrThrow("build")),
        level = getInt(getColumnIndexOrThrow("level")),
        missable = getString(getColumnIndexOrThrow("missable")),
        locksAfter = getString(getColumnIndexOrThrow("locks_after")),
    )

    /**
     * Adds rows from the player or an AI, skipping any whose title is already present for [kind] so that adding twice
     * never duplicates or overwrites what is there. Returns how many were new.
     */
    suspend fun addDrafts(kind: Kind, drafts: List<Draft>, source: Source = Source.AI): Int = withContext(Dispatchers.IO) {
        val existing = entriesNow(kind)
        val seen = existing.map { it.title.normalised() }.toMutableSet()
        var sort = (existing.maxOfOrNull { it.sort } ?: 0) + 1
        var added = 0
        db.beginTransaction()
        try {
            for (draft in drafts) {
                val title = draft.title.trim()
                if (title.isEmpty() || !seen.add(title.normalised())) continue
                db.insert("entries", null, draft.values(kind, source, sort++))
                added++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (added > 0) changed()
        added
    }

    /**
     * Loads the built-in guide. Rows are matched by kind and title: new ones are added in the pack's order (which is
     * the story order for missions), rows that still hold pack text are refreshed, and rows the player edited or had
     * an AI rewrite are left alone. Ticks are untouched, so an app update never loses progress.
     */
    suspend fun importPack(rows: List<Pair<Kind, Draft>>) = withContext(Dispatchers.IO) {
        db.beginTransaction()
        try {
            // A built-in row that the pack now files under another group moves there, keeping its id and so its ticks.
            val filedAs = rows.associate { (kind, draft) -> draft.title.trim().normalised() to kind }
            Kind.entries.flatMap { entriesNow(it) }.filter { it.source == Source.PACK }.forEach { row ->
                val now = filedAs[row.title.normalised()]
                when {
                    now == null -> {
                        // No longer in the guide: remove it and whatever was ticked on it.
                        db.delete("entries", "id = ?", arrayOf(row.id.toString()))
                        db.delete("progress", "type = 'e' AND item_id = ?", arrayOf(row.id.toString()))
                    }
                    now != row.kind && rows.none { (kind, draft) -> kind == row.kind && draft.title.trim().normalised() == row.title.normalised() } ->
                        db.update("entries", ContentValues().apply { put("kind", now.name) }, "id = ?", arrayOf(row.id.toString()))
                }
            }
            // Anything not in the pack goes after it, in the order it was added. This runs before the loop below, which
            // then gives rows the player edited their pack place again; run after it, it would push them to the end.
            db.execSQL("UPDATE entries SET sort = sort + ? WHERE source != 'PACK' AND sort < ?", arrayOf(PACK_SPAN, PACK_SPAN))
            val dismissed = db.rawQuery("SELECT kind, title FROM dismissed", null).use { c ->
                buildSet { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) }
            }
            val existing = Kind.entries.associateWith { kind -> entriesNow(kind).associateBy { it.title.normalised() }.toMutableMap() }
            rows.forEachIndexed { index, (kind, draft) ->
                val title = draft.title.trim()
                if (title.isEmpty() || (kind.name to title.normalised()) in dismissed) return@forEachIndexed
                val known = existing.getValue(kind)[title.normalised()]
                when {
                    known == null -> {
                        val id = db.insert("entries", null, draft.values(kind, Source.PACK, index))
                        existing.getValue(kind)[title.normalised()] = Entry(id, kind, "", "", title, "", "", index)
                    }
                    known.source == Source.PACK -> db.update("entries", draft.values(kind, Source.PACK, index), "id = ?", arrayOf(known.id.toString()))
                    // Text is the player's or an AI's: keep it, but give it the pack's place in the order.
                    else -> db.update("entries", ContentValues().apply { put("sort", index) }, "id = ?", arrayOf(known.id.toString()))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        changed()
    }

    private fun Draft.values(kind: Kind, source: Source, sort: Int) = ContentValues().apply {
        put("kind", kind.name)
        put("region", region.trim())
        put("category", category.trim().ifEmpty { "General" })
        put("title", title.trim())
        put("summary", summary.trim())
        put("body", body.trim())
        // The columns keep their first names: map holds the address, build the content warning.
        put("map", address)
        put("build", warning)
        put("level", level)
        put("missable", missable)
        put("locks_after", locksAfter)
        put("sort", sort)
        put("source", source.name)
    }

    /** Saves the page text and records who wrote it. */
    suspend fun setBody(id: Long, body: String, source: Source) = withContext(Dispatchers.IO) {
        db.update("entries", ContentValues().apply { put("body", body); put("source", source.name) }, "id = ?", arrayOf(id.toString()))
        changed()
    }

    suspend fun deleteEntry(id: Long) = withContext(Dispatchers.IO) {
        // A built-in page is remembered as deleted, or the next guide update would add it back.
        entryNow(id)?.takeIf { it.source != Source.USER }?.let {
            db.insertWithOnConflict("dismissed", null, ContentValues().apply { put("kind", it.kind.name); put("title", it.title.normalised()) }, SQLiteDatabase.CONFLICT_IGNORE)
        }
        db.delete("entries", "id = ?", arrayOf(id.toString()))
        db.delete("progress", "type = 'e' AND item_id = ?", arrayOf(id.toString()))
        changed()
    }

    // ---------- Progress ----------

    /** Ticks or unticks a page for a playthrough, and keeps the journal in step: a tick is logged, an untick removes that line. */
    suspend fun setEntryDone(playthrough: Long, entryId: Long, done: Boolean) = withContext(Dispatchers.IO) {
        if (playthrough == 0L) return@withContext
        db.delete("journal", "playthrough_id = ? AND type = 'done' AND entry_id = ?", arrayOf(playthrough.toString(), entryId.toString()))
        if (done) entryNow(entryId)?.let { entry ->
            val text = if (entry.kind == Kind.STORY) "Done: ${entry.title}" else "${entry.kind.label}: ${entry.title}"
            log(playthrough, "done", text, entryId)
        }
        setDone(playthrough, "e", entryId, done)
    }

    private fun log(playthrough: Long, type: String, text: String, entryId: Long = 0) {
        db.insert("journal", null, ContentValues().apply {
            put("playthrough_id", playthrough)
            put("at", System.currentTimeMillis())
            put("type", type)
            put("text", text)
            put("entry_id", entryId)
        })
    }

    /** Newest first. */
    fun journal(playthrough: Long): Flow<List<JournalEntry>> = observe {
        db.query("journal", null, "playthrough_id = ?", arrayOf(playthrough.toString()), null, null, "at DESC, id DESC").use { c ->
            buildList {
                while (c.moveToNext()) add(
                    JournalEntry(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        at = c.getLong(c.getColumnIndexOrThrow("at")),
                        type = c.getString(c.getColumnIndexOrThrow("type")),
                        text = c.getString(c.getColumnIndexOrThrow("text")),
                        entryId = c.getLong(c.getColumnIndexOrThrow("entry_id")),
                    ),
                )
            }
        }
    }

    suspend fun addJournalNote(playthrough: Long, text: String) = withContext(Dispatchers.IO) {
        if (playthrough == 0L || text.isBlank()) return@withContext
        log(playthrough, "note", text.trim())
        changed()
    }

    suspend fun deleteJournalEntry(id: Long) = withContext(Dispatchers.IO) {
        db.delete("journal", "id = ?", arrayOf(id.toString()))
        changed()
    }
    suspend fun setMarkerDone(playthrough: Long, markerId: Long, done: Boolean) = setDone(playthrough, "m", markerId, done)

    private suspend fun setDone(playthrough: Long, type: String, itemId: Long, done: Boolean) = withContext(Dispatchers.IO) {
        if (playthrough == 0L) return@withContext
        if (done) {
            db.insertWithOnConflict("progress", null, ContentValues().apply {
                put("playthrough_id", playthrough)
                put("type", type)
                put("item_id", itemId)
                put("at", System.currentTimeMillis())
            }, SQLiteDatabase.CONFLICT_IGNORE)
        } else {
            db.delete("progress", "playthrough_id = ? AND type = ? AND item_id = ?", arrayOf(playthrough.toString(), type, itemId.toString()))
        }
        changed()
    }

    // ---------- Choices ----------

    /** The option picked for each choice in [playthrough], by choice id. */
    fun choices(playthrough: Long): Flow<Map<String, String>> = observe { choicesNow(playthrough) }

    fun choicesNow(playthrough: Long): Map<String, String> =
        db.query("choices", arrayOf("choice_id", "option_id"), "playthrough_id = ?", arrayOf(playthrough.toString()), null, null, null).use { c ->
            buildMap { while (c.moveToNext()) put(c.getString(0), c.getString(1)) }
        }

    /** Records [option] for [choice], or forgets the choice when [option] is null. [label] goes into the journal. */
    suspend fun setChoice(playthrough: Long, choice: String, option: String?, label: String = "") = withContext(Dispatchers.IO) {
        if (playthrough == 0L) return@withContext
        if (option == null) {
            db.delete("choices", "playthrough_id = ? AND choice_id = ?", arrayOf(playthrough.toString(), choice))
        } else {
            db.insertWithOnConflict("choices", null, ContentValues().apply {
                put("playthrough_id", playthrough)
                put("choice_id", choice)
                put("option_id", option)
                put("at", System.currentTimeMillis())
            }, SQLiteDatabase.CONFLICT_REPLACE)
            if (label.isNotBlank()) log(playthrough, "choice", label)
        }
        changed()
    }

    // ---------- Playthroughs ----------

    fun playthroughs(): Flow<List<Playthrough>> = observe { queryPlaythroughs(null, emptyArray()) }
    fun playthroughsNow(): List<Playthrough> = queryPlaythroughs(null, emptyArray())
    fun playthroughNow(id: Long): Playthrough? = queryPlaythroughs("id = ?", arrayOf(id.toString())).firstOrNull()

    private fun queryPlaythroughs(where: String?, args: Array<String>): List<Playthrough> =
        db.query("playthroughs", null, where, args, null, null, "created, id").use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Playthrough(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        name = c.getString(c.getColumnIndexOrThrow("name")),
                        style = c.getString(c.getColumnIndexOrThrow("style")),
                        build = c.getString(c.getColumnIndexOrThrow("build")),
                        notes = c.getString(c.getColumnIndexOrThrow("notes")),
                        created = c.getLong(c.getColumnIndexOrThrow("created")),
                        setup = Setup.parse(c.getString(c.getColumnIndexOrThrow("setup"))),
                    ),
                )
            }
        }

    /** Inserts (id 0) or updates; returns the playthrough's id. */
    suspend fun savePlaythrough(playthrough: Playthrough): Long = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("name", playthrough.name.trim().ifEmpty { "Playthrough" })
            put("style", playthrough.style.trim())
            put("build", playthrough.build.trim())
            put("notes", playthrough.notes.trim())
            put("setup", playthrough.setup.toJson())
        }
        val id = if (playthrough.id == 0L) {
            db.insert("playthroughs", null, values.apply { put("created", System.currentTimeMillis()) }).also { created ->
                log(created, "start", "Started this playthrough" + playthrough.style.trim().takeIf { it.isNotEmpty() }?.let { ": $it" }.orEmpty())
            }
        } else {
            db.update("playthroughs", values, "id = ?", arrayOf(playthrough.id.toString()))
            playthrough.id
        }
        changed()
        id
    }

    /** Removes the playthrough and everything ticked off in it. The guide pages and pins themselves stay. */
    suspend fun deletePlaythrough(id: Long) = withContext(Dispatchers.IO) {
        db.delete("playthroughs", "id = ?", arrayOf(id.toString()))
        db.delete("progress", "playthrough_id = ?", arrayOf(id.toString()))
        db.delete("journal", "playthrough_id = ?", arrayOf(id.toString()))
        db.delete("choices", "playthrough_id = ?", arrayOf(id.toString()))
        changed()
    }

    // ---------- Markers ----------

    fun markers(playthrough: Long): Flow<List<Marker>> = observe {
        db.rawQuery(
            "SELECT m.*, COALESCE(p.at, 0) AS done_at FROM markers m " +
                "LEFT JOIN progress p ON p.type = 'm' AND p.item_id = m.id AND p.playthrough_id = ? ORDER BY m.id",
            arrayOf(playthrough.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(
                    Marker(
                        id = c.getLong(c.getColumnIndexOrThrow("id")),
                        category = c.getString(c.getColumnIndexOrThrow("category")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        note = c.getString(c.getColumnIndexOrThrow("note")),
                        x = c.getFloat(c.getColumnIndexOrThrow("x")),
                        y = c.getFloat(c.getColumnIndexOrThrow("y")),
                        doneAt = c.getLong(c.getColumnIndexOrThrow("done_at")),
                    ),
                )
            }
        }
    }

    /** Inserts (id 0) or updates the pin itself; its done state is set separately per playthrough. Returns its id. */
    suspend fun saveMarker(marker: Marker): Long = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("category", marker.category.trim().ifEmpty { "Other" })
            put("title", marker.title.trim())
            put("note", marker.note.trim())
            put("x", marker.x)
            put("y", marker.y)
        }
        val id = if (marker.id == 0L) db.insert("markers", null, values) else {
            db.update("markers", values, "id = ?", arrayOf(marker.id.toString()))
            marker.id
        }
        changed()
        id
    }

    suspend fun deleteMarker(id: Long) = withContext(Dispatchers.IO) {
        db.delete("markers", "id = ?", arrayOf(id.toString()))
        db.delete("progress", "type = 'm' AND item_id = ?", arrayOf(id.toString()))
        changed()
    }

    suspend fun wipe() = withContext(Dispatchers.IO) {
        listOf("entries", "markers", "playthroughs", "progress", "journal", "dismissed", "choices").forEach { db.delete(it, null, null) }
        changed()
    }

    private fun String.normalised() = lowercase().filter { it.isLetterOrDigit() }

    private companion object {
        /** Sort positions below this belong to the built-in pack. */
        const val PACK_SPAN = 100_000
    }
}
