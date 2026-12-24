package ca.scorptech.nyx

import android.content.Intent
import ca.scorptech.nyx.access.PhoneAccess
import ca.scorptech.nyx.designsystem.DisplayFormat
import ca.scorptech.nyx.feature.insights.*
import ca.scorptech.nyx.month.*
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import kotlinx.serialization.json.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReadOnlyInsightsTest {
    private val json = Json { ignoreUnknownKeys = true }
    private val examples = json.parseToJsonElement(
        checkNotNull(javaClass.getResourceAsStream("/mobile-v1.json")).bufferedReader().use { it.readText() }
    ).jsonObject.getValue("examples").jsonObject

    private fun snapshot(name: String) = json.decodeFromJsonElement<Month>(
        examples.getValue(name).jsonObject.getValue("response").jsonObject.getValue("body")
    )

    private val account = object : PhoneAccess {
        override val hasGrant = true
        override fun signIn(launch: (Intent) -> Unit) = error("Already authorized")
        override suspend fun complete(data: Intent?) = error("Already authorized")
        override suspend fun signOut() = true
        override fun close() = Unit
    }

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun readOnlyInsightsUseSnapshot() = runTest {
        val stream = snapshot("stream")
        assertEquals("Housing", stream.spending.focus(null)?.label)
        val travel = stream.spending.buckets.single { it.label == "Travel" }
        assertEquals("8%", stream.spending.share(travel.amount))
        assertEquals("Flight to Lisbon", stream.spendingEntries(travel.key).single().description)
        assertEquals(101100L, stream.budgets.left)
        assertEquals(-4000L, stream.budgets.lines.single { it.category.name == "Transport" }.remaining)
        crossMonthDrillDowns()
        zeroSpendChoiceResetsOnlyWhenRemovedFromCatalog()
        goalsUseServerProgressAndBasis()
    }

    private fun TestScope.crossMonthDrillDowns() {
        val december = snapshot("cross_month")
        val january = snapshot("absent_month")
        var response = december
        val phone = PhoneModel(account, read = { owner, period, today ->
            assertEquals(response.period, period.toString())
            assertEquals(response.today, today.toString())
            if (response === january) assertEquals(december.ownerId, owner)
            response
        }, elapsed = { 0L }, currentDate = { LocalDate.parse(response.today) })
        phone.unlocked(true)
        runCurrent()
        val shell = phone.shell
        shell.select(Tab.Insights)
        val state = shell.insights
        val food = checkNotNull(phone.month).spending.focus(state.choice)!!
        assertEquals("Food", food.label)
        state.choose(food.key)
        state.split = true
        state.detail = food.key
        val purchase = december.spendingEntries(checkNotNull(state.detail)).single()
        assertEquals(302L, purchase.id)
        assertEquals("2027-01-01", purchase.date)
        assertEquals(december.period, purchase.assignedPeriod)
        assertTrue(december.budgetEntries(december.budgets.lines.single()).isEmpty())

        response = january
        phone.step(1)
        runCurrent()
        assertSame(january, phone.month)
        assertSame(state, phone.shell.insights)
        assertEquals(food.key, state.choice)
        assertEquals(food.key, state.detail)
        assertEquals(food.copy(amount = 0), january.spending.focus(state.choice))
        assertNull(january.spending.share(0))
        assertTrue(january.spendingEntries(food.key).isEmpty())
        shell.back()
        assertNull(state.detail)
        assertTrue(state.split)
        shell.back()
        assertFalse(state.split)
        shell.showBudgets()
        shell.budgetCategory = food.key
        val line = january.budgets.lines.single { it.category.id == shell.budgetCategory }
        assertEquals(listOf(purchase), january.budgetEntries(line))
        assertEquals(0L, line.remaining)
        assertTrue(january.entries.isEmpty())
        shell.back()
        shell.back()
        assertEquals(Tab.Insights, shell.tab.value)
        assertEquals(food.key, state.choice)
        assertNull(shell.editor.draft.value)
    }

    private fun TestScope.zeroSpendChoiceResetsOnlyWhenRemovedFromCatalog() {
        val month = snapshot("five_rows")
        var response = month
        val phone = PhoneModel(account, read = { _, _, _ -> response },
            elapsed = { 0L }, currentDate = { LocalDate.parse(month.today) })
        phone.unlocked(true)
        runCurrent()
        phone.shell.select(Tab.Insights)
        val state = phone.shell.insights
        val other = month.spending.options().single { it.label == "Other" }
        state.choose(other.key)
        state.detail = other.key
        phone.refresh()
        runCurrent()
        assertEquals(other.key, state.choice)
        assertEquals("0%", month.spending.share(other.amount))
        assertEquals(204L, month.spendingEntries(0).single().id)

        response = month.copy(spending = month.spending.copy(
            categories = month.spending.categories.filterNot { it.id == other.key }
        ))
        phone.refresh()
        runCurrent()
        assertSame(response, phone.month)
        assertNull(state.choice)
        assertNull(state.detail)
        assertEquals("Food", response.spending.focus(state.choice)?.label)
    }

    private fun goalsUseServerProgressAndBasis() {
        val month = snapshot("five_rows")
        val format = DisplayFormat(Locale.US)
        val (cap, reserve) = month.goals.reversed().sortedWith(goalOrder)
        assertEquals("December 2026", cap.periodLabel(format, month.period))
        assertEquals(12525L, cap.progress)
        assertEquals("To date", reserve.periodLabel(format, month.period))
        assertEquals(10000L, reserve.progress)
        val debt = reserve.copy(id = 23, kind = "debt", name = "Car", target = 0)
        assertNull(debt.fraction)
        assertEquals("To date", debt.periodLabel(format, "2027-01"))
        assertTrue(snapshot("empty_month").goals.isEmpty())
    }
}
