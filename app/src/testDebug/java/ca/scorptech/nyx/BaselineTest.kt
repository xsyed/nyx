package ca.scorptech.nyx

import ca.scorptech.nyx.designsystem.DisplayFormat
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class BaselineTest {
    @Test
    fun baselineUsesSyntheticData() {
        val source = checkNotNull(javaClass.getResourceAsStream("/" + Fixture.ASSET))
            .bufferedReader().use { it.readText() }
        val baseline = Fixture.load(null, source)
        assertEquals(Tab.Balance, baseline.start)
        val month = baseline.month
        assertEquals(1L, month.ownerId)
        assertEquals("2026-12", month.period)
        assertEquals("2026-12-24", LocalDate.now(baseline.clock).toString())
        assertEquals(30, month.entries.size)
        assertEquals(listOf(12003L, 12002L, 12001L), month.entries.take(3).map { it.id })
        assertEquals(4520L, month.entries.single { it.id == 12001L }.amount)
        assertEquals(166000L, month.summary.net)
        assertEquals(month.summary.net, month.summary.daily.last().closing)
        assertEquals(198900L, month.budgets.covered)
        assertEquals(300000L, month.budgets.allocated)
        assertEquals(101100L, month.budgets.left)
        assertEquals("Housing", month.spending.buckets.maxBy { it.amount }.category?.name)
        assertEquals("$1,660.00", DisplayFormat(baseline.locale).money(month.summary.net, cents = true))

        val starts = mapOf(
            "balance" to Tab.Balance, "activity" to Tab.Activity, "housing" to Tab.Insights,
            "privacy" to null, "unknown" to null,
        )
        starts.forEach { (name, expected) ->
            val fresh = Fixture.load(name, source)
            assertEquals(expected, fresh.start)
            assertNotSame(month, fresh.month)
            assertEquals(month, fresh.month)
            assertEquals(baseline.clock, fresh.clock)
            assertEquals(Locale.US, fresh.locale)
        }
    }
}
