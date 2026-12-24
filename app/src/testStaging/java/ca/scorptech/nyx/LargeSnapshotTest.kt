package ca.scorptech.nyx

import ca.scorptech.nyx.feature.insights.focus
import ca.scorptech.nyx.feature.insights.key
import ca.scorptech.nyx.feature.insights.spendingEntries
import ca.scorptech.nyx.month.*
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class LargeSnapshotTest {
    private val today = LocalDate.of(2026, 12, 24)
    private val period = YearMonth.from(today)
    private val server = MockWebServer()
    private val source = RemoteMonth(server.url("/").toString().removeSuffix("/")) { "synthetic" }

    @After fun stop() = server.shutdown()

    @Test fun largeReadOnlySnapshot() = runBlocking {
        val examples = checkNotNull(javaClass.getResourceAsStream("/mobile-v1.json"))
            .bufferedReader().use { Json.parseToJsonElement(it.readText()) }
            .jsonObject.getValue("examples").jsonObject
        val stream = examples.getValue("stream").jsonObject.getValue("response").jsonObject.getValue("body")
        val ordinary = measure("stream", stream)
        assertEquals(30, ordinary.entries.size)
        assertEquals(15, ordinary.spending.categories.size)
        assertEquals(166000L, ordinary.summary.net)
        assertEquals(101100L, ordinary.budgets.left)
        val dates = ordinary.activityGroups()
        assertEquals(19, dates.size)
        assertEquals(listOf(12003L, 12002L, 12001L), dates.values.first().map { it.id })

        val heavy = measure("heavy", heavyPayload())
        assertEquals(1200, heavy.entries.size)
        assertEquals(100, heavy.spending.categories.size)
        assertEquals(100, heavy.spending.buckets.size)
        assertEquals(120_000_119_976L, heavy.summary.expenses)
        assertEquals(-120_000_119_976L, heavy.summary.net)
        assertEquals(heavy.summary.expenses, heavy.spending.buckets.sumOf { it.amount })
        val groups = heavy.activityGroups()
        assertEquals(24, groups.size)
        assertSame(groups, heavy.activityGroups())
        assertEquals(listOf(1200L, 1199L), heavy.recentEntries().map { it.id })
        assertSame(heavy.recentEntries(), heavy.recentEntries())
        val older = heavy.entries.single { it.id == 1100L }
        val newest = heavy.entries.single { it.id == 1200L }
        val edited = heavy.copy(entries = listOf(older, newest))
        assertEquals(listOf(newest, older), edited.recentEntries())
        assertEquals(edited.recentEntries(), edited.activityGroups().values.flatten())
        assertTrue(edited.copy(entries = emptyList()).recentEntries().isEmpty())
        assertEquals(24, heavy.summary.daily.size)
        var closing = 0L
        heavy.summary.daily.forEachIndexed { index, day ->
            assertEquals(period.atDay(index + 1).toString(), day.date)
            val rows = groups.getValue(day.date)
            assertEquals(50, rows.size)
            closing -= rows.sumOf { it.amount }
            assertEquals(closing, day.closing)
        }
        assertEquals((1200L downTo 1L).toList(), groups.values.flatten().map { it.id })
        val largest = checkNotNull(heavy.spending.focus(null))
        assertEquals(100L, largest.key)
        assertEquals(119_999_999_988L, largest.amount)
        assertEquals(largest.amount, heavy.spendingEntries(largest.key).sumOf { it.amount })
        assertEquals(288L, heavy.budgets.left)
        val budgetRows = heavy.budgetEntries(heavy.budgets.lines.single())
        assertEquals((1101L downTo 1L step 100L).toList(), budgetRows.map { it.id })
        assertEquals(1212L, budgetRows.sumOf { it.amount })
    }

    // Measure loopback GET through wire validation and model decoding. Exclude setup and warmup.
    private suspend fun measure(name: String, payload: JsonElement): Month {
        val body = payload.toString()
        val samples = 5
        val before = server.requestCount
        repeat(samples + 1) {
            server.enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(body))
        }
        val warmup = source.first(today)
        val start = System.nanoTime()
        var month = warmup
        repeat(samples) { month = source.read(warmup.ownerId, period, today) }
        val elapsed = System.nanoTime() - start
        val requests = server.requestCount - before
        assertEquals(samples + 1, requests)
        repeat(requests) {
            val request = server.takeRequest()
            assertEquals("GET", request.method)
            assertEquals("/expense-tracker/api/mobile/v1/months/$period/?today=$today", request.path)
        }
        println("Nyx JVM $name rows=${month.entries.size} categories=${month.spending.categories.size} " +
            "payload_bytes=${body.encodeToByteArray().size} warmup_gets=1 measured_gets=${requests - 1} " +
            "total_get_decode_ns=$elapsed mean_get_decode_ns=${elapsed / samples}")
        return month
    }

    private fun heavyPayload(): JsonObject {
        val catalog = (1L..100L).map { Category(it, "Category $it") }
        val entries = (1200 downTo 1).map { id ->
            val category = catalog[(id - 1) % catalog.size]
            Entry(
                id.toLong(), "2026-12-24T16:30:00.123456Z", period.atDay((id - 1) / 50 + 1).toString(),
                "Expense $id", "expense", if (category.id == 100L) 9_999_999_999L else 101L,
                category, period.toString(),
            )
        }
        val byCategory = entries.groupBy { it.category }
        val buckets = catalog.map { category ->
            Bucket(category, byCategory.getValue(category).sumOf { it.amount })
        }
        val covered = byCategory.getValue(catalog.first())
        val line = BudgetLine(catalog.first(), 1500, 1212, 288, covered.map { it.id })
        val expenses = entries.sumOf { it.amount }
        var closing = 0L
        val days = entries.groupBy { it.date }.toSortedMap().map { (date, rows) ->
            closing -= rows.sumOf { it.amount }
            Day(date, closing)
        }
        val snapshot = Month(
            ownerId = 1, monthId = 12, period = period.toString(), today = today.toString(),
            earliestPeriod = "2026-10", latestPeriod = period.toString(),
            summary = Summary(0, expenses, -expenses, days), entries = entries,
            spending = Spending(expenses, buckets, catalog),
            budgets = Budgets(line.limit, line.spent, line.remaining, listOf(line)),
        )
        val wire = Json { encodeDefaults = true }.encodeToJsonElement(snapshot).jsonObject
        return JsonObject(wire + ("label" to JsonPrimitive("December")))
    }
}
