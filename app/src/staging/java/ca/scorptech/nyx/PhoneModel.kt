package ca.scorptech.nyx

import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.scorptech.nyx.access.PhoneAccess
import ca.scorptech.nyx.access.PhoneSession
import ca.scorptech.nyx.feature.editor.EntryDraft
import ca.scorptech.nyx.feature.editor.Field
import ca.scorptech.nyx.feature.editor.SaveRequest
import ca.scorptech.nyx.feature.editor.SaveResult
import ca.scorptech.nyx.feature.editor.SaveResult.Failure
import ca.scorptech.nyx.month.*
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.*

internal enum class Phase { SignedOut, Browser, Verifying, Locked, Open, SigningOut }

internal class AwayTime {
    private var start: Long? = null
    val started get() = start != null
    fun leave(now: Long) { if (start == null) start = now }
    fun expired(now: Long): Boolean {
        val since = start ?: return false
        start = null
        return now - since >= 300_000
    }
}

private fun monthReader(session: PhoneSession): suspend (Long?, YearMonth, LocalDate) -> Month {
    val source = RemoteMonth(BuildConfig.NYX_ORIGIN, session::token)
    return { owner, period, day -> owner?.let { source.read(it, period, day) } ?: source.first(day) }
}

internal interface PhoneEditor {
    suspend fun withChoices(month: Month): Month
    suspend fun save(ownerId: Long, request: SaveRequest): SaveResult
}

