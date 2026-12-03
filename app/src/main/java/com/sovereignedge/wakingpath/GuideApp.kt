package com.sovereignedge.wakingpath

import android.app.Application
import com.sovereignedge.wakingpath.ai.ClaudeService
import com.sovereignedge.wakingpath.ai.Generator
import com.sovereignedge.wakingpath.data.ContentPack
import com.sovereignedge.wakingpath.data.Draft
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Playthrough
import com.sovereignedge.wakingpath.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class GuideApp : Application() {
    lateinit var repo: Repo
    lateinit var secrets: SecretStore
    lateinit var settings: Settings
    lateinit var claude: ClaudeService
    lateinit var generator: Generator
    lateinit var steam: com.sovereignedge.wakingpath.sync.SteamSync

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** The player's own map picture, copied into app storage when they import one. */
    val mapFile: File get() = File(filesDir, "map.jpg")

    /** Which achievements prove which walkthrough step, shipped beside the pack. */
    val achievementRules: List<com.sovereignedge.wakingpath.sync.AchievementRule> by lazy {
        runCatching { assets.open("content/achievements.json").bufferedReader().use { it.readText() } }
            .map(com.sovereignedge.wakingpath.sync.AchievementRule::parse).getOrDefault(emptyList())
    }

    /** The network map from the built-in pack, read once. */
    val graph: com.sovereignedge.wakingpath.data.WebGraph by lazy {
        runCatching { ContentPack.read(this).graph }.getOrDefault(com.sovereignedge.wakingpath.data.WebGraph.EMPTY)
    }

    override fun onCreate() {
        super.onCreate()
        secrets = SecretStore(this)
        settings = Settings(this, secrets)
        repo = Repo(this)
        claude = ClaudeService(settings)
        generator = Generator(scope, repo, settings, claude)
        steam = com.sovereignedge.wakingpath.sync.SteamSync(scope, repo) { achievementRules }
        loadBuiltInGuide()
        scope.launch(Dispatchers.IO) { ensureActivePlaythrough() }
    }

    /**
     * Keeps a playthrough open whenever one exists: after a backup is restored (settings are not backed up) or the
     * open one is deleted, the most recently created one takes over instead of the app looking empty.
     */
    suspend fun ensureActivePlaythrough() = withContext(Dispatchers.IO) {
        val active = settings.current.activePlaythrough
        if (active != 0L && repo.playthroughNow(active) != null) return@withContext
        settings.setActivePlaythrough(repo.playthroughsNow().maxByOrNull { it.created }?.id ?: 0L)
    }

    /** Loads the bundled guide on first run and after an update that carries a newer one. */
    fun loadBuiltInGuide(force: Boolean = false) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val pack = ContentPack.read(this@GuideApp)
                if (force || pack.version > settings.current.packVersion) {
                    repo.importPack(pack.rows)
                    settings.setPackVersion(pack.version)
                }
            }.onFailure { android.util.Log.e("WakingPath", "Built-in guide failed to load", it) }
        }
    }

    /**
     * Debug builds only: a realistic playthrough on the built-in guide, for store screenshots: a first run partway
     * into Chapter II, with a couple of side places found and a note in the journal.
     */
    suspend fun seedShowcase() {
        val setup = com.sovereignedge.wakingpath.data.Setup(
            styles = listOf("first", "explore"),
            goals = com.sovereignedge.wakingpath.data.Style.goalsFor(listOf("first", "explore")),
            ending = "escape",
        )
        val id = repo.savePlaythrough(Playthrough(0, "Night shift", setup.styleLine(), setup.buildLine(), "", System.currentTimeMillis(), setup))
        settings.setActivePlaythrough(id)
        val story = com.sovereignedge.wakingpath.sync.Catchup.story(repo.entriesNow(Kind.STORY, id))
        story.take((story.size * 0.4).toInt()).forEach { repo.setEntryDone(id, it.id, true) }
        Kind.NETWORK.flatMap { repo.entriesNow(it, id) }.filter { it.region == "Chapter I" }.forEach { repo.setEntryDone(id, it.id, true) }
        repo.addJournalNote(id, "Charity chat: leave it alone until Chapter II. Check the wiki footer again later.")
    }

    /** Debug builds only: obviously fake rows for looking at the screens without spending API credit. */
    suspend fun seedDemo() {
        val note = "Placeholder row for trying the app; not real game content."
        repo.addDrafts(Kind.STORY, (1..3).map { Draft("Story path", "Sample step $it", note, "Chapter I") } + (4..5).map { Draft("Story path", "Sample step $it", note, "Chapter II") })
        repo.addDrafts(Kind.SITE, (1..4).map { Draft("Optional", "Sample site $it", "Placeholder site.", if (it < 3) "Chapter I" else "Chapter II", address = "https://sample$it.ettdi") })
        repo.addDrafts(Kind.PUZZLE, (1..2).map { Draft("Story path", "Sample puzzle $it", "Placeholder puzzle.", "Chapter I") })
        repo.addDrafts(Kind.REFERENCE, listOf("Users", "Tips").flatMap { c -> (1..2).map { Draft(c, "Sample ${c.lowercase()} $it", "Placeholder facts.") } })
        val playthrough = repo.savePlaythrough(Playthrough(0, "Sample run", "First run", "", "", 0))
        settings.setActivePlaythrough(playthrough)
        repo.entriesNow(Kind.STORY).firstOrNull()?.let {
            repo.setEntryDone(playthrough, it.id, true)
            repo.setBody(it.id, "## Sample step\n\n**What's here**\n1. This is **placeholder** text.\n2. Real pages come from the built-in guide.", com.sovereignedge.wakingpath.data.Source.USER)
        }
    }
}
