package ca.scorptech.nyx

import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.scorptech.nyx.access.PhoneAccess
import ca.scorptech.nyx.access.PhoneSession
import ca.scorptech.nyx.month.LoadStatus
import ca.scorptech.nyx.month.Month
import ca.scorptech.nyx.month.MonthState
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

internal class PhoneModel(
    private val session: PhoneAccess,
    private val read: suspend (Long?, YearMonth, LocalDate) -> Month,
    private val elapsed: () -> Long,
    private val currentDate: () -> LocalDate,
) : ViewModel() {
    constructor(session: PhoneSession) : this(session, monthReader(session), SystemClock::elapsedRealtime, LocalDate::now)

    private val away = AwayTime()
    private var request: Job? = null
    private var requestedDay: LocalDate? = null
    private var selected = false
    private var lockOnReturn = false
    var phase by mutableStateOf(if (session.hasGrant) Phase.Locked else Phase.SignedOut)
        private set
    var shell by mutableStateOf(ShellState(Tab.Balance))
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
            notice = "Check that Android verified the Nyx test link and that a browser is available."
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
        if (phase == Phase.Open || phase == Phase.Verifying) away.leave(elapsed())
    }

    fun resume() {
        val returning = away.started
        val needsLock = away.expired(elapsed())
        if (phase == Phase.Verifying && needsLock) lockOnReturn = true
        if (phase != Phase.Open) return
        if (needsLock) {
            request?.cancel()
            busy = false
            phase = Phase.Locked
        } else if ((returning && !busy) || requestedDay?.let { it != currentDate() } == true) {
            // A read started before midnight must use the new local day, even if still pending.
            refresh()
        }
    }

    fun unlocked(success: Boolean) {
        if (phase != Phase.Locked || !success) return
        phase = Phase.Open
        refresh()
    }

    fun refresh() {
        if (phase != Phase.Open) return
        val today = currentDate()
        load(state?.period?.takeIf { selected } ?: YearMonth.from(today), today)
    }

    fun step(months: Int) {
        if (phase != Phase.Open || !shellAllowed) return
        require(months == -1 || months == 1)
        val active = state ?: return
        val target = active.period.plusMonths(months.toLong())
        if (target !in active.earliest..active.latest) return
        selected = true
        load(target, currentDate())
    }

    private fun load(target: YearMonth, today: LocalDate) {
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
                snapshot = active.snapshot?.takeIf { active.period == target },
                status = if (retry) LoadStatus.Retrying else LoadStatus.Loading,
            )
        }
        state = loading
        notice = null
        busy = true
        request = viewModelScope.launch {
            try {
                val loaded = read(loading?.ownerId, target, today)
                ensureActive()
                require(loaded.ownerId > 0 && (loading == null || loaded.ownerId == loading.ownerId))
                require(loaded.period == target.toString() && loaded.today == today.toString())
                val first = YearMonth.parse(loaded.earliestPeriod)
                val last = YearMonth.parse(loaded.latestPeriod)
                require(first <= last)
                shell.insights.accept(loaded.spending)
                state = MonthState(
                    loaded.ownerId, target, minOf(first, local, target), maxOf(last, local, target),
                    snapshot = loaded, direction = loading?.direction ?: 0, status = LoadStatus.Ready,
                )
                shellAllowed = true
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
        shellAllowed = false
        denials++
        state = loading?.copy(snapshot = null, status = LoadStatus.Failed)
        notice = message
    }

    fun signOut(expired: Boolean = false) {
        if (phase != Phase.Open && phase != Phase.Locked) return
        phase = Phase.SigningOut
        request?.cancel()
        state = null
        requestedDay = null
        shellAllowed = false
        selected = false
        shell.clear()
        shell = ShellState(Tab.Balance)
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
