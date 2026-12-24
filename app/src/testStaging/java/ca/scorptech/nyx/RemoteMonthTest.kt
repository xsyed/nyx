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

    @Test fun adjacentMonthRequestsIncludeMissingPeriods() = runBlocking {
        // Keep the phone in December. The missing January lies before a later February.
        val december = body("one_point") + ("latest_period" to JsonPrimitive("2027-02"))
        val january = YearMonth.of(2027, 1)
        val missing = body("absent_month")
        val summary = missing.getValue("summary").jsonObject
        val day = summary.getValue("daily").jsonArray.single().jsonObject
        val days = JsonArray(List(january.lengthOfMonth()) { index ->
            JsonObject(day + ("date" to JsonPrimitive(january.atDay(index + 1).toString())))
        })
        val gap = JsonObject(missing + mapOf(
            "today" to JsonPrimitive(today.toString()),
            "latest_period" to JsonPrimitive("2027-02"),
            "summary" to JsonObject(summary + ("daily" to days)),
        ))
        send(JsonObject(december).toString())
        val initial = source.first(today)
        assertEquals(45500L, initial.summary.net)
        assertEquals(listOf(302L, 301L), initial.summary.daily.single().adjustedEntryIds)
        send(gap.toString())
        val loaded = source.read(initial.ownerId, january, today)
        assertEquals("2027-01", loaded.period)
        assertNull(loaded.monthId)
        assertTrue(loaded.entries.isEmpty())
        assertEquals(31, loaded.summary.daily.size)
        assertEquals(4500L, loaded.budgets.covered)
        assertEquals(302L, loaded.extraBudgetEntries.single().id)

        // Reject a fallback to December and a January response clipped to another local date.
        for (bad in listOf(JsonObject(december), missing)) {
            send(bad.toString())
            assertTrue(runCatching { source.read(initial.ownerId, january, today) }.isFailure)
        }
        assertEquals(4, server.requestCount)
        for (period in listOf("2026-12", "2027-01", "2027-01", "2027-01")) {
            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/expense-tracker/api/mobile/v1/months/$period/?today=2026-12-01", request.path)
            assertEquals("Bearer first", request.getHeader("Authorization"))
        }
    }

    @Test fun duplicateNoticeUsesServerCountAndRetainsBothRows() = runBlocking {
        val original = body("five_rows")
        val entries = original.getValue("entries").jsonArray
        val secondPending = JsonObject(entries.first().jsonObject + ("id" to JsonPrimitive(206L)))
        for (count in listOf(1, 0)) {
            send(JsonObject(original + mapOf(
                "entries" to JsonArray(listOf(secondPending) + entries),
                "possible_duplicate_count" to JsonPrimitive(count),
            )).toString())
            val loaded = source.first(today)
            assertEquals(count, loaded.possibleDuplicateCount)
            assertEquals(listOf(206L, 205L), loaded.entries.take(2).map { it.id })
            assertEquals(77000L, loaded.summary.net)
        }
    }

    private suspend fun rejectChanges(name: String, vararg changes: Pair<String, String>) {
        val original = body(name)
        val date = LocalDate.parse(original.getValue("today").jsonPrimitive.content)
        val json = original.toString()
        for ((field, replacement) in changes) {
            val bad = json.replaceFirst(field, replacement)
            check(bad != json)
            send(bad)
            assertTrue("Accepted invalid $field", runCatching { source.first(date) }.isFailure)
        }
    }

    @Test fun rejectsInvalidLedgerIdentityAndCounts() = runBlocking {
        rejectChanges("five_rows",
            "\"month_id\":22" to "\"month_id\":null",
            "\"month_id\":22" to "\"month_id\":0",
            "\"id\":205" to "\"id\":204",
            "\"id\":205" to "\"id\":-1",
            "\"id\":205" to "\"id\":\"205\"",
            "\"amount_hundredths\":5000" to "\"amount_hundredths\":0",
            "\"amount_hundredths\":5000" to "\"amount_hundredths\":\"5000\"",
            "\"assigned_period\":\"2026-12\"" to "\"assigned_period\":\"2026-11\"",
            "\"date\":\"2026-12-01\",\"description\"" to "\"date\":\"2026-02-29\",\"description\"",
            "\"possible_duplicate_count\":0" to "\"possible_duplicate_count\":-1",
            "\"possible_duplicate_count\":0" to "\"possible_duplicate_count\":5",
            "\"possible_duplicate_count\":0," to "",
            "\"latest_period\":\"2026-12\"" to "\"latest_period\":\"2026-11\"",
        )
        rejectChanges("absent_month",
            "\"month_id\":null," to "",
            "\"possible_duplicate_count\":0" to "\"possible_duplicate_count\":1",
            "\"income_hundredths\":0" to "\"income_hundredths\":1",
        )
    }

    @Test fun rejectsInvalidDailyCoverageAndAdjustments() = runBlocking {
        rejectChanges("cross_month",
            "\"today\":\"2026-12-02\"" to "\"today\":\"2026-12-01\"",
            "\"date\":\"2026-12-02\"" to "\"date\":\"2026-12-03\"",
            "\"closing_hundredths\":45500" to "\"closing_hundredths\":45501",
            "[301]" to "[]",
            "[301]" to "[999]",
            "[301]" to "[301,301]",
            "[302]" to "[301]",
            "\"date\":\"2027-01-01\"" to "\"date\":\"2026-12-01\"",
        )
        rejectChanges("five_rows",
            "\"adjusted_entry_ids\":[]" to "\"adjusted_entry_ids\":[201]",
            "\"date\":\"2026-12-01\",\"description\"" to "\"date\":\"2026-12-02\",\"description\"",
        )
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
