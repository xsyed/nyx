package ca.scorptech.nyx

import android.content.res.AssetManager
import ca.scorptech.nyx.month.*
import ca.scorptech.nyx.feature.editor.*
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal class FixtureRepository(private val assets: AssetManager, private val fixture: String? = null) : MonthRepository {
    private val failNext = AtomicBoolean(fixture == "load-error")
    private val firstWrite = AtomicBoolean(true)
    private val failReload = AtomicBoolean(fixture == "save-retry" || fixture == "delete-retry")
    @Volatile var reviewed = false

    private fun source(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    private val ledger by lazy {
        val snapshot = Fixture.load(null, source(Fixture.ASSET)).month
        val extra = listOf("Clothes", "Childcare", "Insurance", "Education", "Personal care",
            "Internet", "Hobbies", "Donations", "Dining out")
        val catalog = snapshot.spending.categories + extra.mapIndexed { index, name ->
            Category(26L + index, name)
        }
        // Synthetic owner catalog and prior usage survive empty months.
        val choices = Choices(
            accounts = listOf(Account(11, "Checking"), Account(12, "Credit card"), Account(13, "Cash")),
            categories = catalog + Category(35, "Salary", "income"),
            recentCategoryIds = listOf(16L, 24L, 19L, 25L, 12L, 20L, 35L),
        )
        val base = snapshot.copy(spending = snapshot.spending.copy(categories = catalog), choices = choices)
        val month = when {
            fixture == "empty" -> base.copy(
                monthId = null, entries = emptyList(), spending = Spending(0, emptyList(), catalog),
                summary = Summary(0, 0, 0, base.summary.daily.map { Day(it.date, 0) }),
                budgets = Budgets(0, 0, 0),
            )
            // Enough distinct rows for sustained flings on a high-refresh display.
            fixture == "long-activity" -> base.copy(entries = List(1200) { i ->
                val row = base.entries[i % base.entries.size]
                row.copy(id = 100_000L + i, date = base.period + "-%02d".format(java.util.Locale.ROOT, 24 - i / 50),
                    description = "Store $i · ${row.description} payment")
            })
            fixture == "review" -> {
                val neutral = Entry(13000, "synthetic", "2027-01-01",
                    "Imported purchase " + "with a long description ".repeat(8),
                    "unassigned", 5000, null)
                val matches = (1L..3L).map {
                    neutral.copy(id = 13000 + it, date = "2026-12-06", description = "Repeated import")
                }
                base.copy(entries = base.entries.reversed() + matches + neutral,
                    possibleDuplicateCount = 2)
            }
            else -> base
        }
        val history = source("stream.json")
        val months = (10..11).map { historicalMonth(base, YearMonth.of(2026, it), history) } + month
        FixtureLedger(months.map {
            if (fixture == "empty") it else it.copy(goals = exampleGoals(it.period))
        })
    }

    override suspend fun read(ownerId: Long, period: YearMonth, today: LocalDate): Month =
        withContext(Dispatchers.IO) {
            if (failNext.getAndSet(false)) throw IOException()
            val month = ledger.read(ownerId, period, today)
            val result = if (reviewed) month.copy(possibleDuplicateCount = 0) else month
            result.also { it.activityGroups() }
        }

    override suspend fun save(ownerId: Long, request: SaveRequest): SaveResult =
        withContext(Dispatchers.IO) {
            val first = firstWrite.getAndSet(false)
            if (first) when (fixture) {
                "save-expired" -> return@withContext SaveResult.Failure.Expired
                "save-rejected" -> return@withContext SaveResult.Invalid(
                    mapOf(Field.Description to "Check the description."))
                "save-conflict", "delete-conflict" -> if (request is SaveRequest.Existing) {
                    ledger.save(ownerId, SaveRequest.Edit("web", request.entryId, request.expectedVersion,
                        description = "Web purchase"))
                }
                "delete-missing" -> if (request is SaveRequest.Delete) {
                    ledger.save(ownerId, request.copy(key = "web"))
                }
            }
            val result = ledger.save(ownerId, request)
            if (result is SaveResult.Receipt) {
                if (first && (fixture == "save-error" || fixture == "save-retry" || fixture == "delete-retry"))
                    throw IOException()
                if (failReload.getAndSet(false)) failNext.set(true)
            }
            result
        }
}

// The historical debug examples provide rows instead of wire snapshots.
internal fun historicalMonth(base: Month, period: YearMonth, source: String): Month {
    val stream = Json.parseToJsonElement(source).jsonObject
    val rows = stream.getValue("months").jsonObject.getValue(period.toString()).jsonObject
        .getValue("rows").jsonArray
    val categories = base.spending.buckets.mapNotNull { it.category }.associateBy { it.name }
    val accounts = base.editorChoices().accounts.associateBy { it.name }
    val entries = rows.map { element ->
        val row = element.jsonObject
        fun field(key: String) = row.getValue(key).jsonPrimitive
        Entry(
            field("id").long, "synthetic", field("date").content, field("description").content,
            field("direction").content, field("amount_hundredths").long,
            field("category").contentOrNull?.let(categories::getValue),
            assignedPeriod = period.toString(),
            account = field("account").contentOrNull?.let(accounts::getValue),
        )
    }
    val lines = stream.getValue("limits").jsonObject.map { (name, value) ->
        val limit = value.jsonPrimitive.long
        BudgetLine(categories.getValue(name), limit, 0, limit, emptyList())
    }
    return base.copy(
        period = period.toString(), monthId = period.monthValue.toLong(),
        budgets = Budgets(0, 0, 0, lines),
    ).recalculate(entries)
}

// Synthetic snapshot values, independent of the category catalog.
internal fun exampleGoals(period: String): List<Goal> {
    val spent = when (period) {
        "2026-12" -> 20500L
        "2026-11" -> 0L
        else -> return emptyList()
    }
    return listOf(
        Goal(4, "New equipment", "savings", 0, 0, "to_date"),
        Goal(3, "Loan", "debt", 200000, 75000, "to_date"),
        Goal(2, "Travel cap", "spending", 50000, spent, "month", period, "2027-02-28"),
        Goal(1, "Emergency fund", "savings", 400000, 240000, "to_date", deadline = "2027-01-31"),
    )
}
