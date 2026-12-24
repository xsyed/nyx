package ca.scorptech.nyx

import android.content.res.AssetManager
import ca.scorptech.nyx.month.*
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*

internal class FixtureRepository(private val assets: AssetManager) : MonthRepository {
    private fun source(name: String) = assets.open(name).bufferedReader().use { it.readText() }

    override suspend fun read(ownerId: Long, period: YearMonth, today: LocalDate): Month =
        withContext(Dispatchers.IO) {
            val base = Fixture.load(null, source(Fixture.ASSET)).month
            require(ownerId == base.ownerId && today.toString() == base.today)
            if (period.toString() == base.period) base
            else historicalMonth(base, period, source("stream.json"))
        }
}

// The historical debug examples provide rows instead of wire snapshots.
internal fun historicalMonth(base: Month, period: YearMonth, source: String): Month {
    val stream = Json.parseToJsonElement(source).jsonObject
    val rows = stream.getValue("months").jsonObject.getValue(period.toString()).jsonObject
        .getValue("rows").jsonArray
    val categories = base.spending.buckets.mapNotNull { it.category }.associateBy { it.name }
    val entries = rows.map { element ->
        val row = element.jsonObject
        fun field(key: String) = row.getValue(key).jsonPrimitive
        Entry(
            field("id").long, "synthetic", field("date").content, field("description").content,
            field("direction").content, field("amount_hundredths").long,
            field("category").contentOrNull?.let(categories::getValue),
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
    val covered = expenses.filter { it.category?.name in limits.keys }.sumOf { it.amount }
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
        period = period.toString(), entries = entries,
        summary = Summary(income, total, income - total, daily),
        spending = Spending(total, buckets),
        budgets = Budgets(allocated, covered, allocated - covered),
    )
}
