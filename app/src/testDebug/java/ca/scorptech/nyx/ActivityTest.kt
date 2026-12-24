package ca.scorptech.nyx

import ca.scorptech.nyx.designsystem.descriptionPreview
import ca.scorptech.nyx.month.activityGroups
import org.junit.Assert.*
import org.junit.Test

class ActivityTest {
    @Test
    fun descriptionPreviewIncludesEllipsisInTwentyVisibleCharacters() {
        val twenty = "12345678901234567890"
        assertEquals("Metro pass", descriptionPreview("Metro pass"))
        assertEquals(twenty, descriptionPreview(twenty))
        assertEquals("1234567890123456789…", descriptionPreview(twenty + "1"))
        for (character in listOf("🌕", "e\u0301")) {
            val prefix = twenty.take(18) + character
            assertEquals(prefix + "1", descriptionPreview(prefix + "1"))
            assertEquals(prefix + "…", descriptionPreview(prefix + "12"))
        }
    }

    @Test
    fun activityGroupsByActualDate() {
        val source = checkNotNull(javaClass.getResourceAsStream("/" + Fixture.ASSET))
            .bufferedReader().use { it.readText() }
        val month = Fixture.load("activity", source).month
        assertEquals(12L, month.monthId)
        assertEquals(0, month.possibleDuplicateCount)
        val (metro, cashback, groceries) = month.entries
        val nextYear = metro.copy(id = 1L, date = "2027-01-01", direction = "unassigned", category = null)
        val earlier = metro.copy(id = 99999L, date = "2026-01-01")
        val groups = month.copy(entries = listOf(earlier, groceries, cashback, nextYear, metro)).activityGroups()
        assertEquals(listOf("2027-01-01", "2026-12-24", "2026-01-01"), groups.keys.toList())
        assertEquals(listOf(metro, cashback, groceries), groups["2026-12-24"])
        assertEquals(listOf(nextYear, metro), groups.values.flatten().take(2))
        assertEquals(listOf(earlier), groups["2026-01-01"])
        assertTrue(month.copy(entries = emptyList()).activityGroups().isEmpty())
    }
}
