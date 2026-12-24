package ca.scorptech.nyx.access

import ca.scorptech.nyx.BuildConfig
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test

class ReleaseGrantTest {
    @Test fun signedClientRequiresExplicitReadAndWriteScope() {
        assertFalse(BuildConfig.DEBUG)
        assertEquals("ca.scorptech.nyx", BuildConfig.APPLICATION_ID)
        assertEquals("https://scorptech.ca", BuildConfig.NYX_ORIGIN)
        assertEquals("https://scorptech.ca/nyx/callback", GrantApi(BuildConfig.NYX_ORIGIN).callback)
        MockWebServer().use { server ->
            val api = GrantApi(server.url("/").toString().removeSuffix("/"))
            fun reply(scope: String) = MockResponse().setBody(
                """{"access_token":"example","refresh_token":"example2","token_type":"Bearer","expires_in":900,"scope":"$scope"}"""
            )
            server.enqueue(reply("read write"))
            assertNotNull(api.exchange("code", "verifier"))
            val request = server.takeRequest()
            assertEquals("/expense-tracker/o/token/", request.path)
            assertTrue(request.body.readUtf8().split('&').contains("client_id=nyx-android"))
            server.enqueue(reply("read"))
            assertNull(api.rotate("example2"))
        }
    }
}
