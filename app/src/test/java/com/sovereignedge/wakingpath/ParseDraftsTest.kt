package com.sovereignedge.wakingpath

import com.sovereignedge.wakingpath.ai.parseDrafts
import org.junit.Assert.assertEquals
import org.junit.Test

class ParseDraftsTest {
    @Test
    fun readsFencedArrayAfterProseWithCitations() {
        val reply = """
            I checked two guides [1] and the list below agrees with both [2].
            ```json
            [{"region":"velen","category":"Act I","title":"First","summary":"Do a thing."},
             {"category":"","title":"Second","summary":""},
             {"category":"x","title":"  ","summary":"dropped"}]
            ```
        """.trimIndent()
        val drafts = parseDrafts(reply, "General")
        assertEquals(listOf("First", "Second"), drafts.map { it.title })
        assertEquals("General", drafts[1].category)
        assertEquals("velen", drafts[0].region)
    }

    @Test
    fun readsBareArrayAndToleratesGarbage() {
        assertEquals(1, parseDrafts("""Here: [ {"title":"Only","category":"A","summary":"s"} ] done""", "G").size)
        assertEquals(0, parseDrafts("```json\n[]\n```", "G").size)
        assertEquals(0, parseDrafts("Nothing could be confirmed [1].", "G").size)
        assertEquals(0, parseDrafts("[{\"title\": \"cut off", "G").size)
    }
}
