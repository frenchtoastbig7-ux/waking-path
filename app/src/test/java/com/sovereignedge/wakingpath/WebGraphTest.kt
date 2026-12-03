package com.sovereignedge.wakingpath

import com.sovereignedge.wakingpath.data.PuzzleHelp
import com.sovereignedge.wakingpath.data.WebGraph
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebGraphTest {
    private val graph = WebGraph.parse(
        JSONObject(
            """{"nodes": [
                {"id":"start","title":"Start","main":true},
                {"id":"wiki","title":"Wiki","main":true},
                {"id":"side","title":"Side"},
                {"id":"deep","title":"Deep","main":true},
                {"id":"lonely","title":"Lonely"},
                {"id":"start","title":"Duplicate"}
            ], "edges": [
                {"from":"start","to":"wiki"},{"from":"wiki","to":"deep","via":"a file"},{"from":"wiki","to":"side"},
                {"from":"wiki","to":"ghost"},{"from":"deep","to":"deep"}
            ]}""",
        ),
    )

    @Test fun dropsDuplicatesAndBrokenEdges() {
        assertEquals(5, graph.nodes.size)
        assertEquals("Start", graph.node("start")?.title)
        assertEquals(3, graph.edges.size)
        assertEquals(listOf("Deep", "Side"), graph.children("wiki").map { it.title }.sorted())
        assertEquals("a file", graph.edges.first { it.to == "deep" }.via)
    }

    @Test fun laysOutRowsByHopsFromTheStart() {
        val at = graph.layout()
        assertEquals(5, at.size)
        val y = { id: String -> at.getValue(id).second }
        assertTrue(y("start") < y("wiki"))
        assertTrue(y("wiki") < y("deep"))
        assertEquals(y("deep"), y("side"))
        // Unreachable nodes go below everything else.
        assertTrue(y("lonely") > y("deep"))
        assertTrue(at.values.all { (x, yy) -> x in 0f..1f && yy in 0f..1f })
    }

    @Test fun puzzlePagesSplitIntoSteps() {
        val help = PuzzleHelp.parse(
            "**Where:** The cactus page.\n\n**Nudge:** Two halves.\n\n**Hint:** Use the Decryptor.\n\n**Answer:** Hedera.\n\n### Sources\n- [x](https://x)",
        )!!
        assertEquals("The cactus page.", help.where)
        assertEquals(listOf("Nudge", "Hint", "Answer"), help.steps.map { it.first })
        assertEquals("Hedera.", help.answer)
        assertTrue(help.rest.startsWith("### Sources"))
        assertNull(PuzzleHelp.parse("Just text with no answer."))
    }
}
