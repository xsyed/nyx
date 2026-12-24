package ca.scorptech.nyx

import android.content.res.AssetManager
import ca.scorptech.nyx.month.*
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal class FixtureRepository(private val assets: AssetManager, private val fixture: String? = null) : MonthRepository {
    private val failNext = java.util.concurrent.atomic.AtomicBoolean(fixture == "load-error")
    @Volatile var reviewed = false

    private fun source(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    override suspend fun read(ownerId: Long, period: YearMonth, today: LocalDate): Month =
        withContext(Dispatchers.IO) {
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
            require(ownerId == base.ownerId && today.toString() == base.today)
            val month = when {
                period.toString() != base.period -> historicalMonth(base, period, source("stream.json"))
                failNext.getAndSet(false) -> throw java.io.IOException("Simulated connection loss")
                fixture == "empty" -> base.copy(
                    monthId = null, entries = emptyList(), spending = Spending(0, emptyList(), catalog),
                    summary = Summary(0, 0, 0, base.summary.daily.map { Day(it.date, 0) }),
                    budgets = Budgets(0, 0, 0),
                )
                fixture == "review" -> {
                    val neutral = Entry(13000, "synthetic", "2027-01-01",
                        "Imported purchase " + "with a long description ".repeat(8),
                        "unassigned", 5000, null)
                    val matches = (1L..3L).map {
                        neutral.copy(id = 13000 + it, date = "2026-12-06", description = "Repeated import")
                    }
                    base.copy(entries = base.entries.reversed() + matches + neutral,
                        possibleDuplicateCount = if (reviewed) 0 else 2)
                }
                else -> base
            }
            if (fixture == "empty") month else month.copy(goals = exampleGoals(month.period))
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
    }.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.id })
    val expenses = entries.filter { it.direction == "expense" }
    val income = entries.filter { it.direction == "income" }.sumOf { it.amount }
    val total = expenses.sumOf { it.amount }
    val buckets = expenses.groupBy { it.category }.map { (category, items) ->
        Bucket(category, items.sumOf { it.amount })
    }
    val limits = stream.getValue("limits").jsonObject
    val allocated = limits.values.sumOf { it.jsonPrimitive.long }
    val lines = limits.map { (name, value) ->
        val category = categories.getValue(name)
        val limit = value.jsonPrimitive.long
        val matches = expenses.filter { it.category == category && it.date.startsWith("$period-") }
        val spent = matches.sumOf { it.amount }
        BudgetLine(category, limit, spent, limit - spent, matches.map { it.id })
    }
    val covered = lines.sumOf { it.spent }
    var closing = 0L
    val daily = (1..period.lengthOfMonth()).map { day ->
        val date = period.atDay(day).toString()
        entries.filter { it.date == date }.forEach {
            when (it.direction) {
                "income" -> closing += it.amount
                "expense" -> closing -= it.amount
            }
        }
        Day(date, closing)
    }
    return base.copy(
        period = period.toString(), entries = entries, monthId = period.monthValue.toLong(),
        summary = Summary(income, total, income - total, daily),
        spending = Spending(total, buckets, base.spending.categories),
        budgets = Budgets(allocated, covered, allocated - covered, lines),
    )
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
