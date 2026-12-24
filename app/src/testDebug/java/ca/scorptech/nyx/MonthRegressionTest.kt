package ca.scorptech.nyx

import ca.scorptech.nyx.feature.editor.SaveRequest
import ca.scorptech.nyx.feature.insights.focus
import ca.scorptech.nyx.month.*
import java.time.LocalDate
import java.time.YearMonth
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MonthRegressionTest {
    private fun resource(name: String) = checkNotNull(javaClass.getResourceAsStream("/$name"))
        .bufferedReader().use { it.readText() }

    @Test
    fun fullMonthRegressionMatchesFixture() = runTest {
        val december = Fixture.load(null, resource(Fixture.ASSET)).month
        val stream = resource("stream.json")
        val months = Json.parseToJsonElement(stream).jsonObject.getValue("months").jsonObject
        val ledger = FixtureLedger(months.keys.map {
            if (it == december.period) december else historicalMonth(december, YearMonth.parse(it), stream)
        })
        val other = FixtureLedger(listOf(december.copy(ownerId = 2L, entries = emptyList())))
        val writes = mutableListOf<SaveRequest>()
        val delayed = mutableListOf<Continuation<Unit>>()
        var holdReads = false
        val server = object : MonthRepository {
            override suspend fun read(ownerId: Long, period: YearMonth, today: LocalDate): Month {
                val result = (if (ownerId == 1L) ledger else other).read(ownerId, period, today)
                // Deliver the captured reply even after the request has been cancelled.
                if (holdReads) suspendCoroutine<Unit> { delayed.add(it) }
                return result
            }

            override suspend fun save(ownerId: Long, request: SaveRequest) =
                ledger.save(ownerId, request).also { writes.add(request) }
        }
        val model = MonthViewModel(1L, Fixture.fixedClock, server, StandardTestDispatcher(testScheduler))
        val shell = model.shell
        fun loaded(): Month {
            val state = checkNotNull(model.state.value)
            assertEquals(LoadStatus.Ready, state.status)
            return checkNotNull(state.snapshot)
        }
        fun verify(period: String) {
            val month = loaded()
            val fixture = months.getValue(period).jsonObject
            val expected = fixture.getValue("expected").jsonObject
            fun value(key: String) = expected.getValue(key).jsonPrimitive.long
            assertEquals(period, month.period)
            assertEquals(fixture.getValue("rows").jsonArray.map { it.jsonObject.getValue("id").jsonPrimitive.long }.sorted(),
                month.entries.map { it.id }.sorted())
            assertEquals(value("income"), month.summary.income)
            assertEquals(value("expenses"), month.summary.expenses)
            assertEquals(value("net"), month.summary.net)
            assertEquals(value("net"), month.summary.daily.last().closing)
            assertEquals(value("expenses"), month.spending.total)
            assertEquals(expected.getValue("amounts").jsonObject.mapValues { it.value.jsonPrimitive.long },
                month.spending.buckets.associate { it.category!!.name to it.amount })
            assertEquals(value("covered"), month.budgets.covered)
            assertEquals(value("left"), month.budgets.left)
            assertEquals(300000L, month.budgets.allocated)
        }

        model.foreground()
        runCurrent()
        assertEquals(Tab.Balance, shell.tab.value)
        verify("2026-12")
        shell.select(Tab.Activity)
        model.openEntry(12001L)
        shell.editor.edit("Groceries", 5020L)
        model.save()
        runCurrent()
        val saved = loaded()
        assertNull(shell.editor.draft.value)
        assertEquals(5020L, saved.entries.single { it.id == 12001L }.amount)
        assertEquals(165500L, saved.summary.net)
        assertEquals(165500L, saved.summary.daily.last().closing)
        shell.select(Tab.Insights)
        assertEquals("Housing", saved.spending.focus(null)?.category?.name)
        assertEquals(254500L, saved.spending.total)
        val food = saved.budgets.lines.single { it.category.name == "Food" }
        shell.insights.choose(food.category.id)
        assertEquals(52500L, saved.spending.focus(shell.insights.choice)?.amount)
        assertEquals(52500L, food.spent)
        assertEquals(199400L, saved.budgets.covered)
        assertEquals(100600L, saved.budgets.left)

        // Select October before November responds, then receive November last.
        holdReads = true
        repeat(2) {
            model.step(-1)
            runCurrent()
            assertNull(model.state.value!!.snapshot)
        }
        assertEquals(2, delayed.size)
        delayed.removeAt(1).resume(Unit)
        runCurrent()
        verify("2026-10")
        delayed.removeAt(0).resume(Unit)
        runCurrent()
        verify("2026-10")
        assertEquals(food.category.id, shell.insights.choice)
        holdReads = false
        model.step(1)
        runCurrent()
        verify("2026-11")

        shell.select(Tab.Activity)
        model.openEntry(11001L)
        shell.editor.edit("November draft", 5300L)
        val draft = checkNotNull(shell.editor.draft.value)
        model.foreground()
        runCurrent()
        assertEquals(draft, shell.editor.draft.value)
        assertEquals("2026-11", loaded().period)
        holdReads = true
        model.refresh()
        runCurrent()
        holdReads = false
        model.changeOwner(2L)
        assertNull(model.state.value!!.snapshot)
        assertNull(shell.editor.draft.value)
        runCurrent()
        delayed.single().resume(Unit)
        runCurrent()
        assertEquals(2L, loaded().ownerId)
        assertTrue(loaded().entries.isEmpty())
        assertEquals(Tab.Balance, shell.tab.value)
        assertNull(shell.insights.choice)
        assertNull(shell.editor.draft.value)
        model.changeOwner(1L)
        runCurrent()
        assertEquals(saved, loaded())
        assertNull(shell.editor.draft.value)
        assertEquals(1, writes.size)
    }
}
