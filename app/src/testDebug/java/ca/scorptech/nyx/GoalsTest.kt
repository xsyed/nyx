package ca.scorptech.nyx

import ca.scorptech.nyx.designsystem.DisplayFormat
import ca.scorptech.nyx.feature.insights.*
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class GoalsTest {
    @Test
    fun goalsOrderAndLabelPeriods() {
        val source = checkNotNull(javaClass.getResourceAsStream("/" + Fixture.ASSET))
            .bufferedReader().use { it.readText() }
        val snapshot = Fixture.example(source, "five_rows")
        val format = DisplayFormat(Locale.US)
        val (food, reserve) = snapshot.goals
        assertEquals(12525L, food.progress)
        assertEquals(0.62625, checkNotNull(food.fraction), .000001)
        assertEquals("December 2026", food.periodLabel(format, snapshot.period))
        assertEquals("To date", reserve.periodLabel(format, snapshot.period))
        val earlier = food.copy(id = 23, name = "Zoo", deadline = "2026-12-01")
        val tied = food.copy(id = 24, name = "Coffee")
        val debt = reserve.copy(id = 25, kind = "debt", name = "Car", target = 0)
        assertEquals(listOf(earlier, tied, food, debt, reserve),
            listOf(reserve, food, earlier, debt, tied).sortedWith(goalOrder))
        assertNull(debt.fraction)
        assertEquals("To date", debt.periodLabel(format, snapshot.period))
        assertEquals(0.0, checkNotNull(food.copy(progress = 0).fraction), 0.0)
        assertTrue(Fixture.example(source, "empty_month").goals.isEmpty())
    }
}
