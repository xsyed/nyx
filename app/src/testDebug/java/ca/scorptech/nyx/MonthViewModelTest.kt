package ca.scorptech.nyx

import ca.scorptech.nyx.month.*
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MonthViewModelTest {
    private class PhoneClock : Clock() {
        var now: Instant = Instant.parse("2027-01-01T02:00:00Z")
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneOffset.ofHours(-7)
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(now, zone)
    }

    private data class Read(
        val owner: Long,
        val period: YearMonth,
        val today: LocalDate,
        val reply: Continuation<Month>,
    ) {
        fun empty() = Month(
            owner, period.toString(), today.toString(), "2026-11", "2027-02",
            Summary(0, 0, 0, emptyList()), emptyList(), Spending(0, emptyList()), Budgets(0, 0, 0),
        )
    }

    // Deliberately deliver callbacks even after the caller cancels.
    private val reads = mutableListOf<Read>()
    private val repository = MonthRepository { owner, period, today ->
        suspendCoroutine { reads += Read(owner, period, today, it) }
    }
    private val clock = PhoneClock()

    @Test
    fun previewsBothNeighborsAcrossNewYearThenRechecksTheSelectedMonth() = runTest {
        val model = MonthViewModel(1, clock, repository, StandardTestDispatcher(testScheduler),
            preloadNeighbors = true)
        model.foreground()
        runCurrent()
        val december = reads.single()
        val initial = december.empty()
        december.reply.resume(initial)
        runCurrent()
        assertEquals(setOf("2026-11", "2027-01"), reads.drop(1).map { it.period.toString() }.toSet())
        val november = reads.single { it.period.monthValue == 11 }
        val january = reads.single { it.period.monthValue == 1 }
        val preview = november.empty()
        november.reply.resume(preview)
        january.reply.resume(january.empty())
        runCurrent()
        assertSame(initial, model.state.value!!.snapshot)

        model.step(-1)
        assertSame(preview, model.state.value!!.snapshot)
        assertEquals(LoadStatus.Loading, model.state.value!!.status)
        runCurrent()
        val fresh = preview.copy(possibleDuplicateCount = 2)
        reads.last().reply.resume(fresh)
        runCurrent()
        assertSame(fresh, model.state.value!!.snapshot)
        assertEquals(4, reads.size) // November is the lower bound. December is still warm.
        model.step(1)
        assertSame(initial, model.state.value!!.snapshot)
        runCurrent()
        val decemberRefresh = reads.last { it.period == december.period }
        val ahead = reads.last { it.period == january.period }
        assertNotSame(january, ahead)
        decemberRefresh.reply.resumeWithException(IOException())
        runCurrent()
        assertSame(initial, model.state.value!!.snapshot)
        assertEquals(LoadStatus.Stale, model.state.value!!.status)
        model.refresh()
        runCurrent()
        ahead.reply.resume(ahead.empty())
        reads.last().reply.resumeWithException(IOException())
        runCurrent()
        model.step(-1)
        assertNull(model.state.value!!.snapshot)
        model.changeOwner(null)
    }

    @Test
    fun selectingInFlightNeighborJoinsOneReadAndDiscardsCancelledResponses() = runTest {
        val model = MonthViewModel(1, clock, repository, StandardTestDispatcher(testScheduler),
            preloadNeighbors = true)
        model.foreground()
        runCurrent()
        reads.single().reply.resume(reads.single().empty())
        runCurrent()
        val november = reads.single { it.period.monthValue == 11 }
        val january = reads.single { it.period.monthValue == 1 }
        model.step(1)
        runCurrent()
        assertEquals(3, reads.size)
        assertNull(model.state.value!!.snapshot)
        val selected = january.empty()
        january.reply.resume(selected)
        november.reply.resume(november.empty())
        runCurrent()
        assertSame(selected, model.state.value!!.snapshot)
        val february = reads.last()
        assertEquals("2027-02", february.period.toString())
        model.background()
        model.foreground()
        runCurrent()
        val refresh = reads.last()
        refresh.reply.resume(refresh.empty())
        runCurrent()
        val outstanding = reads.takeLast(2)
        february.reply.resume(february.empty())
        runCurrent()
        model.step(1)
        assertNull(model.state.value!!.snapshot)
        runCurrent()
        assertEquals(2, reads.count { it.period == february.period })
        model.changeOwner(2)
        runCurrent()
        for (late in outstanding) {
            late.reply.resume(late.empty())
        }
        runCurrent()
        assertNull(model.state.value!!.snapshot)
        assertEquals(2L, model.state.value!!.ownerId)
        model.changeOwner(null)
        reads.last().reply.resume(reads.last().empty())
        runCurrent()
        assertNull(model.state.value)
    }

    @Test
    fun rejectsWrongOwnerAndYesterdayBeforeShowingAPreview() = runTest {
        val model = MonthViewModel(1, clock, repository, StandardTestDispatcher(testScheduler),
            preloadNeighbors = true)
        model.foreground()
        runCurrent()
        reads.single().reply.resume(reads.single().empty())
        runCurrent()
        val november = reads.single { it.period.monthValue == 11 }
        val january = reads.single { it.period.monthValue == 1 }
        november.reply.resume(november.empty().copy(ownerId = 2))
        january.reply.resume(january.empty())
        runCurrent()
        model.step(-1)
        assertNull(model.state.value!!.snapshot)
        clock.now = Instant.parse("2027-01-01T08:00:00Z")
        model.step(1)
        assertNull(model.state.value!!.snapshot)
        model.changeOwner(null)
    }

    @Test
    fun backStackRetainsMonth() = runTest {
        val model = MonthViewModel(1, clock, repository, StandardTestDispatcher(testScheduler))
        model.foreground()
        runCurrent()
        val launch = reads.single()
        launch.reply.resume(launch.empty())
        runCurrent()
        model.step(-1)
        runCurrent()
        val previous = reads.last()
        assertEquals(YearMonth.of(2026, 11), previous.period)
        val entry = Entry(1, "v1", "2026-11-15", "Lunch", "expense", 1200, null)
        val november = previous.empty().copy(entries = listOf(entry))
        previous.reply.resume(november)
        runCurrent()

        for (tab in listOf(Tab.Activity, Tab.Insights)) {
            model.shell.select(tab)
            assertEquals(tab, model.shell.tab.value)
            model.shell.back()
            runCurrent()
            assertEquals(Tab.Balance, model.shell.tab.value)
            assertEquals(previous.period, model.state.value!!.period)
            assertSame(november, model.state.value!!.snapshot)
            assertEquals(2, reads.size)
        }

        model.openEntry(entry.id)
        model.shell.editor.edit("Private draft", 1500)
        assertNotNull(model.shell.editor.draft.value)
        model.refresh()
        runCurrent()
        val pending = reads.last()
        model.changeOwner(null)
        pending.reply.resume(november)
        model.foreground()
        runCurrent()
        assertNull(model.state.value)
        assertNull(model.shell.editor.draft.value)
        assertEquals(3, reads.size)
    }

    @Test
    fun tabsReuseMonthAndEachRefreshPreservesOpenDraft() = runTest {
        val model = MonthViewModel(1, clock, repository, StandardTestDispatcher(testScheduler))
        model.foreground()
        runCurrent()
        val launch = reads.single()
        val entry = Entry(1, "v1", launch.today.toString(), "Lunch", "expense", 1200, null)
        val initial = launch.empty().copy(entries = listOf(entry))
        launch.reply.resume(initial)
        runCurrent()

        assertEquals(Tab.Balance, model.shell.tab.value)
        model.openEntry(entry.id)
        model.shell.editor.edit(description = "Team lunch", amount = 1525)
        val expected = entry.copy(description = "Team lunch", amount = 1525)
        fun assertDraft() {
            val draft = checkNotNull(model.shell.editor.draft.value)
            assertEquals(launch.owner, draft.ownerId)
            assertEquals(launch.period.toString(), draft.period)
            assertEquals(entry, draft.original)
            assertEquals(expected, draft.edited)
        }

        for (destination in listOf(Tab.Activity, Tab.Insights, Tab.Balance, Tab.Activity)) {
            model.shell.select(destination)
            runCurrent()
            assertEquals(destination, model.shell.tab.value)
            assertSame(initial, model.state.value!!.snapshot)
            assertDraft()
            assertEquals(1, reads.size)
        }

        fun checkRefresh(expectedReads: Int, refresh: () -> Unit) {
            refresh()
            runCurrent()
            assertEquals(expectedReads, reads.size)
            assertEquals(LoadStatus.Loading, model.state.value!!.status)
            assertEquals(Tab.Activity, model.shell.tab.value)
            assertDraft()
            val changed = entry.copy(version = "v$expectedReads", description = "Web edit $expectedReads")
            val refreshed = initial.copy(entries = listOf(changed))
            reads.last().reply.resume(refreshed)
            runCurrent()
            assertEquals(expectedReads, reads.size)
            assertSame(refreshed, model.state.value!!.snapshot)
            assertEquals(Tab.Activity, model.shell.tab.value)
            assertDraft()
        }
        checkRefresh(2, model::foreground)
        checkRefresh(3, model::refresh)

        model.refresh()
        runCurrent()
        assertEquals(4, reads.size)
        reads.last().reply.resumeWithException(IOException())
        runCurrent()
        assertEquals(LoadStatus.Stale, model.state.value!!.status)
        assertDraft()

        model.changeOwner(null)
        assertNull(model.shell.editor.draft.value)
        assertEquals(Tab.Balance, model.shell.tab.value)
    }

    @Test
    fun latestOwnerAndPeriodWin() = runTest {
        val model = MonthViewModel(1, clock, repository, StandardTestDispatcher(testScheduler))
        fun active() = checkNotNull(model.state.value)
        model.foreground()
        runCurrent()
        val first = reads.single()
        assertEquals("2026-12", first.period.toString())
        assertEquals("2026-12-31", first.today.toString())
        first.reply.resume(first.empty())
        runCurrent()

        model.step(-1)
        assertNull(active().snapshot)
        runCurrent()
        val november = reads.last()
        assertEquals("2026-11", november.period.toString())
        model.step(-1)
        runCurrent()
        assertEquals(2, reads.size)
        model.step(1)
        runCurrent()
        val oldDecember = reads.last()
        model.refresh()
        runCurrent()
        val newest = reads.last()
        assertEquals(4, reads.size)
        val fresh = newest.empty()
        newest.reply.resume(fresh)
        november.reply.resume(november.empty())
        oldDecember.reply.resumeWithException(IOException())
        runCurrent()
        assertSame(fresh, active().snapshot)
        assertEquals(LoadStatus.Ready, active().status)

        model.foreground()
        runCurrent()
        val formerOwner = reads.last()
        model.changeOwner(2)
        assertNull(active().snapshot)
        runCurrent()
        val current = reads.last()
        assertEquals(2L, current.owner)
        val second = current.empty()
        current.reply.resume(second)
        formerOwner.reply.resume(formerOwner.empty())
        runCurrent()
        assertSame(second, active().snapshot)

        model.refresh()
        runCurrent()
        reads.last().reply.resumeWithException(IOException())
        runCurrent()
        assertSame(second, active().snapshot)
        assertEquals(LoadStatus.Stale, active().status)
        model.step(1)
        assertNull(active().snapshot)
        runCurrent()
        val january = reads.last()
        assertEquals("2027-01", january.period.toString())
        january.reply.resumeWithException(IOException())
        runCurrent()
        assertNull(active().snapshot)
        assertEquals(LoadStatus.Failed, active().status)
        model.refresh()
        runCurrent()
        reads.last().reply.resume(reads.last().empty())
        runCurrent()
        assertTrue(active().snapshot!!.entries.isEmpty())
        assertEquals(LoadStatus.Ready, active().status)

        model.step(1)
        runCurrent()
        assertEquals("2027-02", reads.last().period.toString())
        reads.last().reply.resume(reads.last().empty())
        runCurrent()
        val count = reads.size
        model.step(1)
        runCurrent()
        assertEquals(count, reads.size)
        clock.now = Instant.parse("2027-01-01T08:00:00Z")
        model.foreground()
        runCurrent()
        assertEquals(count + 1, reads.size)
        assertEquals("2027-01-01", reads.last().today.toString())
        assertEquals("2027-02", reads.last().period.toString())
        model.changeOwner(null)
        reads.last().reply.resume(reads.last().empty())
        runCurrent()
        assertNull(model.state.value)
    }

    @Test
    fun implicitSelectionFollowsLocalDateAndRejectsMismatchedReplies() = runTest {
        val model = MonthViewModel(1, clock, repository, StandardTestDispatcher(testScheduler))
        model.foreground()
        runCurrent()
        reads.single().reply.resume(reads.single().empty())
        runCurrent()
        clock.now = Instant.parse("2027-03-01T08:00:00Z")
        model.foreground()
        runCurrent()
        val march = reads.last()
        assertEquals("2027-03", march.period.toString())
        assertNull(model.state.value!!.snapshot)
        march.reply.resume(march.empty())
        runCurrent()
        assertEquals(march.period, model.state.value!!.latest)
        for (wrong in listOf(march.empty().copy(ownerId = 2), march.empty().copy(period = "2027-02"))) {
            val count = reads.size
            model.refresh()
            runCurrent()
            assertEquals(count + 1, reads.size)
            reads.last().reply.resume(wrong)
            runCurrent()
            assertNull(model.state.value!!.snapshot)
            assertEquals(LoadStatus.Failed, model.state.value!!.status)
        }
    }

    @Test
    fun historicalFixturesUseTheRequestedRows() {
        fun asset(name: String) = checkNotNull(javaClass.getResourceAsStream("/" + name))
            .bufferedReader().use { it.readText() }
        val base = Fixture.load(null, asset(Fixture.ASSET)).month
        for (number in 10..11) {
            val period = YearMonth.of(2026, number)
            val month = historicalMonth(base, period, asset("stream.json"))
            assertEquals(30, month.entries.size)
            assertTrue(month.entries.all { it.date.startsWith(period.toString()) })
            assertEquals(period.lengthOfMonth(), month.summary.daily.size)
            assertEquals(month.summary.net, month.summary.daily.last().closing)
            assertEquals(month.summary.expenses, month.spending.buckets.sumOf { it.amount })
        }
    }
}
