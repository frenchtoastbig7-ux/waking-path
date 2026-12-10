package com.sovereignedge.wakingpath

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class SettingsSnapshot(
    val model: String,
    val effort: String,
    val hasApiKey: Boolean,
    /** "system", "light" or "dark". */
    val themeMode: String,
    /** Let Claude search the web while writing. The game is newer than any model's training data. */
    val webSearch: Boolean,
    /** Keep story twists out of lists and summaries. */
    val spoilerFree: Boolean,
    /** Bumped whenever the map image is replaced, so the map screen reloads it. */
    val mapVersion: Int,
    /** The playthrough whose progress the app is showing, or 0 before the first one is created. */
    val activePlaythrough: Long,
    /** Region name to its label position on the player's own map picture, for labels they have moved. */
    val regionAnchors: Map<String, Pair<Float, Float>>,
    /** Version of the built-in guide last loaded into the database. */
    val packVersion: Int,
)

/** Non-secret preferences, with a StateFlow so Compose screens recompose on change. */
class Settings(context: Context, private val secrets: SecretStore) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val lock = Any()
    private val _state = MutableStateFlow(snapshot())
    val state: StateFlow<SettingsSnapshot> = _state
    val current: SettingsSnapshot get() = _state.value

    fun setModel(value: String) = edit { putString(K_MODEL, value) }
    fun setEffort(value: String) = edit { putString(K_EFFORT, value) }
    fun setThemeMode(value: String) = edit { putString(K_THEME, value) }
    fun setWebSearch(on: Boolean) = edit { putBoolean(K_WEB, on) }
    fun setSpoilerFree(on: Boolean) = edit { putBoolean(K_SPOILER, on) }
    fun setActivePlaythrough(id: Long) = edit { putLong(K_PLAY, id) }
    fun setRegionAnchor(region: String, x: Float, y: Float) = edit { state ->
        putString(K_ANCHORS, (state.regionAnchors + (region to (x to y))).entries.joinToString(";") { "${it.key}=${it.value.first},${it.value.second}" })
    }
    fun setPackVersion(version: Int) = edit { putInt(K_PACK, version) }
    fun bumpMapVersion() = edit { state -> putInt(K_MAP, state.mapVersion + 1) }

    fun setApiKey(key: String) = synchronized(lock) {
        secrets.putApiKey(key)
        refreshLocked()
    }

    fun clearApiKey() = synchronized(lock) {
        secrets.clearApiKey()
        refreshLocked()
    }

    fun apiKey(): String? = secrets.apiKey()

    private fun edit(block: android.content.SharedPreferences.Editor.(SettingsSnapshot) -> Unit) = synchronized(lock) {
        val currentState = _state.value
        prefs.edit().apply { block(currentState) }.apply()
        refreshLocked()
    }

    private fun refreshLocked() {
        _state.value = snapshot()
    }

    private fun snapshot() = SettingsSnapshot(
        model = prefs.getString(K_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL,
        effort = prefs.getString(K_EFFORT, "medium") ?: "medium",
        hasApiKey = secrets.hasApiKey(),
        themeMode = prefs.getString(K_THEME, "dark") ?: "dark",
        webSearch = prefs.getBoolean(K_WEB, true),
        spoilerFree = prefs.getBoolean(K_SPOILER, true),
        mapVersion = prefs.getInt(K_MAP, 0),
        activePlaythrough = prefs.getLong(K_PLAY, 0L),
        packVersion = prefs.getInt(K_PACK, -1),
        regionAnchors = (prefs.getString(K_ANCHORS, "") ?: "").split(';').mapNotNull { item ->
            val (name, point) = item.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
            val (x, y) = point.split(',').mapNotNull { it.toFloatOrNull() }.takeIf { it.size == 2 } ?: return@mapNotNull null
            name to (x to y)
        }.toMap(),
    )

    companion object {
        const val DEFAULT_MODEL = "claude-opus-5-5"
        val MODELS = listOf(
            "claude-opus-5-5" to "Claude Opus 5.5 (recommended)",
            "claude-sonnet-5-5" to "Claude Sonnet 5.5 (faster, cheaper)",
            "claude-haiku-5-5" to "Claude Haiku 5.5 (cheapest)",
        )
        val EFFORTS = listOf("low", "medium", "high")
        val THEME_MODES = listOf("system" to "System", "light" to "Light", "dark" to "Dark")
        private const val K_MODEL = "model"
        private const val K_EFFORT = "effort"
        private const val K_THEME = "theme_mode"
        private const val K_WEB = "web_search"
        private const val K_SPOILER = "spoiler_free"
        private const val K_MAP = "map_version"
        private const val K_PLAY = "active_playthrough"
        private const val K_ANCHORS = "region_anchors"
        private const val K_PACK = "pack_version"
    }
}
