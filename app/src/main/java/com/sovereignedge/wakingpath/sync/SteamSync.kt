package com.sovereignedge.wakingpath.sync

import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.util.concurrent.TimeUnit

/**
 * Catching a playthrough up from Steam achievements. Steam shows a public profile's achievements for a game on the
 * community site without any sign-in, so the player only gives their profile link or ID. Nothing is stored: the
 * profile they typed is kept in settings only so they need not type it again.
 */
class SteamSync(private val scope: CoroutineScope, private val repo: Repo, private val rules: () -> List<AchievementRule>) {
    sealed interface State {
        data object Idle : State
        data class Working(val what: String) : State
        data class Review(val playthrough: Long, val who: String, val unlocked: Int, val items: List<CatchupItem>) : State
        data class Done(val ticked: Int) : State
        data class Failed(val message: String) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state
    private val http = OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()

    fun start(profile: String, playthrough: Long) {
        val base = profileUrl(profile)
        if (base == null) {
            _state.value = State.Failed("That doesn't look like a Steam profile. Paste your profile link, custom URL name or 17-digit Steam ID.")
            return
        }
        scope.launch {
            _state.value = State.Working("Reading your Project DeepWeb: Eternal Nightmare achievements…")
            try {
                val xml = withContext(Dispatchers.IO) {
                    http.newCall(Request.Builder().url("$base/stats/$APP_ID/achievements/?xml=1").header("User-Agent", "WakingPath").build()).execute().use { response ->
                        if (!response.isSuccessful) throw IllegalStateException("Steam answered ${response.code}.")
                        response.body?.string().orEmpty()
                    }
                }
                val stats = parse(xml)
                when {
                    stats.error.isNotEmpty() -> _state.value = State.Failed(stats.error)
                    stats.privacy != null && stats.privacy != "public" -> _state.value = State.Failed(
                        "This profile's game details are not public, so Steam won't show its achievements. In Steam, set Profile > Edit Profile > Privacy Settings > Game details to Public, then try again.",
                    )
                    else -> {
                        val placed = withContext(Dispatchers.IO) { Kind.entries.filter { it != Kind.REFERENCE }.flatMap { repo.entriesNow(it, playthrough) } }
                        _state.value = State.Review(playthrough, stats.who, stats.unlocked.size, Catchup.plan(stats.unlocked, rules(), placed))
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("WakingPath", "Steam sync failed", e)
                _state.value = State.Failed("Couldn't reach Steam. Check the connection and try again.")
            }
        }
    }

    fun apply(review: State.Review, chosen: Set<Long>) {
        scope.launch {
            val picked = review.items.filter { it.entry.id in chosen }
            picked.forEach { repo.setEntryDone(review.playthrough, it.entry.id, true) }
            _state.value = State.Done(picked.size)
        }
    }

    fun reset() {
        _state.value = State.Idle
    }

    /** What Steam's stats page said: the player's name, the achievements unlocked, and any refusal. */
    data class Stats(val who: String, val unlocked: List<String>, val privacy: String?, val error: String)

    companion object {
        /** Project DeepWeb: Eternal Nightmare on Steam. */
        const val APP_ID = 3756870

        private val ID64 = Regex("""^\d{17}$""")
        private val NAME = Regex("""^[A-Za-z0-9_-]{2,32}$""")

        /** The community URL for whatever the player typed: a profile link, a custom URL name, or a SteamID64. */
        fun profileUrl(input: String): String? {
            val text = input.trim().trimEnd('/')
            Regex("""steamcommunity\.com/(id|profiles)/([^/?#\s]+)""").find(text)?.let { m ->
                val (type, value) = m.destructured
                return if ((type == "profiles" && ID64.matches(value)) || (type == "id" && NAME.matches(value))) "https://steamcommunity.com/$type/$value" else null
            }
            return when {
                ID64.matches(text) -> "https://steamcommunity.com/profiles/$text"
                NAME.matches(text) -> "https://steamcommunity.com/id/$text"
                else -> null
            }
        }

        /**
         * Reads the stats XML. An unlocked achievement is an `<achievement closed="1">` element; its display `<name>`
         * is what the rules table uses. A private profile answers with only a `<privacyState>`, an unknown one with
         * an `<error>`.
         */
        fun parse(xml: String): Stats {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(StringReader(xml))
            val unlocked = mutableListOf<String>()
            var who = ""
            var privacy: String? = null
            var error = ""
            var inAchievement = false
            var closed = false
            val path = ArrayDeque<String>()
            // next() reports CDATA sections, which carry the names, as plain text.
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        path.addLast(parser.name)
                        if (parser.name == "achievement") {
                            inAchievement = true
                            closed = parser.getAttributeValue(null, "closed") == "1"
                        }
                    }
                    XmlPullParser.TEXT -> {
                        val text = parser.text.trim()
                        if (text.isNotEmpty()) when (path.lastOrNull()) {
                            "name" -> if (inAchievement && closed) unlocked += text
                            "steamID" -> if (who.isEmpty()) who = text
                            "privacyState" -> privacy = text
                            "error" -> error = text
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (parser.name == "achievement") inAchievement = false
                        path.removeLastOrNull()
                    }
                }
                event = parser.next()
            }
            return Stats(who, unlocked.distinct(), privacy, error)
        }
    }
}
