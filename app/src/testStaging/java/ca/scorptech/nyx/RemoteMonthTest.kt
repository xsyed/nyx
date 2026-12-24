package ca.scorptech.nyx

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class RemoteMonthTest {
    private val server = MockWebServer()
    private val origin = server.url("/").toString().removeSuffix("/")
    private val calls = mutableListOf<String?>()
    private val source = RemoteMonth(origin) { rejected ->
        calls += rejected
        if (rejected == null) "first" else "renewed"
    }
    private val examples = Json.parseToJsonElement(
        checkNotNull(javaClass.getResourceAsStream("/mobile-v1.json")).bufferedReader().use { it.readText() }
    ).jsonObject.getValue("examples").jsonObject
    private fun body(name: String) = examples.getValue(name).jsonObject.getValue("response").jsonObject.getValue("body").jsonObject
    private fun send(json: String) = server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(json))
    private val today = LocalDate.parse("2026-12-01")

    @After fun stop() = server.shutdown()

    @Test fun snapshotDecodesExactAmounts() = runBlocking {
        for (name in listOf("stream", "five_rows", "cross_month", "one_point", "absent_month", "empty_month")) {
            val body = body(name)
            send(body.toString())
            val loaded = source.first(LocalDate.parse(body.getValue("today").jsonPrimitive.content))
            assertEquals(body.getValue("summary").jsonObject.getValue("net_hundredths").jsonPrimitive.long, loaded.summary.net)
            assertEquals(body.getValue("month_id").jsonPrimitive.longOrNull, loaded.monthId)
            assertEquals("Bearer first", server.takeRequest().getHeader("Authorization"))
        }
        val exact = 9007199254740993L
        send(body("five_rows").toString().replace("77000", exact.toString()))
        assertEquals(exact, source.first(today).summary.net)
    }

    @Test fun retriesOnceOnlyAfterUnauthorized() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401))
        send(body("five_rows").toString())
        assertEquals(77000L, source.first(today).summary.net)
        assertEquals(listOf(null, "first"), calls)
        for (token in listOf("first", "renewed")) {
            val request = server.takeRequest()
            assertEquals("/expense-tracker/api/mobile/v1/months/2026-12/?today=2026-12-01", request.path)
            assertEquals("Bearer $token", request.getHeader("Authorization"))
        }
        repeat(2) { server.enqueue(MockResponse().setResponseCode(401)) }
        assertTrue(runCatching { source.first(today) }.exceptionOrNull() is SignInRequired)
        assertEquals(4, server.requestCount)
    }

    @Test fun deniedReadDoesNotRequestRenewalOrSignOut() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403).setBody(body("five_rows").toString()))
        assertTrue(runCatching { source.first(today) }.exceptionOrNull() is BalanceDenied)
        assertEquals(listOf<String?>(null), calls)
        assertEquals(1, server.requestCount)
    }

    @Test fun rejectsWrongOwnerInvalidDataAndRedirects() = runBlocking {
        val json = body("five_rows").toString()
        send(json)
        assertTrue(runCatching { source.read(999, YearMonth.from(today), today) }.isFailure)
        for (bad in listOf("{}", json.replace("77000", "77.4"), json.replace("unassigned", "unknown"),
            json.replace("\"date\":\"2026-12-01\"", "\"date\":\"2026-12-44\""))) {
            send(bad)
            assertTrue(runCatching { source.first(today) }.isFailure)
        }
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/wrong"))
        assertTrue(runCatching { source.first(today) }.isFailure)
        assertEquals(6, server.requestCount)
    }

    @Test fun lockBoundaryIncludesSleepAndDoesNotRestartWhileAway() {
        val time = AwayTime()
        time.leave(50)
        assertFalse(time.expired(300049))
        time.leave(50)
        time.leave(250000)
        assertTrue(time.expired(300050))
        assertFalse(time.expired(600050))
    }
}
