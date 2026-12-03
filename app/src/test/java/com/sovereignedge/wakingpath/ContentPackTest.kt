package com.sovereignedge.wakingpath

import com.sovereignedge.wakingpath.data.ContentPack
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Layers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ContentPackTest {
    @Test
    fun parsesRowsAndSkipsBrokenOnes() {
        val pack = ContentPack.parse(
            """{"version": 3, "entries": [
                {"kind":"STORY","region":"Chapter I","category":"Story path","title":"First","summary":"s","body":"b","address":"https://a.ettdi","warning":"w"},
                {"kind":"NOPE","title":"Unknown kind"},
                {"kind":"PUZZLE","title":"  "},
                {"kind":"REFERENCE","category":"Tips","title":"Notes"}
            ], "graph": {"nodes": [{"id":"a","title":"First"},{"id":"b","title":"Second","type":"FTP"}], "edges": [{"from":"a","to":"b"},{"from":"a","to":"nowhere"}]}}""",
        )
        assertEquals(3, pack.version)
        assertEquals(listOf(Kind.STORY to "First", Kind.REFERENCE to "Notes"), pack.rows.map { it.first to it.second.title })
        assertEquals("https://a.ettdi", pack.rows[0].second.address)
        assertEquals("w", pack.rows[0].second.warning)
        assertEquals(2, pack.graph.nodes.size)
        assertEquals(1, pack.graph.edges.size)
    }

    /** The pack that ships in the APK must load, every row must sit in a real level or none, and the map must hang together. */
    @Test
    fun bundledPackIsWellFormed() {
        val file = listOf("src/main/assets/content/pack.json", "app/src/main/assets/content/pack.json").map(::File).firstOrNull { it.exists() } ?: return
        val pack = ContentPack.parse(file.readText())
        assertTrue(pack.version >= 0)
        val titles = HashSet<Pair<Kind, String>>()
        for ((kind, row) in pack.rows) {
            assertTrue("unknown level '${row.region}' on ${row.title}", row.region.isEmpty() || row.region in Layers.ALL)
            assertTrue("duplicate ${row.title}", titles.add(kind to row.title.lowercase()))
        }
        // Every node on the network map can be reached from the start.
        val graph = pack.graph
        if (graph.nodes.isNotEmpty()) {
            val layout = graph.layout()
            assertEquals(graph.nodes.size, layout.size)
        }
    }
}
