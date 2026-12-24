package ca.scorptech.nyx

import ca.scorptech.nyx.designsystem.DisplayFormat
import ca.scorptech.nyx.feature.insights.spendingEntries
import ca.scorptech.nyx.month.*
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class BudgetTest {
    @Test
    fun budgetResolvesExternalEntries() {
        val source = checkNotNull(javaClass.getResourceAsStream("/" + Fixture.ASSET))
            .bufferedReader().use { it.readText() }
        val format = DisplayFormat(Locale.US)
        val stream = Fixture.example(source, "stream")
        assertEquals("$1,011 left", format.remaining(stream.budgets.left))
        assertEquals("66.3% used", format.budgetUsage(stream.budgets))
        val transport = stream.budgets.lines.single { it.category.name == "Transport" }
        assertEquals("$40 over", format.remaining(transport.remaining))
        assertEquals(transport.entryIds.toSet(), stream.budgetEntries(transport).map { it.id }.toSet())
        assertEquals("No category budgets", format.budgetUsage(Fixture.example(source, "empty_month").budgets))

        val december = Fixture.example(source, "cross_month")
        val unspent = december.budgets.lines.single()
        assertEquals("$45 left", format.remaining(unspent.remaining))
        assertTrue(december.budgetEntries(unspent).isEmpty())
        val purchase = december.spendingEntries(unspent.category.id).single()
        val january = Fixture.example(source, "absent_month")
        val food = january.budgets.lines.single()
        assertEquals("$0 left", format.remaining(january.budgets.left))
        assertEquals("100% used", format.budgetUsage(january.budgets))
        assertEquals(listOf(purchase), january.budgetEntries(food))
        assertTrue(january.activityGroups().isEmpty())
        assertTrue(january.spendingEntries(food.category.id).isEmpty())
        assertNull(january.monthId)

        val local = purchase.copy(id = 303, assignedPeriod = january.period, date = "2027-01-02")
        val mixed = january.copy(entries = listOf(local, local.copy(id = 304, direction = "income"),
            local.copy(id = 305, date = "2026-12-31"), local.copy(id = 306, category = null),
            local.copy(id = 307)))
        assertEquals(listOf(local, purchase), mixed.budgetEntries(food.copy(entryIds = (302L..306L).toList())))
    }
}
