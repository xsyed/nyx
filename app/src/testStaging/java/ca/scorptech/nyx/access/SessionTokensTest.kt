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
