package com.sovereignedge.wakingpath

import com.sovereignedge.wakingpath.data.ContentPack
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Walkthrough
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WalkthroughTest {
    @Test
    fun splitsABuiltInPage() {
        val w = Walkthrough.parse(
            """
            **Where it starts:** At the marina.

            **Objectives**
            1. Drive to the shop.
            2. Buy the gun.
            3. Leave.

            **Where players get stuck**: Money is tight.

            **Missable**: Only one of the two guns.

            *Not yet cross-checked against a second source.*

            ### Sources
            - [example.com](https://example.com)
            """.trimIndent(),
        )
        assertEquals("At the marina.", w.start)
        assertEquals(listOf("Drive to the shop.", "Buy the gun.", "Leave."), w.steps)
        assertEquals("Money is tight.", w.stuck)
        assertEquals("Only one of the two guns.", w.missable)
        assertTrue(w.other.contains("Not yet cross-checked"))
        assertTrue(!w.other.contains("example.com"))
    }

    @Test
    fun plainNotesHaveNoSteps() {
        val w = Walkthrough.parse("Just my own notes.\nSecond line.")
        assertTrue(w.steps.isEmpty())
        assertEquals("Just my own notes.\n\nSecond line.", w.other)
    }

    /** Play mode depends on this: nearly every bundled mission must split into at least one step. */
    @Test
    fun bundledMissionsSplitIntoSteps() {
        val file = listOf("src/main/assets/content/pack.json", "app/src/main/assets/content/pack.json").map(::File).first { it.exists() }
        val missions = ContentPack.parse(file.readText()).rows.filter { it.first == Kind.STORY }
        val withSteps = missions.count { Walkthrough.parse(it.second.body).steps.isNotEmpty() }
        assertTrue("only $withSteps of ${missions.size} missions have steps", withSteps >= missions.size - 3)
    }
}
