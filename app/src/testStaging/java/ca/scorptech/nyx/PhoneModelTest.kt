package ca.scorptech.nyx

import android.content.Intent
import ca.scorptech.nyx.access.PhoneAccess
import ca.scorptech.nyx.feature.editor.SaveRequest
import ca.scorptech.nyx.feature.editor.SaveResult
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
        fun respond(
            net: Long = 77000L, first: YearMonth = requested, last: YearMonth = requested,
            ownerId: Long = 7L, categories: List<Category> = emptyList(),
            writable: Boolean = false,
        ) {
            val period = requested.toString()
            val day = requested.atDay(1).toString()
            val rows = if (net == 0L) emptyList() else listOf(
                Entry(1, "v1", day, "Example", "income", net, null, period)
            )
            val days = if (requested == YearMonth.from(date)) date.dayOfMonth else requested.lengthOfMonth()
            reply.resume(Month(
                ownerId, period, date.toString(), first.toString(), last.toString(),
                Summary(net, 0, net, List(days) { Day(requested.atDay(it + 1).toString(), net) }),
                rows, Spending(0, emptyList(), categories), Budgets(0, 0, 0),
                monthId = if (rows.isEmpty()) null else 1L,
                mobileWritesEnabled = writable,
            ))
        }
    }

    private var elapsed = 0L
    private var today = LocalDate.of(2026, 12, 1)
    private val reads = mutableListOf<Read>()

    // A non-cancellable continuation lets us deliver both late successes and late failures.
    private fun model(
        account: Account = Account(), preload: Boolean = false, remote: PhoneEditor? = null,
    ) = PhoneModel(
        account,
        read = { owner, period, day -> suspendCoroutine { reads += Read(owner, period, day, it) } },
        elapsed = { elapsed },
        currentDate = { today },
        preloadNeighbors = preload,
        remote = remote,
    )

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun rapidMonthStepsJoinTheNextReadBeforeThePreviousPreviewRefreshFinishes() = runTest {
        val phone = model(preload = true)
        val december = YearMonth.from(today)
        val january = december.plusMonths(1)
        val february = december.plusMonths(2)
        phone.unlocked(true)
        runCurrent()
        reads.single().respond(last = february)
        runCurrent()
        reads.single { it.requested == january }.respond(51000, december, february)
        runCurrent()

        phone.step(1)
        runCurrent()
        assertEquals(51000L, phone.month!!.summary.net)
        assertEquals(LoadStatus.Loading, phone.state!!.status)
        val refresh = reads.last { it.requested == january }
        val ahead = reads.single { it.requested == february }
        assertEquals(7L, ahead.owner)
        assertEquals(today, ahead.date)
        phone.step(1)
        runCurrent()
        assertNull(phone.month)
        assertEquals(february, phone.state!!.period)
        assertEquals(4, reads.size)
        ahead.respond(61000, december, february)
        refresh.respond(52000, december, february)
        runCurrent()
        assertEquals(LoadStatus.Ready, phone.state!!.status)
        assertEquals(61000L, phone.month!!.summary.net)
        assertEquals(february.toString(), phone.month!!.period)
        assertEquals(4, reads.size)
    }

    @Test fun editorChoicesAndReturnPreviewReusePreparedRowsWithoutCachingChoices() = runTest {
        val catalog = Choices(emptyList(), emptyList(), emptyList())
        val service = object : PhoneEditor {
            override suspend fun withChoices(month: Month) = month.copy(choices = catalog)
            override suspend fun save(ownerId: Long, request: SaveRequest): SaveResult = error("Unexpected write")
        }
        val phone = model(preload = true, remote = service)
        val current = YearMonth.from(today)
        val previous = current.minusMonths(1)
        phone.unlocked(true)
        runCurrent()
        reads.single().respond(first = previous, writable = true)
        runCurrent()
        reads.last().respond(last = current, writable = true)
        runCurrent()

        val month = requireNotNull(phone.month)
        val dates = month.activityGroups()
        val recent = month.recentEntries()
        phone.shell.editor.open(month, 1L)
        phone.shell.editorOpened()
        runCurrent()
        assertSame(catalog, phone.month!!.choices)
        assertSame(dates, phone.month!!.activityGroups())
        assertSame(recent, phone.month!!.recentEntries())
        phone.shell.editor.clear()
        phone.step(-1)
        assertEquals(previous, phone.state!!.period)
        phone.step(1)
        assertEquals(current, phone.state!!.period)
        assertNull(phone.month!!.choices)
        assertSame(dates, phone.month!!.activityGroups())
        assertSame(recent, phone.month!!.recentEntries())
        phone.signOut()
        runCurrent()
    }

    @Test fun neighborPreviewNeedsFreshPermissionAndChoicesBeforeSaving() = runTest {
        var choices = 0
        val writes = mutableListOf<SaveRequest>()
        val service = object : PhoneEditor {
            override suspend fun withChoices(month: Month): Month {
                choices++
                return month.copy(choices = Choices(emptyList(), emptyList(), emptyList()))
            }
            override suspend fun save(ownerId: Long, request: SaveRequest): SaveResult {
                writes += request
                return SaveResult.Failure.Unconfirmed
            }
        }
        val phone = model(preload = true, remote = service)
        val current = YearMonth.from(today)
        val previous = current.minusMonths(1)
        phone.unlocked(true)
        runCurrent()
        assertNull(reads.single().owner)
        reads.single().respond(first = previous, writable = true)
        runCurrent()
        assertEquals(7L, reads.last().owner)
        assertEquals(previous, reads.last().requested)
        reads.last().respond(51000, last = current, writable = true)
        runCurrent()
        assertEquals(0, choices)
        assertFalse(phone.busy)
        assertEquals(77000L, phone.month!!.summary.net)

        phone.step(-1)
        assertEquals(51000L, phone.month!!.summary.net)
        assertEquals(LoadStatus.Loading, phone.state!!.status)
        phone.shell.editor.open(phone.month!!, 1L)
        phone.shell.editorOpened()
        phone.shell.editor.editDescription("Draft")
        phone.shell.save()
        runCurrent()
        assertTrue(writes.isEmpty())
        assertEquals(0, choices)
        assertEquals(3, reads.size)
        reads.last().respond(52000, last = current, writable = true)
        runCurrent()
        assertEquals(52000L, phone.month!!.summary.net)
        assertEquals("Draft", phone.shell.editor.draft.value!!.description)
        assertEquals(1, choices)
        phone.shell.save()
        runCurrent()
        assertEquals(1, writes.size)
    }

    @Test fun lockDiscardsNeighborAndIgnoresLateSpeculativeDenial() = runTest {
        val phone = model(preload = true)
        val current = YearMonth.from(today)
        val previous = current.minusMonths(1)
        val next = current.plusMonths(1)
        phone.unlocked(true)
        runCurrent()
        reads.single().respond(first = previous, last = next)
        runCurrent()
        val late = reads.single { it.requested == next }
        reads.single { it.requested == previous }.respond(51000, last = next)
        runCurrent()
        phone.pause()
        elapsed += 300_000L
        phone.resume()
        late.reply.resumeWithException(SignInRequired())
        runCurrent()
        assertEquals(Phase.Locked, phone.phase)
        assertEquals(3, reads.size)
        phone.unlocked(true)
        runCurrent()
        reads.last().respond(first = previous)
        runCurrent()
        phone.step(-1)
        assertNull(phone.month)
        runCurrent()
        assertEquals(2, reads.count { it.requested == previous })
        reads.last().respond(57000, last = current)
        runCurrent()
        assertEquals(57000L, phone.month!!.summary.net)
        assertEquals(LoadStatus.Ready, phone.state!!.status)
    }

    @Test fun speculativeNetworkErrorIsQuietButDenialAndExpiryRemoveAccess() = runTest {
        val account = Account()
        val phone = model(account, preload = true)
        val current = YearMonth.from(today)
        val previous = current.minusMonths(1)
        val next = current.plusMonths(1)
        phone.unlocked(true)
        runCurrent()
        reads.single().respond(first = previous, last = next)
        runCurrent()
        val initial = phone.state
        reads.single { it.requested == previous }.reply.resumeWithException(IOException())
        runCurrent()
        assertSame(initial, phone.state)
        assertTrue(phone.shellAllowed)
        assertNull(phone.notice)
        reads.single { it.requested == next }.reply.resumeWithException(BalanceDenied())
        runCurrent()
        assertFalse(phone.shellAllowed)
        assertFalse(phone.busy)
        assertNull(phone.month)
        phone.refresh()
        runCurrent()
        reads.last().respond(first = previous)
        runCurrent()
        assertTrue(phone.shellAllowed)
        reads.last().reply.resumeWithException(SignInRequired())
        runCurrent()
        assertEquals(Phase.SignedOut, phone.phase)
        assertEquals(1, account.signOuts)
        assertNull(phone.state)
        assertFalse(phone.shellAllowed)
    }

    @Test fun foreignNeighborHidesShellAndClearsOtherPreview() = runTest {
        val phone = model(preload = true)
        val current = YearMonth.from(today)
        phone.unlocked(true)
        runCurrent()
        reads.single().respond(first = current.minusMonths(1), last = current.plusMonths(1))
        runCurrent()
        reads.single { it.requested == current.minusMonths(1) }.respond()
        runCurrent()
        reads.single { it.requested == current.plusMonths(1) }.respond(ownerId = 99L)
        runCurrent()
        assertFalse(phone.shellAllowed)
        assertNull(phone.month)
        phone.step(-1)
        assertEquals(current, phone.state!!.period)
        assertEquals(7L, phone.state!!.ownerId)
    }

    @Test fun readOnlySessionIsolation() = runTest {
        val account = Account()
        val phone = model(account)
        val current = YearMonth.from(today)
        val previous = current.minusMonths(1)
        val catalog = listOf(Category(13L, "Travel"))
        phone.unlocked(true)
        runCurrent()
        reads.single().respond(first = previous, categories = catalog)
        runCurrent()
        val original = phone.shell
        original.select(Tab.Insights)
        original.insights.choose(13L)
        original.insights.detail = 13L
        phone.step(-1)
        runCurrent()
        reads.last().respond(last = current, categories = catalog)
        runCurrent()
        assertEquals(previous, phone.state!!.period)
        assertEquals(13L, original.insights.choice)
        val retained = phone.month!!

        phone.refresh()
        runCurrent()
        reads.last().reply.resumeWithException(IOException())
        runCurrent()
        assertEquals(LoadStatus.Stale, phone.state!!.status)
        phone.refresh()
        runCurrent()
        val lateSuccess = reads.last()
        assertSame(retained, phone.month)
        assertEquals(LoadStatus.Retrying, phone.state!!.status)
        phone.refresh()
        runCurrent()
        val lateExpiry = reads.last()
        phone.refresh()
        runCurrent()
        reads.last().reply.resumeWithException(SignInRequired())
        runCurrent()
        assertEquals(Phase.SignedOut, phone.phase)
        assertEquals("Access ended. Sign in again.", phone.notice)
        assertEquals(1, account.signOuts)
        assertNull(phone.state)
        assertFalse(phone.shellAllowed)
        assertEquals(Tab.Balance, original.tab.value)
        assertNull(original.insights.choice)
        assertNull(original.insights.detail)

        phone.begin {}
        account.verification.complete(true)
        phone.complete(null)
        runCurrent()
        val fresh = reads.last()
        assertNull(fresh.owner)
        assertEquals(current, fresh.requested)
        assertNotSame(original, phone.shell)
        assertEquals(Tab.Balance, phone.shell.tab.value)
        assertNull(phone.shell.insights.choice)
        lateSuccess.respond(last = current, categories = catalog)
        runCurrent()
        assertTrue(phone.busy)
        assertNull(phone.state)
        assertFalse(phone.shellAllowed)
        fresh.respond(net = 81000L, ownerId = 8L, categories = catalog)
        runCurrent()
        phone.shell.select(Tab.Activity)
        lateExpiry.reply.resumeWithException(SignInRequired())
        runCurrent()
        assertEquals(Phase.Open, phone.phase)
        assertEquals(1, account.signOuts)
        assertEquals(Tab.Activity, phone.shell.tab.value)
        assertEquals(8L, phone.month!!.ownerId)
        assertEquals(81000L, phone.month!!.summary.net)
        assertNull(phone.notice)
        assertFalse(phone.busy)
    }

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

    @Test fun automaticPromptOnlyForColdLaunchWithSavedGrant() = runTest {
        val signedOut = model(Account(hasGrant = false))
        signedOut.resume()
        signedOut.requestUnlock(automatic = true) { fail("No saved grant") }
        val phone = model()
        phone.resume()
        phone.requestUnlock(automatic = true) { phone.unlocked(true) }
        runCurrent()
        assertEquals(Phase.Open, phone.phase)
        reads.single().respond()
        runCurrent()
        phone.pause()
        elapsed += 300_000L
        phone.resume()
        assertEquals(Phase.Locked, phone.phase)
        phone.requestUnlock(automatic = true) { fail("Not a cold launch") }
        assertFalse(phone.unlocking)
        assertEquals(1, reads.size)
    }

    @Test fun resultWhilePausedDefersReadingAndRespectsLockBoundary() = runTest {
        for (delay in listOf(300_000L, 299_999L)) {
            val phone = model()
            phone.resume()
            phone.requestUnlock(automatic = true) {}
            phone.pause()
            elapsed += 60_000L
            phone.unlocked(true)
            runCurrent()
            assertTrue(reads.isEmpty())
            elapsed += delay
            phone.resume()
            runCurrent()
            if (delay == 300_000L) {
                assertEquals(Phase.Locked, phone.phase)
                assertTrue(reads.isEmpty())
            } else {
                assertEquals(Phase.Open, phone.phase)
                reads.single().respond()
                runCurrent()
                assertEquals(77000L, phone.month!!.summary.net)
            }
        }
    }

    @Test fun failedPromptLaunchLeavesManualRetryAvailable() = runTest {
        val phone = model()
        phone.requestUnlock(automatic = true) { error("Activity state saved") }
        assertFalse(phone.unlocking)
        assertEquals(Phase.Locked, phone.phase)
        phone.requestUnlock(automatic = true) { fail("Unexpected repeat") }
        phone.requestUnlock(automatic = false) { phone.unlocked(true) }
        runCurrent()
        assertEquals(1, reads.size)
    }

    @Test fun savedGrantAndCanceledPromptStayLockedUntilUnlock() = runTest {
        val phone = model()
        phone.resume()
        var prompts = 0
        phone.requestUnlock(automatic = true) { prompts++ }
        assertEquals(1, prompts)
        assertTrue(phone.unlocking)
        phone.pause()
        phone.resume()
        phone.requestUnlock(automatic = true) { fail("Prompt in progress") }
        phone.requestUnlock(automatic = false) { fail("Prompt in progress") }
        phone.unlocked(false)
        assertFalse(phone.unlocking)
        phone.pause()
        phone.resume()
        phone.requestUnlock(automatic = true) { fail("Canceled prompt must wait for a tap") }
        phone.refresh()
        runCurrent()
        assertEquals(Phase.Locked, phone.phase)
        assertNull(phone.month)
        assertTrue(reads.isEmpty())

        phone.requestUnlock(automatic = false) { phone.unlocked(true) }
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

    @Test fun backgroundVerificationWaitsForReturnBeforeReading() = runTest {
        val account = Account(hasGrant = false)
        val phone = model(account)
        phone.begin {}
        phone.complete(null)
        phone.pause()
        elapsed += 300_000L
        account.verification.complete(true)
        runCurrent()
        assertTrue(reads.isEmpty())
        phone.resume()
        runCurrent()
        assertEquals(Phase.Locked, phone.phase)
        assertTrue(reads.isEmpty())
        phone.unlocked(true)
        runCurrent()
        reads.single().respond()
        runCurrent()
        assertEquals(Phase.Open, phone.phase)
        assertTrue(phone.shellAllowed)
    }

    @Test fun lockCancelsRefreshAndOnlyUnlockCanRetry() = runTest {
        val phone = model()
        phone.unlocked(true)
        runCurrent()
        reads.single().respond()
        runCurrent()
        val original = phone.month!!
        phone.shell.select(Tab.Activity)
        phone.refresh()
        runCurrent()
        phone.pause()
        elapsed += 300_000L
        phone.resume()
        phone.unlocked(false)
        phone.refresh()
        reads.last().respond(92000L)
        runCurrent()
        assertEquals(2, reads.size)
        assertEquals(Phase.Locked, phone.phase)
        assertFalse(phone.busy)
        phone.unlocked(true)
        runCurrent()
        assertEquals(3, reads.size)
        assertSame(original, phone.month)
        assertEquals(Tab.Activity, phone.shell.tab.value)
        assertEquals(7L, reads.last().owner)
        reads.last().reply.resumeWithException(IOException())
        runCurrent()
        assertEquals(LoadStatus.Stale, phone.state!!.status)
        assertSame(original, phone.month)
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
        val spending = phone.month!!.spending
        val picker = phone.shell.insights.pickerFor(spending)
        assertSame(picker, phone.shell.insights.pickerFor(spending))
        phone.refresh()
        runCurrent()
        reads.last().reply.resumeWithException(BalanceDenied())
        runCurrent()
        assertNull(phone.month)
        assertNotSame(picker, phone.shell.insights.pickerFor(spending))
        assertEquals("Access to Balance was denied.", phone.notice)
        assertFalse(phone.shellAllowed)
        assertEquals(Phase.Open, phone.phase)
        assertEquals(0, account.signOuts)
        assertEquals(1, phone.denials)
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

    @Test fun foreignRefreshHidesAllTabsUntilOwnerMatches() = runTest {
        val phone = model()
        phone.unlocked(true)
        runCurrent()
        reads.single().respond()
        runCurrent()
        phone.shell.select(Tab.Insights)
        phone.refresh()
        runCurrent()
        reads.last().respond(ownerId = 8L)
        runCurrent()
        assertFalse(phone.shellAllowed)
        assertNull(phone.month)
        assertEquals(1, phone.denials)
        assertEquals(7L, phone.state!!.ownerId)
        assertEquals(LoadStatus.Failed, phone.state!!.status)
        phone.refresh()
        runCurrent()
        reads.last().reply.resumeWithException(IOException())
        runCurrent()
        assertFalse(phone.shellAllowed)
        assertNull(phone.month)
        phone.refresh()
        runCurrent()
        assertEquals(7L, reads.last().owner)
        reads.last().respond()
        runCurrent()
        assertTrue(phone.shellAllowed)
        assertNull(phone.notice)
        assertEquals(7L, phone.month!!.ownerId)
        assertEquals(Tab.Insights, phone.shell.tab.value)
    }
}
