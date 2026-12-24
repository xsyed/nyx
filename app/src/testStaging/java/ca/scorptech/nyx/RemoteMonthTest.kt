package ca.scorptech.nyx

import ca.scorptech.nyx.feature.insights.spendingEntries
import ca.scorptech.nyx.month.budgetEntries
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

    @Test fun writePermissionRequiresAnExplicitBoolean() {
        val body = body("five_rows") - "mobile_writes_enabled"
        fun enabled(value: JsonElement? = null): Boolean {
            val json = if (value == null) body else body + ("mobile_writes_enabled" to value)
            return JsonObject(json).decodeSnapshot(null, YearMonth.from(today), today).mobileWritesEnabled
        }
        assertFalse(enabled())
        assertFalse(enabled(JsonPrimitive(false)))
        assertTrue(enabled(JsonPrimitive(true)))
        for (invalid in listOf(JsonPrimitive("true"), JsonPrimitive(1), JsonNull)) {
            assertTrue(runCatching { enabled(invalid) }.isFailure)
        }
    }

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

    @Test fun rejectsIncompleteInsightsAndInvalidSpendingKeys() = runBlocking {
        rejectChanges("empty_month",
            "\"categories\":[]," to "",
            ",\"lines\":[]" to "",
            "\"extra_budget_entries\":[]," to "",
            ",\"goals\":[]" to "",
        )
        rejectChanges("five_rows",
            "\"total_hundredths\":23000" to "\"total_hundredths\":\"23000\"",
            "\"total_hundredths\":23000" to "\"total_hundredths\":23001",
            "\"id\":4,\"name\":\"Other\"" to "\"id\":1,\"name\":\"Other\"",
            "\"id\":4,\"name\":\"Other\"" to "\"id\":0,\"name\":\"Other\"",
            "\"Other\",\"direction\":\"expense\"," to "\"Other\",",
            "\"Other\",\"direction\":\"expense\"" to "\"Other\",\"direction\":\"income\"",
            "\"buckets\":[{\"category\":{\"id\":1" to "\"buckets\":[{\"category\":{\"id\":8",
            "\"category\":null,\"amount_hundredths\":475" to "\"category\":null,\"amount_hundredths\":475.0",
            "\"buckets\":[" to "\"buckets\":[{\"category\":null,\"amount_hundredths\":0},",
            "\"buckets\":[" to "\"buckets\":[{\"category\":{\"id\":4,\"name\":\"Other\",\"direction\":\"expense\"},\"amount_hundredths\":1},",
        )
    }

    @Test fun rejectsIncorrectBudgetReferencesAndExtras() = runBlocking {
        rejectChanges("five_rows",
            "\"left_hundredths\":7475" to "\"left_hundredths\":\"7475\"",
            "\"limit_hundredths\":20000" to "\"limit_hundredths\":-1",
            "\"spent_hundredths\":12525" to "\"spent_hundredths\":1e2",
            "[202]" to "[\"202\"]",
            "[202]" to "[202,202]",
            "[202]" to "[203]",
            "[202]" to "[202,999]",
            "[202]" to "[]",
        )
        val line = body("cross_month").getValue("budgets").jsonObject.getValue("lines").jsonArray.single()
        rejectChanges("cross_month",
            "\"entry_ids\":[]" to "\"entry_ids\":[302]",
            "[$line]" to "[$line,$line]",
        )
        val extra = body("absent_month").getValue("extra_budget_entries").jsonArray.single()
        rejectChanges("absent_month",
            "[$extra]" to "[$extra,$extra]",
            "[302]" to "[]",
            "\"id\":302" to "\"id\":\"302\"",
            "\"assigned_period\":\"2026-12\"" to "\"assigned_period\":\"2027-01\"",
            "\"assigned_period\":\"2026-12\"" to "\"assigned_period\":\"2026-13\"",
            "\"date\":\"2027-01-01\",\"description\"" to "\"date\":\"2026-12-31\",\"description\"",
            "\"amount_hundredths\":4500" to "\"amount_hundredths\":0",
            "\"account\":{\"id\":1" to "\"account\":{\"id\":0",
        )
    }

    @Test fun rejectsInvalidGoalIdentityAndBasis() = runBlocking {
        rejectChanges("five_rows",
            "\"id\":22" to "\"id\":21",
            "\"id\":22" to "\"id\":-1",
            "\"kind\":\"savings\"" to "\"kind\":\"unknown\"",
            "\"basis\":\"month\"" to "\"basis\":\"to_date\"",
            "\"period\":\"2026-12\",\"deadline\"" to "\"period\":\"2026-11\",\"deadline\"",
            "\"period\":null," to "",
            ",\"deadline\":null" to "",
            "\"deadline\":\"2026-12-31\"" to "\"deadline\":\"2026-02-29\"",
            "\"progress_hundredths\":12525" to "\"progress_hundredths\":\"12525\"",
        )
    }

    @Test fun retainsZeroLimitsOverageAndExactGoalProgress() = runBlocking {
        val exact = 9007199254740993L
        send(body("five_rows").toString()
            .replace("\"allocated_hundredths\":20000", "\"allocated_hundredths\":0")
            .replace("\"limit_hundredths\":20000", "\"limit_hundredths\":0")
            .replace("7475", "-12525")
            .replace("\"kind\":\"savings\"", "\"kind\":\"debt\"")
            .replace("\"target_hundredths\":15000", "\"target_hundredths\":0")
            .replace("\"progress_hundredths\":10000", "\"progress_hundredths\":$exact"))
        val snapshot = source.first(today)
        assertEquals(0L, snapshot.budgets.allocated)
        assertEquals(-12525L, snapshot.budgets.left)
        assertEquals(-12525L, snapshot.budgets.lines.single().remaining)
        assertEquals(0L, snapshot.goals.last().target)
        assertEquals(exact, snapshot.goals.last().progress)
    }

    @Test fun legacyMarkersRequireTheExactException() = runBlocking {
        val zero = body("one_point").toString()
            .replace("45500", "50000")
            .replace("\"expenses_hundredths\":4500", "\"expenses_hundredths\":0")
            .replace("\"total_hundredths\":4500", "\"total_hundredths\":0")
            .replace("\"amount_hundredths\":4500", "\"amount_hundredths\":0")
            .replaceFirst("\"id\":302", "\"id\":302,\"legacy_zero\":true")
        send(zero)
        assertEquals(0L, source.first(today).spendingEntries(1L).single().amount)
        val savings = body("five_rows").toString().replace("\"progress_hundredths\":10000",
            "\"progress_hundredths\":-125,\"legacy_negative_progress\":true")
        send(savings)
        assertEquals(-125L, source.first(today).goals.last().progress)
        for (bad in listOf(
            zero.replace("\"legacy_zero\":true", "\"legacy_zero\":\"true\""),
            zero.replaceFirst("\"amount_hundredths\":0", "\"amount_hundredths\":-1"),
            savings.replace(",\"legacy_negative_progress\":true", ""),
            savings.replace("\"kind\":\"savings\"", "\"kind\":\"debt\""),
        )) {
            send(bad)
            assertTrue(runCatching { source.first(today) }.isFailure)
        }
        rejectChanges("five_rows",
            "\"id\":205" to "\"id\":205,\"legacy_zero\":true",
            "\"id\":202" to "\"id\":202,\"legacy_category\":true",
            "\"id\":22," to "\"id\":22,\"legacy_negative_progress\":true,",
        )
    }

    @Test fun mismatchedExpenseIsUncategorizedButKeepsItsDatedBudgetLine() = runBlocking {
        val food = body("one_point").getValue("spending").jsonObject.getValue("categories").jsonArray.single()
        val salary = """{"id":3,"name":"Salary","direction":"income","expense_type":null}"""
        fun legacy(name: String) = body(name).toString()
            .replace("\"buckets\":[{\"category\":$food", "\"buckets\":[{\"category\":null")
            .replace("\"category\":$food", "\"category\":$salary")
            .replace("\"id\":302", "\"id\":302,\"legacy_category\":true")
        val december = legacy("one_point")
        send(december)
        val purchase = source.first(today).spendingEntries(0L).single()
        assertEquals("income", purchase.category?.direction)
        val january = legacy("absent_month")
        send(january)
        val month = source.first(LocalDate.of(2027, 1, 1))
        assertEquals(4500L, month.budgets.covered)
        assertEquals(purchase, month.budgetEntries(month.budgets.lines.single()).single())
        send(december.replace(",\"legacy_category\":true", ""))
        assertTrue(runCatching { source.first(today) }.isFailure)
        send(january.replaceFirst("\"name\":\"Salary\"", "\"name\":\"Different\""))
        assertTrue(runCatching { source.first(LocalDate.of(2027, 1, 1)) }.isFailure)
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
