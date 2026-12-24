package ca.scorptech.nyx.access

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class SessionTokensTest {
    private class Store(var value: String? = null) : RefreshStore {
        override val present: Boolean get() = value != null
        override fun load(): String = checkNotNull(value)
        override fun save(refresh: String) { value = refresh }
        override fun clear() { value = null }
    }

    @Test
    fun sessionRenewalIsShared() = runTest {
        val store = Store()
        val sent = CompletableDeferred<Unit>()
        val reply = CompletableDeferred<Grant>()
        val attempts = mutableListOf<String>()
        val tokens = SessionTokens(store, { 0L }) { refresh ->
            attempts += refresh
            sent.complete(Unit)
            reply.await()
        }
        assertTrue(tokens.authorize { Grant("first", "r1", 900) })
        assertEquals("first", tokens.token(null))
        val conflicts = List(5) { async { tokens.token("first") } }
        sent.await()
        assertNull(store.value)
        reply.complete(Grant("second", "r2", 900))
        assertEquals(List(5) { "second" }, conflicts.awaitAll())
        assertEquals("second", tokens.token("first"))
        assertEquals(listOf("r1"), attempts)
        assertEquals("r2", store.value)
    }

    @Test
    fun expiredOrColdAccessUsesOnlyTheNewestRefresh() = runTest {
        val store = Store()
        var time = 10L
        val requests = mutableListOf<String>()
        val phone = SessionTokens(store, { time }) {
            requests += it
            Grant("second", "r2", 900)
        }
        assertTrue(phone.authorize { Grant("first", "r1", 900) })
        time += 899_999
        assertEquals("first", phone.token(null))
        assertTrue(requests.isEmpty())
        time++
        assertEquals("second", phone.token(null))
        val cold = SessionTokens(store, { time }) {
            requests += it
            Grant("third", "r3", 900)
        }
        assertTrue(cold.hasGrant)
        assertEquals("third", cold.token(null))
        assertEquals(listOf("r1", "r2"), requests)
    }

    @Test
    fun rejectedUncertainOrUnrotatedCredentialsRequireFreshSignIn() = runTest {
        for (reply in listOf(null, Grant("second", "r1", 900), Grant("second", "r2", 901))) {
            val store = Store("r1")
            var attempts = 0
            val tokens = SessionTokens(store, { 0L }) {
                attempts++
                reply
            }
            assertNull(tokens.token(null))
            assertNull(tokens.token(null))
            assertEquals(1, attempts)
            assertFalse(tokens.hasGrant)
            assertFalse(store.present)
            assertTrue(tokens.authorize { Grant("fresh", "r3", 900) })
            assertEquals("fresh", tokens.token(null))
        }
    }

    @Test
    fun offlineBeforeTransmissionPreservesGrantUntilExplicitRetry() = runTest {
        var now = 0L
        val store = Store()
        var attempts = 0
        val tokens = SessionTokens(store, { now }) {
            assertEquals("r1", it)
            assertFalse(store.present)
            if (++attempts == 1) throw RenewalNotSent()
            Grant("second", "r2", 900)
        }
        assertTrue(tokens.authorize { Grant("first", "r1", 900) })
        now = 900_000
        assertTrue(runCatching { tokens.token(null) }.exceptionOrNull() is RenewalNotSent)
        assertTrue(tokens.hasGrant)
        assertEquals("r1", store.value)
        assertEquals(1, attempts)
        assertEquals("second", tokens.token(null))
        assertEquals("r2", store.value)
        assertEquals(2, attempts)
    }

    @Test
    fun concurrentOfflineReadersShareOneFailedConnection() = runTest {
        val store = Store("saved")
        val connecting = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var attempts = 0
        val tokens = SessionTokens(store, { 0L }) {
            if (++attempts == 1) {
                connecting.complete(Unit)
                release.await()
                throw RenewalNotSent()
            }
            Grant("new", "replacement", 900)
        }
        val readers = List(5) { async { runCatching { tokens.token(null) }.exceptionOrNull() } }
        connecting.await()
        release.complete(Unit)
        assertTrue(readers.awaitAll().all { it is RenewalNotSent })
        assertEquals(1, attempts)
        assertEquals("saved", store.value)
        assertEquals("new", tokens.token(null))
        assertEquals(2, attempts)
    }

    @Test
    fun offlineSignOutRemovesLocalAccessBeforeRevocation() = runTest {
        val store = Store()
        val tokens = SessionTokens(store, { 0L }) { error("unexpected renewal") }
        assertTrue(tokens.authorize { Grant("first", "r1", 900) })
        assertFalse(tokens.signOut {
            assertEquals("r1", it)
            assertFalse(store.present)
            assertFalse(tokens.hasGrant)
            false
        })
        assertNull(tokens.token(null))
    }

    @Test
    fun signOutDuringRotationRevokesOnlyTheNewGrant() = runTest {
        val store = Store("old")
        val rotating = CompletableDeferred<Unit>()
        val next = CompletableDeferred<Grant>()
        val tokens = SessionTokens(store, { 0L }) {
            rotating.complete(Unit)
            next.await()
        }
        val read = async { tokens.token(null) }
        rotating.await()
        val logout = async { tokens.signOut { it == "new" } }
        next.complete(Grant("access", "new", 900))
        read.await()
        assertTrue(logout.await())
        assertNull(tokens.token(null))
        assertFalse(store.present)
    }

    @Test
    fun failedCredentialPersistenceDiscardsPartialRotation() = runTest {
        val store = Store("old")
        val broken = object : RefreshStore by store {
            override fun save(refresh: String) {
                store.save(refresh)
                error("write failed")
            }
        }
        val tokens = SessionTokens(broken, { 0L }) { Grant("access", "new", 900) }
        assertNull(tokens.token(null))
        assertFalse(store.present)
        assertFalse(tokens.hasGrant)
    }
}
