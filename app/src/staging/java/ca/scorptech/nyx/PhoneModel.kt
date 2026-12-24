package ca.scorptech.nyx

import android.content.Intent
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import ca.scorptech.nyx.access.PhoneSession
import ca.scorptech.nyx.month.Month
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.*

internal enum class Phase { SignedOut, Browser, Verifying, Locked, Open, SigningOut }

internal class AwayTime {
    private var start: Long? = null
    fun leave(now: Long) { if (start == null) start = now }
    fun expired(now: Long): Boolean {
        val since = start ?: return false
        start = null
        return now - since >= 300_000
    }
}

internal class PhoneModel(private val session: PhoneSession) : ViewModel() {
    private val source = RemoteMonth(BuildConfig.NYX_ORIGIN, session::token)
    private val away = AwayTime()
    private var request: Job? = null
    private var owner: Long? = null
    private var lockOnReturn = false
    var phase by mutableStateOf(if (session.hasGrant) Phase.Locked else Phase.SignedOut)
        private set
    var month by mutableStateOf<Month?>(null)
        private set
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
            launch(session.signIn())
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
                refresh()
            } else {
                phase = Phase.SignedOut
                notice = "Sign-in didn’t finish. Try again."
            }
        }
    }

    fun pause() {
        if (phase == Phase.Open || phase == Phase.Verifying) away.leave(SystemClock.elapsedRealtime())
    }

    fun resume() {
        val needsLock = away.expired(SystemClock.elapsedRealtime())
        if (phase == Phase.Verifying && needsLock) lockOnReturn = true
        if (phase != Phase.Open) return
        if (needsLock) {
            request?.cancel()
            phase = Phase.Locked
        } else if (!busy) refresh()
    }

    fun unlocked(success: Boolean) {
        if (phase != Phase.Locked || !success) return
        phase = Phase.Open
        refresh()
    }

    fun refresh() {
        if (phase != Phase.Open) return
        request?.cancel()
        val today = LocalDate.now()
        if (month?.period != YearMonth.from(today).toString()) month = null
        notice = null
        busy = true
        request = viewModelScope.launch {
            try {
                val loaded = owner?.let { source.read(it, YearMonth.from(today), today) } ?: source.first(today)
                ensureActive()
                owner = loaded.ownerId
                month = loaded
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: SignInRequired) {
                signOut(expired = true)
            } catch (_: IOException) {
                notice = if (month == null) "Balance unavailable." else "Out of date. Check your connection."
            } catch (_: Exception) {
                month = null
                notice = "Balance unavailable."
            } finally {
                if (isActive) busy = false
            }
        }
    }

    fun signOut(expired: Boolean = false) {
        if (phase != Phase.Open && phase != Phase.Locked) return
        phase = Phase.SigningOut
        month = null
        owner = null
        busy = false
        notice = null
        request?.cancel()
        viewModelScope.launch {
            unconfirmed = !session.signOut()
            phase = Phase.SignedOut
            if (expired) notice = "Access ended. Sign in again."
        }
    }

    override fun onCleared() = session.close()
}
