package ca.scorptech.nyx

import android.content.Intent
import ca.scorptech.nyx.access.PhoneAccess
import ca.scorptech.nyx.feature.editor.Field
import ca.scorptech.nyx.feature.editor.SaveRequest
import ca.scorptech.nyx.feature.editor.SaveResult
import ca.scorptech.nyx.feature.editor.SaveResult.Failure
import ca.scorptech.nyx.month.*
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PhoneEditorTest {
    private val access = object : PhoneAccess {
        override val hasGrant = true
        override fun signIn(launch: (Intent) -> Unit) = Unit
        override suspend fun complete(data: Intent?) = true
        override suspend fun signOut() = true
        override fun close() = Unit
    }

    private var today = LocalDate.of(2026, 12, 1)
    private var elapsed = 0L
    private var owner = 7L
    private var enabled = true
    private var offline = false
    private val reads = mutableListOf<Pair<Long?, YearMonth>>()
    private val writes = mutableListOf<Pair<Long, SaveRequest>>()
    private var choices = 0
    private var reply: suspend (SaveRequest) -> SaveResult = { Failure.Unconfirmed }
    private val service = object : PhoneEditor {
        override suspend fun withChoices(month: Month): Month {
            choices++
            val income = Category(12L, "Pay", "income")
            return month.copy(choices = Choices(emptyList(), listOf(income), emptyList()))
        }

        override suspend fun save(ownerId: Long, request: SaveRequest): SaveResult {
            writes += ownerId to request
            return reply(request)
        }
    }

    private fun TestScope.open(remote: PhoneEditor? = service): PhoneModel {
        val phone = PhoneModel(access, read = { expected, period, day ->
            reads += expected to period
            if (offline) throw IOException()
            val key = period.toString()
            val entry = Entry(1L, "v1", period.atDay(1).toString(), "Example", "income", 500, null, key)
            Month(
                owner, key, day.toString(), period.minusMonths(1).toString(), key,
                Summary(500, 0, 500, emptyList()), listOf(entry), Spending(0, emptyList()), Budgets(0, 0, 0),
                mobileWritesEnabled = enabled,
            )
        }, elapsed = { elapsed }, currentDate = { today }, remote = remote)
        phone.unlocked(true)
        runCurrent()
        return phone
    }

    private fun TestScope.edit(phone: PhoneModel) {
        val shell = phone.shell
        shell.editor.open(requireNotNull(phone.month), 1L, Locale.US)
        shell.editorOpened()
        shell.editor.editAmount("45.20")
        runCurrent()
    }

    private fun TestScope.reauthorize(phone: PhoneModel) {
        assertEquals(Phase.SignedOut, phone.phase)
        assertNull(phone.state)
        assertNull(phone.shell.editor.draft.value)
        phone.begin {}
        phone.complete(null)
        runCurrent()
    }

    @Before fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test fun needsBothReleaseTransportAndServerPermission() = runTest {
        val staging = open(remote = null)
        assertFalse(staging.writable)
        edit(staging)
        staging.shell.save()
        enabled = false
        val phone = open()
        assertFalse(phone.writable)
        edit(phone)
        phone.shell.save()
        runCurrent()
        assertTrue(writes.isEmpty())
        assertEquals(0, choices)
    }

    @Test fun addRetriesOnlyOnTapThenReloadsOnlyTotals() = runTest {
        val phone = open()
        val shell = phone.shell
        shell.select(Tab.Activity)
        shell.editor.add(requireNotNull(phone.month), Locale.US)
        shell.editorOpened()
        shell.editor.edit("Example purchase", 4520)
        shell.save()
        runCurrent()
        assertTrue(writes.isEmpty())
        assertEquals(1, choices)
        shell.save()
        phone.refresh()
        shell.save()
        runCurrent()
        val request = writes.single().second as SaveRequest.Add
        assertEquals(7L, writes.single().first)
        assertEquals(4520L, request.amount)
        assertEquals(Failure.Unconfirmed, shell.editor.draft.value!!.failure)
        reply = { SaveResult.Receipt(it.key, "create", 2, "v2", setOf(request.period)) }
        offline = true
        shell.save()
        runCurrent()
        assertSame(request, writes.last().second)
        assertNull(shell.editor.draft.value)
        assertEquals(ConfirmedChange.Saved, phone.state!!.awaitingRead)
        assertEquals(LoadStatus.Stale, phone.state!!.status)
        assertEquals(2, reads.size)
        offline = false
        phone.refresh()
        runCurrent()
        assertEquals(2, writes.size)
        assertEquals(3, reads.size)
        assertNull(phone.state!!.awaitingRead)
        assertEquals(Tab.Activity, shell.tab.value)
    }

    @Test fun editedFieldsUseOriginalVersionAndRefreshRejectedChoices() = runTest {
        val phone = open()
        edit(phone)
        val shell = phone.shell
        val category = shell.editor.draft.value!!.categories.single()
        shell.editor.chooseCategory(category)
        reply = { SaveResult.Invalid(mapOf(Field.Category to "Unavailable")) }
        shell.save()
        runCurrent()
        val first = writes.single().second as SaveRequest.Edit
        assertEquals("v1", first.expectedVersion)
        assertEquals(4520L, first.amount)
        assertEquals(12L, first.category!!.id)
        assertNull(first.description)
        assertEquals(2, choices)
        assertEquals("Unavailable", shell.editor.draft.value!!.errors[Field.Category])
        shell.editor.chooseCategory(null)
        reply = { SaveResult.Receipt(it.key, "edit", 1, "v2", setOf("2026-12")) }
        shell.save()
        runCurrent()
        assertNotEquals(first.key, writes.last().second.key)
        assertNull(shell.editor.draft.value)
        assertEquals(2, reads.size)
    }

    @Test fun deleteReauthorizationRestoresOnlyForSameVerifiedOwner() = runTest {
        val phone = open()
        phone.step(-1)
        runCurrent()
        edit(phone)
        val old = phone.shell
        old.delete()
        assertTrue(writes.isEmpty())
        old.editor.askDelete()
        reply = { Failure.Expired }
        old.delete()
        runCurrent()
        val request = writes.single().second as SaveRequest.Delete
        assertEquals("v1", request.expectedVersion)
        assertNull(old.editor.draft.value)
        reauthorize(phone)
        assertEquals(null to YearMonth.from(today), reads[2])
        assertEquals(7L to YearMonth.of(2026, 11), reads[3])
        assertSame(request, phone.shell.editor.draft.value!!.pending)
        old.delete()
        runCurrent()
        assertEquals(1, writes.size)
        phone.shell.delete()
        runCurrent()
        assertSame(request, writes.last().second)
        owner = 8L
        reauthorize(phone)
        assertEquals(5, reads.size)
        assertNull(phone.shell.editor.draft.value)
        assertEquals(8L, phone.month!!.ownerId)
        assertEquals(2, writes.size)
    }

    @Test fun lockIgnoresLateReceiptAndExplicitSignOutErasesIntent() = runTest {
        val phone = open()
        edit(phone)
        lateinit var late: Continuation<SaveResult>
        reply = { suspendCoroutine { late = it } }
        phone.shell.save()
        runCurrent()
        val operation = writes.single().second
        phone.pause()
        elapsed = 300_000
        today = today.plusMonths(1)
        phone.resume()
        phone.shell.save()
        assertEquals(Phase.Locked, phone.phase)
        late.resume(SaveResult.Receipt(operation.key, "edit", 1, "v2", setOf("2026-12")))
        runCurrent()
        assertEquals(1, reads.size)
        phone.unlocked(true)
        runCurrent()
        assertEquals(YearMonth.of(2026, 12), phone.state!!.period)
        assertSame(operation, phone.shell.editor.draft.value!!.pending)
        assertEquals(Failure.Unconfirmed, phone.shell.editor.draft.value!!.failure)
        phone.signOut()
        runCurrent()
        reauthorize(phone)
        assertNull(phone.shell.editor.draft.value)
        assertEquals(1, writes.size)
    }

    @Test fun revocationDisablesWritesAndRemovesDraft() = runTest {
        val phone = open()
        edit(phone)
        reply = { Failure.Denied }
        phone.shell.save()
        runCurrent()
        assertFalse(phone.writable)
        assertNull(phone.shell.editor.draft.value)
        assertNull(phone.month!!.choices)
        phone.refresh()
        runCurrent()
        assertTrue(phone.writable)
        edit(phone)
        enabled = false
        phone.refresh()
        runCurrent()
        assertFalse(phone.writable)
        assertNull(phone.shell.editor.draft.value)
        assertEquals(1, writes.size)
    }
}