internal class PhoneModel(
    private val session: PhoneAccess,
    private val read: suspend (Long?, YearMonth, LocalDate) -> Month,
    private val elapsed: () -> Long,
    private val currentDate: () -> LocalDate,
    private val remote: PhoneEditor? = null,
    preloadNeighbors: Boolean = false,
) : ViewModel() {
    constructor(session: PhoneSession) : this(
        session, monthReader(session), SystemClock::elapsedRealtime, LocalDate::now,
        if (BuildConfig.BUILD_TYPE == "release") RemoteEditor(BuildConfig.NYX_ORIGIN, session::token) else null,
        preloadNeighbors = true,
    )

    private val away = AwayTime()
    private var paused = false
    private val neighbors = if (preloadNeighbors) MonthNeighbors(viewModelScope, read, ::preloadFailed) else null

    // An unavailable adjacent month must not interrupt the current view. Access loss applies to all months.
    private fun preloadFailed(error: Exception) {
        when (error) {
            is SignInRequired -> signOut(expired = true)
            is BalanceDenied, is MonthOwnerMismatch -> {
                request?.cancel()
                busy = false
                hideShell(state, if (error is BalanceDenied) "Access to Balance was denied." else "Balance unavailable.")
            }
        }
    }

    private var request: Job? = null
    private var write: Job? = null
    private var suspendedDraft: Pair<YearMonth, EntryDraft>? = null
    private var requestedDay: LocalDate? = null
    private var selected = false
    private var lockOnReturn = false
    var phase by mutableStateOf(if (session.hasGrant) Phase.Locked else Phase.SignedOut)
        private set
    // Survive activity recreation and prompt-related pauses without prompting again.
    private var initialUnlockPending = phase == Phase.Locked
    var unlocking by mutableStateOf(false)
        private set
    var shell by mutableStateOf(newShell())
        private set
    var state by mutableStateOf<MonthState?>(null)
        private set
    // A missing snapshot during navigation still has a verified owner and usable bounds.
    var shellAllowed by mutableStateOf(false)
        private set
    // A denial and recovery may both occur while the UI is covered. Invalidate old scroll either way.
    var denials by mutableIntStateOf(0)
        private set
    val month get() = state?.snapshot
    val writable get() = remote != null && shellAllowed && month?.mobileWritesEnabled == true
    var notice by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var unconfirmed by mutableStateOf(false)
        private set

    fun begin(launch: (Intent) -> Unit) {
        if (phase != Phase.SignedOut) return
        try {
            notice = null
            lockOnReturn = false
            phase = Phase.Browser
            session.signIn(launch)
        } catch (_: RuntimeException) {
            phase = Phase.SignedOut
            notice = "Check that Android verified the Nyx link and that a browser is available."
        }
    }

    fun complete(data: Intent?) {
        if (phase != Phase.Browser) return
        phase = Phase.Verifying
        viewModelScope.launch {
            if (session.complete(data)) {
                unconfirmed = false
                phase = if (lockOnReturn) Phase.Locked else Phase.Open
                // If verification finished in the background, resume must check the lock first.
                if (!away.started) refresh()
            } else {
                phase = Phase.SignedOut
                notice = "Sign-in didn’t finish. Try again."
            }
        }
    }

    fun pause() {
        paused = true
        neighbors?.clear()
        if (phase == Phase.Open || phase == Phase.Verifying) away.leave(elapsed())
    }

    fun resume() {
        paused = false
        val returning = away.started
        val needsLock = away.expired(elapsed())
        if (phase == Phase.Verifying && needsLock) lockOnReturn = true
        if (phase != Phase.Open) return
        if (needsLock) {
            request?.cancel()
            write?.cancel()
            if (shell.editor.draft.value?.saving == true) shell.editor.fail(Failure.Unconfirmed)
            busy = false
            phase = Phase.Locked
        } else if ((returning && !busy) || requestedDay?.let { it != currentDate() } == true) {
            // A read started before midnight must use the new local day, even if still pending.
            refresh()
        }
    }

    fun requestUnlock(automatic: Boolean, launch: () -> Unit) {
        if (phase != Phase.Locked || paused || unlocking || (automatic && !initialUnlockPending)) return
        initialUnlockPending = false
        unlocking = true
        try {
            launch()
        } catch (_: IllegalStateException) {
            // The host may have saved its state between composition and the system call.
            unlocking = false
        }
    }

    fun unlocked(success: Boolean) {
        initialUnlockPending = false
        unlocking = false
        if (phase != Phase.Locked || !success) return
        phase = Phase.Open
        // Android may return a credential result before the activity resumes.
        if (paused) away.leave(elapsed()) else refresh()
    }

    fun refresh() {
        val draft = shell.editor.draft.value
        if (phase != Phase.Open || draft?.saving == true) return
        val today = currentDate()
        neighbors?.clear()
        val retain = selected || draft != null || state?.savedAwaitingRead == true
        load(state?.period?.takeIf { retain } ?: YearMonth.from(today), today)
    }

    fun step(months: Int) {
        if (phase != Phase.Open || away.started || !shellAllowed || shell.editor.draft.value != null) return
        require(months == -1 || months == 1)
        val active = state ?: return
        val target = active.period.plusMonths(months.toLong())
        if (target !in active.earliest..active.latest) return
        selected = true
        val today = currentDate()
        load(target, today, preview = neighbors?.move(active, target, today))
    }

    private fun newShell(): ShellState {
        lateinit var current: ShellState
        current = ShellState(
            Tab.Balance,
            save = { if (shell === current) submit(delete = false) },
            delete = { if (shell === current) submit(delete = true) },
            editorOpened = { if (shell === current) refreshChoices() },
        )
        return current
    }

    private fun refreshChoices() {
        val active = state ?: return
        if (phase != Phase.Open || !writable || active.status != LoadStatus.Ready) return
        val draft = shell.editor.draft.value ?: return
        if (draft.ownerId != active.ownerId || draft.saving) return
        val today = currentDate()
        load(active.period, today, choicesOnly = month?.today == today.toString())
    }

    private fun submit(delete: Boolean) {
        val service = remote ?: return
        val active = state ?: return
        if (phase != Phase.Open || !writable || active.status != LoadStatus.Ready ||
            active.savedAwaitingRead || active.snapshot?.choices == null) return
        val editor = shell.editor
        val operation = (if (delete) editor.beginDelete(active.ownerId) else editor.beginSave(active.ownerId))
            ?: return
        neighbors?.clear()
        write = viewModelScope.launch {
            val result = try {
                service.save(active.ownerId, operation)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: SignInRequired) {
                Failure.Expired
            } catch (_: IOException) {
                Failure.Unconfirmed
            }
            ensureActive()
            val draft = editor.draft.value ?: return@launch
            if (shell.editor !== editor || draft.pending !== operation || draft.ownerId != active.ownerId) return@launch
            when (result) {
                is SaveResult.Receipt -> {
                    if (!result.matches(operation, draft.period)) {
                        editor.fail(Failure.Unconfirmed)
                        return@launch
                    }
                    editor.clear()
                    val change = if (delete) ConfirmedChange.Deleted else ConfirmedChange.Saved
                    state = active.copy(awaitingRead = change)
                    load(active.period, currentDate())
                }
                is SaveResult.Invalid -> {
                    editor.reject(result)
                    if (Field.Category in result.fields || Field.Account in result.fields) refreshChoices()
                }
                Failure.Denied -> {
                    editor.clear()
                    state = active.copy(snapshot = active.snapshot.withEditorAccess(choices = null, writable = false))
                }
                is Failure -> {
                    editor.fail(result)
                    if (result == Failure.Expired) signOut(expired = true)
                }
            }
        }
    }

    private fun load(target: YearMonth, today: LocalDate, choicesOnly: Boolean = false, preview: Month? = null) {
        request?.cancel()
        requestedDay = today
        val local = YearMonth.from(today)
        // Only a successful first read can establish the owner for this grant.
        val loading = state?.let { active ->
            val retry = active.period == target &&
                (active.status == LoadStatus.Stale || active.status == LoadStatus.Retrying)
            active.copy(
                period = target,
                earliest = minOf(active.earliest, local),
                latest = maxOf(active.latest, local),
                direction = target.compareTo(active.period).coerceIn(-1, 1),
                snapshot = if (active.period == target) active.snapshot else preview,
                awaitingRead = active.awaitingRead.takeIf { active.period == target },
                status = if (retry) LoadStatus.Retrying else LoadStatus.Loading,
            )
        }
        preview?.let { shell.insights.registerArtwork(it.spending) }
        state = loading
        notice = null
        busy = true
        request = viewModelScope.launch {
            try {
                val snapshot = when {
                    choicesOnly -> requireNotNull(loading?.snapshot)
                    loading != null && neighbors != null -> neighbors.read(loading.ownerId, target, today)
                    else -> read(loading?.ownerId, target, today)
                }
                ensureActive()
                require(snapshot.ownerId > 0 && (loading == null || snapshot.ownerId == loading.ownerId))
                require(snapshot.period == target.toString() && snapshot.today == today.toString())
                val first = YearMonth.parse(snapshot.earliestPeriod)
                val last = YearMonth.parse(snapshot.latestPeriod)
                require(first <= last)
                val service = remote?.takeIf { snapshot.mobileWritesEnabled }
                val loaded = if (service != null && shell.editor.draft.value != null) {
                    val joined = service.withChoices(snapshot)
                    ensureActive()
                    require(joined.ownerId == snapshot.ownerId && joined.period == snapshot.period)
                    snapshot.withEditorAccess(requireNotNull(joined.choices))
                } else snapshot
                if (service == null) shell.editor.clear() else shell.editor.refreshChoices(loaded)
                shell.insights.accept(loaded.spending)
                state = MonthState(
                    loaded.ownerId, target, minOf(first, local, target), maxOf(last, local, target),
                    snapshot = loaded, direction = loading?.direction ?: 0, status = LoadStatus.Ready,
                )
                shellAllowed = true
                // First verify the new grant on today's month, before even requesting the old period.
                val previous = suspendedDraft
                suspendedDraft = null
                if (service != null && previous != null && previous.second.ownerId == loaded.ownerId) {
                    shell.editor.restore(previous.second.copy(failure = null), loaded.ownerId)
                    if (previous.first != target) {
                        selected = true
                        load(previous.first, today)
                    } else refreshChoices()
                } else if (phase == Phase.Open && !away.started && today == currentDate()) {
                    neighbors?.preload(requireNotNull(state), today)
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: SignInRequired) {
                ensureActive()
                signOut(expired = true)
            } catch (_: BalanceDenied) {
                ensureActive()
                hideShell(loading, "Access to Balance was denied.")
            } catch (_: IOException) {
                ensureActive()
                state = loading?.copy(status = if (month == null) LoadStatus.Failed else LoadStatus.Stale)
                notice = if (month == null) "Balance unavailable." else "Out of date. Check your connection."
            } catch (_: Exception) {
                ensureActive()
                // Includes invalid wire responses such as a mismatched owner.
                hideShell(loading, "Balance unavailable.")
            } finally {
                if (isActive) busy = false
            }
        }
    }

    private fun hideShell(loading: MonthState?, message: String) {
        neighbors?.clear()
        shellAllowed = false
        suspendedDraft = null
        shell.editor.clear()
        shell.insights.discardPicker()
        denials++
        state = loading?.copy(snapshot = null, status = LoadStatus.Failed)
        notice = message
    }

    fun signOut(expired: Boolean = false) {
        if (phase != Phase.Open && phase != Phase.Locked) return
        neighbors?.clear()
        phase = Phase.SigningOut
        request?.cancel()
        write?.cancel()
        suspendedDraft = if (expired && writable) {
            shell.editor.draft.value?.let { requireNotNull(state).period to it }
        } else null
        state = null
        requestedDay = null
        shellAllowed = false
        selected = false
        shell.clear()
        shell = newShell()
        busy = false
        notice = null
        viewModelScope.launch {
            unconfirmed = !session.signOut()
            phase = Phase.SignedOut
            if (expired) notice = "Access ended. Sign in again."
        }
    }

    override fun onCleared() = session.close()
}
