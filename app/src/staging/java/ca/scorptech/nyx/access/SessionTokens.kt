package ca.scorptech.nyx.access

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal interface RefreshStore {
    val present: Boolean
    fun load(): String
    fun save(refresh: String)
    fun clear()
}

internal class Grant(val access: String, val refresh: String, val seconds: Long)

internal class SessionTokens(
    private val store: RefreshStore,
    private val elapsed: () -> Long,
    private val rotate: suspend (String) -> Grant?,
) {
    private val mutex = Mutex()
    private var access: String? = null
    private var deadline = 0L
    @Volatile private var unsentRenewals = 0L

    @Volatile
    var hasGrant = store.present
        private set

    suspend fun authorize(exchange: suspend () -> Grant?): Boolean = mutex.withLock {
        if (hasGrant) return@withLock false
        replace(null, exchange) != null
    }

    suspend fun token(rejected: String?): String? {
        val observed = unsentRenewals
        return mutex.withLock {
            if (!hasGrant) return@withLock null
            access?.let { if (it != rejected && elapsed() < deadline) return@withLock it }
            // Waiters share the failed connection attempt. A later request may try again.
            if (observed != unsentRenewals) throw RenewalNotSent()
            val refresh = consume() ?: return@withLock null
            try {
                replace(refresh) { rotate(refresh) }
            } catch (offline: RenewalNotSent) {
                if (!persist(refresh)) return@withLock null
                unsentRenewals++
                throw offline
            }
        }
    }

    suspend fun signOut(revoke: suspend (String) -> Boolean): Boolean = mutex.withLock {
        val refresh = consume() ?: return@withLock false
        revoke(refresh)
    }

    // Retire the old secret before sending it. Process loss must never replay a rotation.
    private fun consume(): String? {
        hasGrant = false
        access = null
        val previous = runCatching { store.load() }.getOrNull()
        return if (runCatching { store.clear() }.isSuccess) previous else null
    }

    private suspend fun replace(previous: String?, request: suspend () -> Grant?): String? {
        val sentAt = elapsed()
        val next = request() ?: return null
        if (next.access.isBlank() || next.refresh.isBlank() || next.refresh == previous ||
            next.seconds !in 1L..900L
        ) return null
        deadline = sentAt + next.seconds * 1000L
        if (elapsed() >= deadline) return null
        if (!persist(next.refresh)) return null
        access = next.access
        return next.access
    }

    private fun persist(refresh: String): Boolean {
        if (runCatching { store.save(refresh) }.isFailure) {
            runCatching { store.clear() }
            return false
        }
        hasGrant = true
        return true
    }
}
