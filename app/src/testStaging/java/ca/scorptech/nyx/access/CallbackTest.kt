package ca.scorptech.nyx.access

import org.junit.Assert.*
import org.junit.Test

class CallbackTest {
    private val callback = "https://nyx.invalid/nyx/callback"
    private val valid = "state=active&code=pass"

    @Test
    fun exactCallbackRequiresOneMatchingStateAndOneCode() {
        assertEquals("pass", callbackCode("$callback?$valid", callback, "active"))
        assertEquals("pass", callbackCode("$callback?code=pass&state=active", callback, "active"))
        for (raw in listOf(
            null, "", "not a link", "$callback?$valid#fragment",
            "https://other.invalid/nyx/callback?$valid", "http://nyx.invalid/nyx/callback?$valid",
            "$callback/?$valid", "$callback?state=old&code=pass", "$callback?code=pass",
            "$callback?state=active&code=", "$callback?state=active&error=access_denied",
            "$callback?$valid&code=another", "$callback?$valid&state=old", "$callback?$valid&error=invalid",
        )) assertNull(callbackCode(raw, callback, "active"))
    }
}
