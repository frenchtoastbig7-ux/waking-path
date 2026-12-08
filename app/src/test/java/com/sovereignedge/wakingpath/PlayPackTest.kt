package com.sovereignedge.wakingpath

import com.sovereignedge.wakingpath.data.ContentPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The Google Play edition's pack (play flavor) must stay in step with the full guide: rebuild it with tools/build_play_pack.py. */
class PlayPackTest {
    private fun read(path: String) = listOf("src/$path", "app/src/$path").map(::File).firstOrNull { it.exists() }

    @Test
    fun playPackMatchesTheFullGuide() {
        val full = read("main/assets/content/pack.json") ?: return
        val play = read("play/assets/content/pack.json")
        assertTrue("missing app/src/play/assets/content/pack.json: run tools/build_play_pack.py", play != null)
        val fullPack = ContentPack.parse(full.readText())
        val playPack = ContentPack.parse(play!!.readText())
        assertEquals("pack version differs: rerun tools/build_play_pack.py", fullPack.version, playPack.version)
        val fullTitles = fullPack.rows.map { it.second.title }.toSet()
        val playTitles = playPack.rows.map { it.second.title }.toSet()
        assertTrue("play pack has pages the full guide lacks: ${playTitles - fullTitles}", fullTitles.containsAll(playTitles))
        val dropped = Regex("\"drop\"\\s*:\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL)
            .find(read("../../tools/play_pack.json")!!.readText())!!.groupValues[1]
            .let { Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(it).map { m -> m.groupValues[1] }.toSet() }
        assertEquals("play pack is out of date: rerun tools/build_play_pack.py", fullTitles - dropped, playTitles)
        val text = play.readText().lowercase()
        for (word in listOf("child", "underage", "pedo")) assertTrue("play pack mentions '$word'", word !in text)
    }
}
