package ca.scorptech.nyx

import ca.scorptech.nyx.feature.editor.*
import ca.scorptech.nyx.feature.editor.SaveResult.Failure
import ca.scorptech.nyx.feature.insights.focus
import ca.scorptech.nyx.feature.insights.spendingEntries
import ca.scorptech.nyx.month.*
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SaveTest {
    private val source = checkNotNull(javaClass.getResourceAsStream("/" + Fixture.ASSET))
        .bufferedReader().use { it.readText() }
    private val stream = Fixture.example(source, "stream")
    private val groceries = stream.entries.single { it.id == 12001L }

    private class Server(vararg seed: Month) : MonthRepository {
        val ledger = FixtureLedger(seed.toList())
        var otherOwner: FixtureLedger? = null
        val reads = mutableListOf<String>()
        val writes = mutableListOf<SaveRequest>()
        var dropReply = false
        var offline = false
        var reject: SaveResult? = null
        var renewed = false
        var renewals = 0

        override suspend fun read(ownerId: Long, period: YearMonth, today: LocalDate): Month {
            reads += period.toString()
            if (offline) throw IOException()
            if (ownerId == 2L) return checkNotNull(otherOwner).read(ownerId, period, today)
            return ledger.read(ownerId, period, today)
        }

        override suspend fun save(ownerId: Long, request: SaveRequest): SaveResult {
            writes += request
            reject?.let { reject = null; return it }
            val receipt = ledger.save(ownerId, request)
            if (dropReply) {
                dropReply = false
                throw IOException()
            }
            return receipt
        }

        override suspend fun renew(ownerId: Long): Boolean {
            renewals++
            return renewed
        }
    }

    private fun TestScope.launchModel(server: Server, owner: Long = 1): MonthViewModel {
        val model = MonthViewModel(owner, Fixture.fixedClock, server, StandardTestDispatcher(testScheduler), Tab.Activity)
        model.foreground()
        runCurrent()
        assertEquals(LoadStatus.Ready, model.state.value!!.status)
        return model
    }

    @Test
    fun deleteUsesSavedVersion() = runTest {
        val server = Server(stream)
        val model = launchModel(server)
        val editor = model.shell.editor
        editor.open(model.state.value!!.snapshot!!, groceries.id, Locale.US)
        editor.edit("Draft purchase", 5020L)
        val edited = editor.draft.value!!
        editor.askDelete()
        assertTrue(editor.draft.value!!.confirmingDelete)
        assertEquals(groceries, editor.draft.value!!.original)
        model.save()
        editor.keep()
        model.delete()
        runCurrent()
        assertEquals(edited, editor.draft.value)
        assertTrue(server.writes.isEmpty())

        // Even an invalid draft must never contribute fields to the deletion.
        editor.editAmount("0")
        editor.askDelete()
        assertNull(editor.beginDelete(2L))
        server.dropReply = true
        model.delete()
        model.delete()
        runCurrent()
        val request = server.writes.single() as SaveRequest.Delete
        assertTrue(request.key.isNotBlank())
        assertEquals(SaveRequest.Delete(request.key, groceries.id, groceries.version), request)
        assertEquals(Failure.Unconfirmed, editor.draft.value!!.failure)
        assertSame(request, editor.draft.value!!.pending)
        assertEquals(1, server.reads.size)
        editor.editDescription("Another change")
        model.save()
        runCurrent()
        assertEquals("Draft purchase", editor.draft.value!!.description)
        assertEquals(1, server.writes.size)
        assertEquals(Failure.KeyMismatch, server.ledger.save(1, request.copy(entryId = 12002L)))
        assertEquals(Failure.Denied, server.ledger.save(2, request))

        server.offline = true
        model.delete()
        model.delete()
        runCurrent()
        assertEquals(2, server.writes.size)
        assertSame(request, server.writes.last())
        assertNull(editor.draft.value)
        assertEquals(ConfirmedChange.Deleted, model.state.value!!.awaitingRead)
        assertEquals(LoadStatus.Stale, model.state.value!!.status)
        assertEquals(2, server.reads.size)
        server.offline = false
        model.refresh()
        runCurrent()
        assertEquals(2, server.writes.size)
        assertEquals(List(3) { stream.period }, server.reads)
        assertEquals(Tab.Activity, model.shell.tab.value)
        assertNull(model.state.value!!.awaitingRead)
        val month = model.state.value!!.snapshot!!
        assertEquals(stream.entries.filterNot { it.id == groceries.id }, month.entries)
        assertEquals(249480L, month.summary.expenses)
        assertEquals(170520L, month.summary.net)
        assertEquals(170520L, month.summary.daily.last().closing)
        assertEquals(249480L, month.spending.total)
        assertEquals(47480L, month.spending.focus(16L)!!.amount)
        assertEquals(194380L, month.budgets.covered)
        assertEquals(105620L, month.budgets.left)
        assertNull(server.ledger.learnedCategory("Draft purchase"))
    }

    @Test
    fun webChangesBlockDeletionAndNeverCreateAReplacement() = runTest {
        for (missing in listOf(false, true)) {
            val server = Server(stream)
            val model = launchModel(server)
            val editor = model.shell.editor
            model.openEntry(groceries.id)
            editor.editDescription("Phone draft")
            editor.askDelete()
            val web = if (missing) SaveRequest.Delete("web", groceries.id, groceries.version)
                else SaveRequest.Edit("web", groceries.id, groceries.version, description = "Web purchase")
            assertTrue(server.ledger.save(1, web) is SaveResult.Receipt)
            model.delete()
            runCurrent()
            assertEquals(if (missing) Failure.Missing else Failure.Changed, editor.draft.value!!.failure)
            assertEquals("Phone draft", editor.draft.value!!.description)
            assertNull(editor.draft.value!!.pending)
            editor.askDelete()
            model.delete()
            model.save()
            runCurrent()
            assertTrue(server.writes.single() is SaveRequest.Delete)
            editor.clear()
            model.refresh()
            runCurrent()
            val rows = model.state.value!!.snapshot!!.entries
            assertEquals(if (missing) 29 else 30, rows.size)
            assertEquals(if (missing) null else "Web purchase", rows.find { it.id == groceries.id }?.description)
            assertFalse(rows.any { it.description == "Phone draft" })
        }
    }

    @Test
    fun deleteFromBudgetDetailRefreshesTheOriginAndPreservesLearning() = runTest {
        val december = Fixture.example(source, "cross_month")
        val january = Fixture.example(source, "absent_month")
        val server = Server(december, january)
        val model = launchModel(server, december.ownerId)
        model.step(1)
        runCurrent()
        model.shell.showBudgets()
        model.shell.budgetCategory = 1L
        model.openEntry(302L)
        model.shell.editor.askDelete()
        model.delete()
        runCurrent()
        val request = server.writes.single() as SaveRequest.Delete
        val replay = server.ledger.save(december.ownerId, request) as SaveResult.Receipt
        assertNull(replay.version)
        assertEquals(setOf(december.period, january.period), replay.affectedPeriods)
        assertEquals(listOf(december.period, january.period, january.period), server.reads)
        assertEquals(1L, model.shell.budgetCategory)
        val budget = model.state.value!!.snapshot!!
        assertEquals(january.period, budget.period)
        assertEquals(0L, budget.budgets.covered)
        assertTrue(budget.extraBudgetEntries.isEmpty())

        val ledger = FixtureLedger(listOf(stream))
        val edit = SaveRequest.Edit("learn", groceries.id, groceries.version, category = ChoiceChange(25L))
        val learned = ledger.save(1, edit) as SaveResult.Receipt
        val delete = SaveRequest.Delete("remove", groceries.id, checkNotNull(learned.version))
        assertTrue(ledger.save(1, delete) is SaveResult.Receipt)
        assertEquals(25L, ledger.learnedCategory("Groceries"))
    }

    @Test
    fun unconfirmedSaveReusesOriginalKey() = runTest {
        val server = Server(stream)
        val model = launchModel(server)
        val editor = model.shell.editor
        editor.open(model.state.value!!.snapshot!!, groceries.id, Locale.US)
        editor.editAmount("50.20")
        server.dropReply = true
        model.save()
        model.save()
        assertTrue(editor.draft.value!!.saving)
        runCurrent()
        val edit = server.writes.single() as SaveRequest.Edit
        assertEquals(SaveRequest.Edit(edit.key, groceries.id, groceries.version, amount = 5020L), edit)
        assertTrue(edit.key.isNotBlank())
        assertEquals(Failure.Unconfirmed, editor.draft.value!!.failure)
        editor.editAmount("60")
        editor.chooseCategory(null)
        assertEquals("50.20", editor.draft.value!!.rawAmount)
        assertEquals(groceries.category, editor.draft.value!!.category)
        assertEquals(166000L, model.state.value!!.snapshot!!.summary.net)
        assertEquals(1, server.reads.size)
        assertEquals(Failure.KeyMismatch, server.ledger.save(1, edit.copy(amount = 9000L)))

        server.offline = true
        model.save()
        model.save()
        runCurrent()
        assertEquals(2, server.writes.size)
        assertSame(edit, server.writes.last())
        assertNull(editor.draft.value)
        assertTrue(model.state.value!!.savedAwaitingRead)
        assertEquals(LoadStatus.Stale, model.state.value!!.status)
        assertEquals(2, server.reads.size)
        server.offline = false
        model.refresh()
        runCurrent()
        val month = model.state.value!!.snapshot!!
        assertFalse(model.state.value!!.savedAwaitingRead)
        assertEquals(30, month.entries.size)
        assertEquals(5020L, month.entries.single { it.id == groceries.id }.amount)
        assertEquals(420000L, month.summary.income)
        assertEquals(254500L, month.summary.expenses)
        assertEquals(165500L, month.summary.net)
        assertEquals(165500L, month.summary.daily.last().closing)
        assertEquals(254500L, month.spending.total)
        val food = month.spending.focus(16L)!!
        assertEquals(52500L, food.amount)
        assertEquals(food.amount, month.spendingEntries(16L).sumOf { it.amount })
        assertEquals(199400L, month.budgets.covered)
        assertEquals(100600L, month.budgets.left)
        assertEquals(7500L, month.budgets.lines.single { it.category.id == 16L }.remaining)
        assertNull(server.ledger.learnedCategory("Groceries"))
        Tab.entries.forEach { model.shell.select(it) }
        runCurrent()
        assertEquals(3, server.reads.size)
        assertEquals(2, server.writes.size)
    }

    @Test
    fun firstAddSurvivesOfflineAndLostReceiptWithoutReplayOnLaunch() = runTest {
        val empty = stream.copy(monthId = null, entries = emptyList())
        val server = Server(empty)
        val model = launchModel(server)
        val editor = model.shell.editor
        editor.add(model.state.value!!.snapshot!!, Locale.US)
        editor.edit("  Lunch  ", 1500)
        editor.chooseCategory(groceries.category)
        server.offline = true
        model.refresh()
        runCurrent()
        model.save()
        runCurrent()
        assertTrue(server.writes.isEmpty())
        assertEquals("  Lunch  ", editor.draft.value!!.description)
        server.offline = false
        model.refresh()
        runCurrent()
        assertNull(model.state.value!!.snapshot!!.monthId)
        server.dropReply = true
        model.save()
        runCurrent()
        val add = server.writes.single() as SaveRequest.Add
        assertEquals(SaveRequest.Add(add.key, stream.period, stream.today, "Lunch", 1500L, "expense", 16L, null), add)
        val restarted = launchModel(server)
        assertNull(restarted.shell.editor.draft.value)
        assertEquals(1, server.writes.size)
        val created = restarted.state.value!!.snapshot!!
        assertNotNull(created.monthId)
        assertEquals("Lunch", created.entries.single().description)
        assertNull(server.ledger.learnedCategory("Lunch"))
        model.save()
        runCurrent()
        assertSame(add, server.writes.last())
        assertEquals(created, model.state.value!!.snapshot)
    }

    @Test
    fun rejectionAllowsCorrectionButConflictCannotOverwriteWebRow() = runTest {
        val server = Server(stream)
        val model = launchModel(server)
        val editor = model.shell.editor
        editor.open(stream, groceries.id, Locale.US)
        editor.editDescription("Tentative")
        server.reject = SaveResult.Invalid(mapOf(Field.Description to "Check the description."))
        model.save()
        runCurrent()
        val rejected = server.writes.single()
        assertEquals("Tentative", editor.draft.value!!.description)
        assertTrue(Field.Description in editor.draft.value!!.errors)
        assertNull(editor.draft.value!!.pending)
        editor.editDescription("Market lunch")
        editor.chooseCategory(stream.spending.categories.single { it.id == 25L })
        editor.chooseAccount(null)
        model.save()
        runCurrent()
        val corrected = server.writes.last() as SaveRequest.Edit
        assertNotEquals(rejected.key, corrected.key)
        assertEquals(ChoiceChange(null), corrected.account)
        assertNull(corrected.amount)
        assertEquals(25L, server.ledger.learnedCategory("Market lunch"))
        assertNull(server.ledger.learnedCategory("Groceries"))
        model.openEntry(groceries.id)
        val updated = editor.draft.value!!.original!!
        assertNull(updated.account)
        assertNotEquals(groceries.version, updated.version)
        editor.editDescription("Phone")
        val web = SaveRequest.Edit("web", updated.id, updated.version, description = "Web")
        assertTrue(server.ledger.save(1L, web) is SaveResult.Receipt)
        model.save()
        runCurrent()
        assertEquals(Failure.Changed, editor.draft.value!!.failure)
        assertEquals("Phone", editor.draft.value!!.description)
        model.save()
        runCurrent()
        assertEquals(3, server.writes.size)
        editor.clear()
        model.refresh()
        runCurrent()
        assertEquals("Web", model.state.value!!.snapshot!!.entries.single { it.id == updated.id }.description)
    }

    @Test
    fun expiredSaveRestoresOnlyForVerifiedOwner() = runTest {
        for (owner in listOf(1L, 2L)) {
            val server = Server(stream)
            server.otherOwner = FixtureLedger(listOf(stream.copy(ownerId = 2L, entries = emptyList())))
            val model = launchModel(server)
            model.openEntry(groceries.id)
            model.shell.editor.editDescription("Draft")
            server.reject = Failure.Expired
            model.save()
            runCurrent()
            assertNull(model.state.value)
            assertNull(model.shell.editor.draft.value)
            assertTrue(model.needsAuthorization)
            assertEquals(1, server.renewals)
            model.changeOwner(owner)
            runCurrent()
            assertEquals(1, server.writes.size)
            if (owner == 1L) {
                assertEquals("Draft", model.shell.editor.draft.value!!.description)
                assertSame(server.writes.single(), model.shell.editor.draft.value!!.pending)
                model.save()
                runCurrent()
                assertSame(server.writes.first(), server.writes[1])
                assertNull(model.shell.editor.draft.value)
            } else {
                assertNull(model.shell.editor.draft.value)
                val other = model.state.value!!.snapshot!!
                assertEquals(owner, other.ownerId)
                assertTrue(other.entries.isEmpty())
                assertEquals(Tab.Balance, model.shell.tab.value)
                model.changeOwner(1L)
                runCurrent()
                assertNull(model.shell.editor.draft.value)
            }
        }
    }

    @Test
    fun saveInvalidatesPreloadedBudgetInAnotherMonth() = runTest {
        val december = Fixture.example(source, "cross_month")
        val january = Fixture.example(source, "absent_month")
        val server = Server(december, january)
        val model = MonthViewModel(december.ownerId, Fixture.fixedClock, server,
            StandardTestDispatcher(testScheduler), preloadNeighbors = true)
        model.foreground()
        runCurrent()
        assertEquals(listOf(december.period, january.period), server.reads)
        model.openEntry(302L)
        model.shell.editor.edit("Market", 5000)
        model.save()
        runCurrent()
        assertEquals(1, server.writes.size)
        assertEquals(listOf(december.period, january.period, december.period, january.period), server.reads)
        model.step(1)
        val preview = checkNotNull(model.state.value!!.snapshot)
        assertEquals(january.period, preview.period)
        assertTrue(preview.entries.isEmpty())
        assertEquals(5000L, preview.budgets.covered)
        runCurrent()
        assertEquals(LoadStatus.Ready, model.state.value!!.status)
        assertEquals(5000L, model.state.value!!.snapshot!!.budgets.covered)
    }

    @Test
    fun crossMonthEditReloadsOnlyBudgetOriginAndPreservesEmptySelection() = runTest {
        val december = Fixture.example(source, "cross_month")
        val january = Fixture.example(source, "absent_month")
        val server = Server(december, january)
        val model = launchModel(server, december.ownerId)
        model.step(1)
        runCurrent()
        model.shell.showBudgets()
        model.shell.budgetCategory = 1L
        model.openEntry(302L)
        model.shell.editor.edit("Market", 5000)
        server.reject = Failure.Expired
        server.renewed = true
        model.save()
        runCurrent()
        assertEquals(1, server.renewals)
        assertSame(server.writes.first(), server.writes[1])
        assertNull((server.writes.last() as SaveRequest.Edit).date)
        assertEquals(listOf(december.period, january.period, january.period), server.reads)
        assertEquals(january.period, model.state.value!!.period.toString())
        assertEquals(1L, model.shell.budgetCategory)
        val budget = model.state.value!!.snapshot!!
        assertEquals(5000L, budget.budgets.covered)
        assertTrue(budget.entries.isEmpty())
        assertEquals(5000L, budget.extraBudgetEntries.single().amount)
        model.shell.select(Tab.Insights)
        model.step(-1)
        runCurrent()
        model.shell.insights.choose(1L)
        model.shell.insights.detail = 1L
        model.openEntry(302L)
        model.shell.editor.chooseCategory(null)
        model.save()
        runCurrent()
        assertEquals(1L, model.shell.insights.choice)
        assertEquals(1L, model.shell.insights.detail)
        assertEquals(0L, model.state.value!!.snapshot!!.spending.focus(1L)!!.amount)
        assertEquals(45000L, model.state.value!!.snapshot!!.summary.net)
    }
}
