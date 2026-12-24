package ca.scorptech.nyx

import android.content.Intent
import ca.scorptech.nyx.access.PhoneAccess
import ca.scorptech.nyx.month.*
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneModelTest {
    private class Account(override val hasGrant: Boolean = true) : PhoneAccess {
        val verification = CompletableDeferred<Boolean>()
        var attempts = 0
        var signOuts = 0
        var online = true
        override fun signIn(launch: (Intent) -> Unit) { attempts++ }
        override suspend fun complete(data: Intent?): Boolean = verification.await()
        override suspend fun signOut(): Boolean { signOuts++; return online }
        override fun close() = Unit
    }

    private class Read(
        val owner: Long?, val requested: YearMonth, val date: LocalDate, val reply: Continuation<Month>,
    ) {
        fun respond(net: Long = 77000L, first: YearMonth = requested, last: YearMonth = requested) {
            val period = requested.toString()
            val day = requested.atDay(1).toString()
            val rows = if (net == 0L) emptyList() else listOf(
                Entry(1, "v1", day, "Example", "income", net, null, period)
            )
            val days = if (requested == YearMonth.from(date)) date.dayOfMonth else requested.lengthOfMonth()
            reply.resume(Month(
                7L, period, date.toString(), first.toString(), last.toString(),
                Summary(net, 0, net, List(days) { Day(requested.atDay(it + 1).toString(), net) }),
                rows, Spending(0, emptyList()), Budgets(0, 0, 0),
                monthId = if (rows.isEmpty()) null else 1L,
            ))
        }
    }

    private var elapsed = 0L
    private var today = LocalDate.of(2026, 12, 1)
    private val reads = mutableListOf<Read>()

    // A non-cancellable continuation lets us deliver both late successes and late failures.
    private fun model(account: Account = Account()) = PhoneModel(
        account,
        read = { owner, period, day -> suspendCoroutine { reads += Read(owner, period, day, it) } },
        elapsed = { elapsed },
        currentDate = { today },
    )

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun readOnlyPeriodNavigation() = runTest {
        val phone = model()
        val december = YearMonth.from(today)
        val january = december.plusMonths(1)
        val february = january.plusMonths(1)
        fun active() = requireNotNull(phone.state)
        phone.unlocked(true)
        runCurrent()
        assertFalse(phone.shellAllowed)
        reads.single().respond(last = february)
        runCurrent()
        phone.shell.select(Tab.Activity)
        phone.step(-1)
        runCurrent()
        assertEquals(1, reads.size)

        phone.step(1)
        assertTrue(phone.shellAllowed)
        assertEquals(january, active().period)
        assertEquals(LoadStatus.Loading, active().status)
        assertNull(phone.month)
        runCurrent()
        val gap = reads.last()
        phone.step(1)
        runCurrent()
        val pending = reads.last()
        phone.step(1)
        runCurrent()
        assertEquals(listOf(december, january, february), reads.map { it.requested })

        // The phone changes calendar day while February is in flight.
        phone.pause()
        today = january.atDay(1)
        phone.resume()
        runCurrent()
        val fresh = reads.last()
        assertEquals(4, reads.size)
        assertEquals(february, fresh.requested)
        assertEquals(today, fresh.date)
        gap.respond(0L, december, february)
        runCurrent()
        assertTrue(phone.busy)
        assertNull(phone.month)
        fresh.respond(81000L, december, february)
        pending.reply.resumeWithException(BalanceDenied())
        runCurrent()
        assertTrue(phone.shellAllowed)
        assertNull(phone.notice)
        assertEquals(81000L, phone.month!!.summary.net)
        assertEquals(february.toString(), phone.month!!.period)
        assertEquals(today.toString(), phone.month!!.today)

        phone.step(-1)
        assertNull(phone.month)
        runCurrent()
        reads.last().reply.resumeWithException(IOException())
        runCurrent()
        assertEquals(january, active().period)
        assertEquals(LoadStatus.Failed, active().status)
        assertNull(phone.month)
        assertTrue(phone.shellAllowed)
        phone.step(-1)
        runCurrent()
        assertEquals(december, reads.last().requested)
        reads.last().respond(last = february)
        runCurrent()
        phone.step(1)
        runCurrent()
        assertEquals(january, reads.last().requested)
        reads.last().respond(0L, december, february)
        runCurrent()
        assertEquals(LoadStatus.Ready, active().status)
        assertNull(phone.month!!.monthId)
        assertTrue(phone.month!!.entries.isEmpty())
        assertEquals(Tab.Activity, phone.shell.tab.value)
        assertTrue(reads.drop(1).all { it.owner == 7L })
    }

    @Test fun readOnlySessionOwnsShell() = runTest {
        val account = Account()
        val phone = model(account)
        phone.unlocked(true)
        runCurrent()
        val first = reads.single()
        assertNull(first.owner)
        assertEquals(YearMonth.from(today), first.requested)
        first.respond()
        runCurrent()
        phone.resume()
        runCurrent()
        assertEquals(1, reads.size)
        val active = requireNotNull(phone.state)
        val shell = phone.shell
        assertEquals(7L, active.ownerId)
        assertEquals(LoadStatus.Ready, active.status)
        assertEquals(77000L, active.snapshot!!.summary.net)
        assertEquals(Tab.Balance, shell.tab.value)
        for (tab in listOf(Tab.Activity, Tab.Insights, Tab.Balance)) {
            shell.select(tab)
            runCurrent()
            assertEquals(tab, phone.shell.tab.value)
            assertSame(active, phone.state)
            assertNull(shell.editor.draft.value)
            assertEquals(1, reads.size)
        }
        shell.select(Tab.Activity)
        phone.pause()
        phone.resume()
        runCurrent()
        assertEquals(2, reads.size)
        assertEquals(7L, reads.last().owner)
        reads.last().respond(81000L)
        runCurrent()
        assertSame(shell, phone.shell)
        assertEquals(Tab.Activity, shell.tab.value)
        assertEquals(81000L, phone.month!!.summary.net)

        phone.signOut()
        assertNull(phone.state)
        assertEquals(Tab.Balance, shell.tab.value)
        runCurrent()
        assertEquals(Phase.SignedOut, phone.phase)
        assertEquals(1, account.signOuts)
        phone.begin {}
        account.verification.complete(true)
        phone.complete(null)
        runCurrent()
        assertNull(reads.last().owner)
        reads.last().respond()
        runCurrent()
        assertNotSame(shell, phone.shell)
        assertEquals(Tab.Balance, phone.shell.tab.value)
        assertEquals(3, reads.size)
    }

    @Test fun savedGrantAndCanceledPromptStayLockedUntilUnlock() = runTest {
        val phone = model()
        phone.resume()
        phone.unlocked(false)
        phone.refresh()
        runCurrent()
        assertEquals(Phase.Locked, phone.phase)
        assertNull(phone.month)
        assertTrue(reads.isEmpty())

        phone.unlocked(true)
        runCurrent()
        reads.single().respond()
        runCurrent()
        assertEquals(Phase.Open, phone.phase)
        assertEquals(77000L, phone.month!!.summary.net)
    }

    @Test fun foregroundReadAtFourFiftyNineAndLockAtFiveMinutes() = runTest {
        val phone = model()
        phone.unlocked(true)
        runCurrent()
        reads.single().respond()
        runCurrent()
        phone.pause()
        elapsed += 299_000L
        phone.resume()
        runCurrent()
        assertEquals(Phase.Open, phone.phase)
        assertEquals(2, reads.size)
        assertEquals(7L, reads.last().owner)
        reads.last().respond()
        runCurrent()

        phone.pause()
        elapsed += 300_000L
        phone.resume()
        phone.unlocked(false)
        runCurrent()
        assertEquals(Phase.Locked, phone.phase)
        assertEquals(2, reads.size)
    }

    @Test fun verificationFinishingAfterFiveMinutesAwayRequiresUnlock() = runTest {
        val account = Account(hasGrant = false)
        val phone = model(account)
        phone.begin {}
        assertEquals(Phase.Browser, phone.phase)
        phone.complete(null)
        runCurrent()
        assertEquals(Phase.Verifying, phone.phase)
        phone.pause()
        elapsed += 300_000L
        phone.resume()
        account.verification.complete(true)
        runCurrent()
        assertEquals(Phase.Locked, phone.phase)
        assertTrue(reads.isEmpty())
        phone.unlocked(true)
        runCurrent()
        reads.single().respond()
        runCurrent()
        assertEquals(Phase.Open, phone.phase)
    }

    @Test fun canceledBrowserDoesNotReadOrAcceptAnotherReturn() = runTest {
        val account = Account(hasGrant = false)
        val phone = model(account)
        phone.begin {}
        phone.begin {}
        account.verification.complete(false)
        phone.complete(null)
        runCurrent()
        phone.complete(null)
        runCurrent()
        assertEquals(1, account.attempts)
        assertEquals(Phase.SignedOut, phone.phase)
        assertTrue(reads.isEmpty())
    }

    @Test fun offlineSignOutIgnoresLateSuccessAndFailure() = runTest {
        val account = Account().apply { online = false }
        val phone = model(account)
        phone.unlocked(true)
        runCurrent()
        reads.single().respond()
        runCurrent()
        phone.refresh()
        runCurrent()
        phone.refresh()
        runCurrent()
        phone.signOut()
        assertNull(phone.month)
        runCurrent()
        assertEquals(1, account.signOuts)
        assertTrue(phone.unconfirmed)
        reads[1].respond()
        reads[2].reply.resumeWithException(IOException())
        runCurrent()
        assertEquals(Phase.SignedOut, phone.phase)
        assertNull(phone.month)
        assertNull(phone.notice)
        assertFalse(phone.busy)
    }

    @Test fun sameMonthStaysStaleUntilRetryButDifferentMonthClearsImmediately() = runTest {
        val phone = model()
        phone.unlocked(true)
        runCurrent()
        reads.single().respond()
        runCurrent()
        val previous = phone.month!!
        phone.refresh()
        runCurrent()
        reads.last().reply.resumeWithException(IOException())
        runCurrent()
        assertSame(previous, phone.month)
        assertEquals("Out of date. Check your connection.", phone.notice)
        phone.refresh()
        runCurrent()
        reads.last().respond(79000L)
        runCurrent()
        assertNull(phone.notice)
        assertEquals(79000L, phone.month!!.summary.net)

        today = today.plusMonths(1)
        phone.resume()
        assertNull(phone.month)
        runCurrent()
        assertEquals(today, reads.last().date)
        assertEquals(7L, reads.last().owner)
        reads.last().reply.resumeWithException(IOException())
        runCurrent()
        assertNull(phone.month)
        assertEquals("Balance unavailable.", phone.notice)
    }

    @Test fun failedFirstReadAndConfirmedEmptyLedgerAreDistinct() = runTest {
        val phone = model()
        phone.unlocked(true)
        runCurrent()
        reads.single().reply.resumeWithException(IOException())
        runCurrent()
        assertNull(phone.month)
        assertEquals("Balance unavailable.", phone.notice)
        phone.refresh()
        runCurrent()
        reads.last().respond(0L)
        runCurrent()
        assertEquals(0L, phone.month!!.summary.net)
        assertTrue(phone.month!!.entries.isEmpty())
        assertNull(phone.notice)
    }

    @Test fun deniedReadHidesBalanceWithoutRevokingOrForgettingOwner() = runTest {
        val account = Account()
        val phone = model(account)
        phone.unlocked(true)
        runCurrent()
        reads.single().respond()
        runCurrent()
        phone.refresh()
        runCurrent()
        reads.last().reply.resumeWithException(BalanceDenied())
        runCurrent()
        assertNull(phone.month)
        assertEquals("Access to Balance was denied.", phone.notice)
        assertFalse(phone.shellAllowed)
        assertEquals(Phase.Open, phone.phase)
        assertEquals(0, account.signOuts)
        phone.refresh()
        runCurrent()
        assertFalse(phone.shellAllowed)
        assertEquals(7L, reads.last().owner)
        reads.last().respond()
        runCurrent()
        assertTrue(phone.shellAllowed)
        assertNull(phone.notice)
        assertEquals(7L, phone.month!!.ownerId)
    }
}
