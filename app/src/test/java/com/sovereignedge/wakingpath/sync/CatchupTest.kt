package com.sovereignedge.wakingpath.sync

import com.sovereignedge.wakingpath.data.Entry
import com.sovereignedge.wakingpath.data.Kind
import com.sovereignedge.wakingpath.data.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CatchupTest {
    private fun entry(id: Long, kind: Kind, category: String, title: String, done: Boolean = false) =
        Entry(id, kind, "", category, title, "", "", id.toInt(), if (done) 1L else 0L, Source.PACK, "", "")

    private val placed = listOf(
        entry(1, Kind.STORY, "Prologue", "Kaer Morhen", done = true),
        entry(2, Kind.STORY, "Act I", "First"),
        entry(3, Kind.STORY, "Act I", "Second"),
        entry(5, Kind.STORY, "Act II", "Third"),
        entry(7, Kind.STORY, "Hearts of Stone", "Evil's Soft First Touches"),
        entry(8, Kind.STORY, "Hearts of Stone", "Scenes From a Marriage"),
        entry(6, Kind.PUZZLE, "Velen", "Hideout one"),
    )
    private val rules = AchievementRule.parse(
        """[
          {"name": "End of One", "requirement": "Finish act 1.", "proves": {"mission": "Second"}},
          {"name": "Stone Cold", "requirement": "Finish Hearts of Stone.", "proves": {"mission": "Scenes From a Marriage"}},
          {"name": "It's a Start!", "requirement": "Finish the first mission.", "proves": {"mission": "First"}},
          {"name": "Clean Out", "requirement": "Rob a hideout.", "proves": {"entries": [{"kind": "PUZZLE", "title": "Hideout one"}, {"kind": "PUZZLE", "title": "Not in the guide"}]}},
          {"name": "Sharpshooter", "requirement": "Land 100 headshots.", "proves": null}
        ]""",
    )

    @Test fun anExpansionAchievementTicksOnlyItsOwnStoryline() {
        assertEquals(listOf("Evil's Soft First Touches", "Scenes From a Marriage"), Catchup.plan(listOf("Stone Cold"), rules, placed).map { it.entry.title })
    }

    @Test fun steamProfilesAndStatsAreRead() {
        assertEquals("https://steamcommunity.com/id/night_shift", SteamSync.profileUrl("https://steamcommunity.com/id/night_shift/"))
        assertEquals("https://steamcommunity.com/profiles/76561197960287930", SteamSync.profileUrl("76561197960287930"))
        assertEquals("https://steamcommunity.com/profiles/76561197960287930", SteamSync.profileUrl("steamcommunity.com/profiles/76561197960287930/stats"))
        assertEquals("https://steamcommunity.com/id/wolf", SteamSync.profileUrl(" wolf "))
        assertNull(SteamSync.profileUrl("not a profile!"))
        assertNull(SteamSync.profileUrl("https://example.com/id/x"))
    }

    @Test fun aMissionAchievementTicksTheStoryUpToItButNotWhatIsDone() {
        val plan = Catchup.plan(listOf("End of One", "It's a Start!"), rules, placed)
        assertEquals(listOf("First", "Second"), plan.map { it.entry.title })
        assertTrue(plan.all { it.because == "End of One" })
    }

    @Test fun namesMatchWhateverThePunctuation() {
        assertEquals(listOf("First"), Catchup.plan(listOf("IT’S A START"), rules, placed).map { it.entry.title })
    }

    @Test fun anotherSpellingOfTheNameCounts() {
        val censored = AchievementRule.parse("""[{"name": "T**s Up", "also": ["Tits Up"], "requirement": "", "proves": {"mission": "First"}}]""")
        assertEquals(listOf("First"), Catchup.plan(listOf("Tits Up"), censored, placed).map { it.entry.title })
        assertEquals(listOf("First"), Catchup.plan(listOf("T**s Up"), censored, placed).map { it.entry.title })
    }

    @Test fun entryAchievementsTickOnlyEntriesTheGuideHas() {
        assertEquals(listOf("Hideout one"), Catchup.plan(listOf("Clean Out", "Sharpshooter"), rules, placed).map { it.entry.title })
    }

    @Test fun nothingUnlockedPlansNothing() {
        assertTrue(Catchup.plan(emptyList(), rules, placed).isEmpty())
        assertTrue(Catchup.plan(listOf("Some other game's achievement"), rules, placed).isEmpty())
    }

}
