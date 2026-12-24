package ca.scorptech.nyx.access

import java.io.IOException
import java.net.UnknownHostException
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.*
import org.junit.Test

class GrantApiTest {
    private val origin = "https://nyx.invalid"
    private val reply = """{"access_token":"a","refresh_token":"r","token_type":"Bearer","expires_in":900}"""

    @Test
    fun codeExchangeRenewalAndRevocationUsePublicClientForms() {
        val requests = mutableListOf<Pair<String, String>>()
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("POST", request.method)
            assertNull(request.header("Authorization"))
            val body = checkNotNull(request.body)
            assertTrue(body.isOneShot())
            val buffer = Buffer()
            body.writeTo(buffer)
            requests += request.url.toString() to buffer.readUtf8()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").body(reply.toResponseBody()).build()
        }.build()
        val service = GrantApi(origin, http)
        assertEquals("a", service.exchange("temporary", "verifier")?.access)
        assertEquals("r", service.rotate("original")?.refresh)
        assertTrue(service.revoke("r"))
        val base = "$origin/expense-tracker/o/"
        assertEquals(listOf(base + "token/", base + "token/", base + "revoke/"), requests.map { it.first })
        val forms = requests.map { it.second.split("&").toSet() }
        assertEquals(
            setOf("grant_type=authorization_code", "code=temporary", "code_verifier=verifier",
                "client_id=nyx-lab", "redirect_uri=https%3A%2F%2Fnyx.invalid%2Fnyx%2Fcallback"),
            forms[0],
        )
        assertEquals(setOf("grant_type=refresh_token", "refresh_token=original", "client_id=nyx-lab"), forms[1])
        assertEquals(setOf("token=r", "token_type_hint=refresh_token", "client_id=nyx-lab"), forms[2])
    }

    @Test
    fun failedRotationIsNeverRetried() {
        var attempts = 0
        val http = OkHttpClient.Builder().addInterceptor {
            attempts++
            throw IOException("connection lost")
        }.build()
        assertNull(GrantApi(origin, http).rotate("refresh"))
        assertEquals(1, attempts)
    }

    @Test
    fun onlyUnsentRenewalCanBeRetriedAfterNameResolutionFailure() {
        for (started in listOf(false, true)) {
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                if (started) checkNotNull(chain.request().body).writeTo(Buffer())
                throw UnknownHostException()
            }.build()
            val api = GrantApi(origin, client)
            assertNull(api.exchange("code", "verifier"))
            assertFalse(api.revoke("test"))
            if (started) assertNull(api.rotate("test"))
            else assertTrue(runCatching { api.rotate("test") }.exceptionOrNull() is RenewalNotSent)
        }
    }

    @Test
    fun exchangeRejectsOverbroadMalformedAndRejectedReplies() {
        for ((status, payload) in listOf(
            200 to reply.replace("Bearer", "Basic"),
            200 to reply.replace("}", ""","scope":"read write"}"""),
            200 to "{}",
            401 to reply,
        )) {
            val http = OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(status).message("test").body(payload.toResponseBody()).build()
            }.build()
            assertNull(GrantApi(origin, http).exchange("code", "verifier"))
        }
    }
}
