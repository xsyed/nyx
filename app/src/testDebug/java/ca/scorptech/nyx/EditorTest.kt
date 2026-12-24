package ca.scorptech.nyx

import ca.scorptech.nyx.feature.editor.EditorState
import ca.scorptech.nyx.feature.editor.Field
import ca.scorptech.nyx.month.*
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class EditorTest {
    private val source = checkNotNull(javaClass.getResourceAsStream("/" + Fixture.ASSET))
        .bufferedReader().use { it.readText() }
    private val editor = EditorState()
    private val draft get() = checkNotNull(editor.draft.value)

    @Test
    fun editorValidatesOnlyChangedDate() {
        val january = Fixture.example(source, "absent_month")
        val original = january.extraBudgetEntries.single()
        editor.open(january, original.id, Locale.US)
        assertEquals("2026-12", draft.period)
        assertEquals("2027-01-01", draft.date)
        assertFalse(draft.changed)
        editor.editDescription("  Market visit ")
        assertEquals(original.copy(description = "Market visit"), draft.edited)
        for (invalid in listOf("2027-01-02", "2026-11-30", "2026-12-32", "2026-12-1", "")) {
            editor.editDate(invalid)
            assertEquals(setOf(Field.Date), draft.errors.keys)
            assertNull(draft.edited)
        }
        editor.editDate("2026-12-31")
        assertEquals("2026-12-31", draft.edited?.date)
        editor.editDate(original.date)
        assertEquals(original.date, draft.edited?.date)
        editor.clear()

        val month = Fixture.example(source, "stream")
        for ((period, expected) in listOf(
            "2026-12" to "2026-12-24", "2024-02" to "2024-02-29",
            "2026-02" to "2026-02-28", "2027-01" to "2027-01-01",
        )) {
            editor.add(month.copy(period = period), Locale.GERMANY)
            assertEquals(expected, draft.date)
            assertEquals("expense", draft.direction)
            assertFalse(draft.changed)
            assertNull(draft.account)
            assertEquals(setOf(Field.Amount, Field.Description), draft.errors.keys)
            editor.editAmount("50,20")
            editor.editDescription("🍐".repeat(500))
            assertTrue(draft.errors.isEmpty())
            editor.localize(Locale.US)
            assertEquals("50.20", draft.rawAmount)
            assertEquals(5020L, draft.amount)
            editor.editDate("2026-11-30")
            assertEquals(setOf(Field.Date), draft.errors.keys)
            editor.clear()
        }
    }

    @Test
    fun onlyCompatibleOwnerChoicesAreValid() {
        val month = Fixture.example(source, "five_rows")
        editor.open(month, 205L, Locale.US)
        editor.editDescription("Import")
        assertEquals("unassigned", draft.edited?.direction)
        assertTrue(draft.categories.isEmpty())
        val salary = month.entries.single { it.direction == "income" }.category!!
        editor.chooseDirection("income")
        assertEquals(listOf(salary), draft.categories)
        editor.chooseCategory(salary)
        assertEquals(salary, draft.edited?.category)
        editor.chooseDirection("expense")
        assertNull(draft.category)
        assertFalse(salary in draft.shortcuts)
        editor.chooseCategory(salary)
        editor.chooseAccount(Account(900, "Foreign"))
        editor.editDescription("a".repeat(501))
        editor.editAmount("0.001")
        assertEquals(setOf(Field.Amount, Field.Description, Field.Account, Field.Category), draft.errors.keys)
        assertNull(draft.edited)
        editor.edit("Lunch", 505)
        editor.chooseAccount(null)
        editor.chooseCategory(draft.shortcuts.first())
        val before = draft
        editor.refreshChoices(month.copy(ownerId = 9, entries = emptyList()))
        assertEquals(before, draft)
        editor.refreshChoices(month.copy(choices = Choices(emptyList(), emptyList(), emptyList())))
        assertEquals(setOf(Field.Category), draft.errors.keys)
        assertEquals(before.category, draft.category)
        editor.chooseCategory(null)
        assertNull(draft.edited!!.account)
        assertEquals("expense", draft.edited!!.direction)
        editor.clear()
        editor.open(Fixture.example(source, "stream"), 12001L, Locale.US)
        assertEquals(6, draft.shortcuts.size)
        assertEquals("Checking", draft.account?.name)
        editor.chooseAccount(null)
        assertTrue(draft.changed)
        editor.chooseAccount(draft.original!!.account)
        assertFalse(draft.changed)
        editor.editDescription("   ")
        assertEquals(setOf(Field.Description), draft.errors.keys)
    }
}
