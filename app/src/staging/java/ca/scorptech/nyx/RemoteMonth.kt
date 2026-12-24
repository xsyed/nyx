package ca.scorptech.nyx

import ca.scorptech.nyx.month.Category
import ca.scorptech.nyx.month.Entry
import ca.scorptech.nyx.month.Month
import ca.scorptech.nyx.month.MonthOwnerMismatch
import ca.scorptech.nyx.month.MonthRepository
import ca.scorptech.nyx.month.activityGroups
import ca.scorptech.nyx.month.spendingCategory
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

private val wire = Json { ignoreUnknownKeys = true }

internal class SignInRequired : Exception()
internal class BalanceDenied : Exception()

internal interface MonthService {
    @GET("expense-tracker/api/mobile/v1/months/{month}/")
    suspend fun month(
        @Header("Authorization") bearer: String,
        @Path("month") month: String,
        @Query("today") today: String,
    ): Response<JsonObject>
}

internal class RemoteMonth(origin: String, private val token: suspend (String?) -> String?) : MonthRepository {
    private val service = Retrofit.Builder()
        .baseUrl("$origin/")
        .client(OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false).retryOnConnectionFailure(false).build())
        .addConverterFactory(wire.asConverterFactory("application/json".toMediaType()))
        .build().create(MonthService::class.java)

    // The first authenticated snapshot establishes ownership. Later reads must match it.
    suspend fun first(today: LocalDate): Month = load(null, YearMonth.from(today), today)

    override suspend fun read(ownerId: Long, period: YearMonth, today: LocalDate) = load(ownerId, period, today)

    private suspend fun load(owner: Long?, period: YearMonth, today: LocalDate): Month {
        require(period.year in 1..9999 && today.year in 1..9999)
        var rejected: String? = null
        repeat(2) {
            val access = token(rejected) ?: throw SignInRequired()
            val reply = service.month("Bearer $access", period.toString(), today.toString())
            if (reply.code() == 200) {
                return withContext(Dispatchers.Default) {
                    // Prepare both Recent and Activity before publishing a visible or prefetched month.
                    requireNotNull(reply.body()).decodeSnapshot(owner, period, today).also { it.activityGroups() }
                }
            }
            reply.errorBody()?.close()
            when (reply.code()) {
                401 -> rejected = access
                403 -> throw BalanceDenied()
                in 500..599, 429 -> throw IOException()
                else -> error("Unexpected month response")
            }
        }
        throw SignInRequired()
    }
}

// Shared models have defaults for local fixtures. Require explicit v1 fields and integer
// JSON on the wire before the decoder can supply defaults or coerce quoted numbers.
internal fun JsonObject.decodeSnapshot(owner: Long?, period: YearMonth, today: LocalDate): Month {
    requireInteger("owner_id")
    get("mobile_writes_enabled")?.let { require(it == JsonPrimitive(true) || it == JsonPrimitive(false)) }
    val label = getValue("label")
    require(label == JsonNull || label.jsonPrimitive.isString)
    if (getValue("month_id") != JsonNull) requireInteger("month_id")
    requireInteger("possible_duplicate_count")
    val summary = getValue("summary").jsonObject
    summary.requireInteger("income_hundredths")
    summary.requireInteger("expenses_hundredths")
    summary.requireInteger("net_hundredths")
    for (day in summary.getValue("daily").jsonArray) {
        day.jsonObject.requireInteger("closing_hundredths")
        day.jsonObject.getValue("adjusted_entry_ids").jsonArray.forEach { it.requireInteger() }
    }
    for (key in listOf("entries", "extra_budget_entries")) {
        for (entry in getValue(key).jsonArray) {
            val row = entry.jsonObject
            row.requireInteger("id")
            row.requireMarker("legacy_zero", row.requireInteger("amount_hundredths") == 0L)
            val account = row.getValue("account")
            if (account != JsonNull) account.jsonObject.requireInteger("id")
            val category = row.getValue("category")
            if (category != JsonNull) category.requireCategory()
            row.requireMarker("legacy_category", category != JsonNull &&
                category.jsonObject.getValue("direction") != row.getValue("direction"))
        }
    }
    val spending = getValue("spending").jsonObject
    spending.requireInteger("total_hundredths")
    spending.getValue("categories").jsonArray.forEach { it.requireCategory() }
    for (bucket in spending.getValue("buckets").jsonArray) {
        val category = bucket.jsonObject.getValue("category")
        if (category != JsonNull) category.requireCategory()
        bucket.jsonObject.requireInteger("amount_hundredths")
    }
    val budgets = getValue("budgets").jsonObject
    budgets.requireInteger("allocated_hundredths")
    budgets.requireInteger("covered_hundredths")
    budgets.requireInteger("left_hundredths")
    for (line in budgets.getValue("lines").jsonArray) {
        val row = line.jsonObject
        row.getValue("category").requireCategory()
        row.requireInteger("limit_hundredths")
        row.requireInteger("spent_hundredths")
        row.requireInteger("remaining_hundredths")
        row.getValue("entry_ids").jsonArray.forEach { it.requireInteger() }
    }
    for (goal in getValue("goals").jsonArray) {
        val row = goal.jsonObject
        row.requireInteger("id")
        row.requireInteger("target_hundredths")
        row.requireMarker("legacy_negative_progress", row.requireInteger("progress_hundredths") < 0L)
        require("period" in row && "deadline" in row)
    }
    val month = wire.decodeFromJsonElement<Month>(this)
    if (month.ownerId <= 0 || (owner != null && owner != month.ownerId)) throw MonthOwnerMismatch()
    require(month.period == period.toString() && month.today == today.toString())
    month.validateLedger(period, today)
    month.validateInsights()
    return month
}

private fun JsonElement.requireCategory() {
    jsonObject.requireInteger("id")
    require("direction" in jsonObject)
}

private fun JsonObject.requireInteger(key: String) = getValue(key).requireInteger()

private fun JsonElement.requireInteger(): Long {
    val value = jsonPrimitive
    val number = requireNotNull(value.content.toLongOrNull())
    require(!value.isString && (value.content == number.toString() || value.content == "-0"))
    return number
}

private fun JsonObject.requireMarker(key: String, expected: Boolean) {
    require(this[key] == if (expected) JsonPrimitive(true) else null)
}

private fun Entry.validateEntry(): LocalDate {
    require(id > 0 && amount in 0L..9_999_999_999L)
    require(direction == "expense" || direction == "income" || direction == "unassigned")
    category?.let { require(it.id > 0 && (it.direction == "expense" || it.direction == "income")) }
    account?.let { require(it.id > 0) }
    val actual = LocalDate.parse(date)
    require(actual.year in 1..9999)
    return actual
}

private fun Month.validateLedger(requested: YearMonth, localDate: LocalDate) {
    val first = YearMonth.parse(earliestPeriod)
    val last = YearMonth.parse(latestPeriod)
    require(first.year in 1..9999 && last.year in 1..9999 && first <= last)
    if (monthId == null) require(entries.isEmpty())
    else require(monthId > 0 && requested in first..last)
    require(summary.income >= 0L && summary.expenses >= 0L)
    require(possibleDuplicateCount in 0..maxOf(0, entries.size - 1))

    val ids = mutableSetOf<Long>()
    val adjustments = mutableMapOf<Long, Int>()
    val days = summary.daily
    var expectedDays = if (YearMonth.from(localDate) == requested) localDate.dayOfMonth
        else requested.lengthOfMonth()
    for (row in entries) {
        require(ids.add(row.id) && row.assignedPeriod == period)
        val date = row.validateEntry()
        val actual = YearMonth.from(date)
        when {
            actual < requested -> adjustments[row.id] = 0
            actual > requested -> adjustments[row.id] = days.lastIndex
            else -> expectedDays = maxOf(expectedDays, date.dayOfMonth)
        }
    }
    require(days.size == expectedDays && days.last().closing == summary.net)
    if (entries.isEmpty()) {
        require(summary.income == 0L && summary.expenses == 0L && days.all { it.closing == 0L })
    }
    days.forEachIndexed { index, day ->
        require(day.date == requested.atDay(index + 1).toString())
        day.adjustedEntryIds.forEach { require(adjustments.remove(it) == index) }
    }
    require(adjustments.isEmpty())
    for (row in extraBudgetEntries) {
        require(ids.add(row.id) && YearMonth.from(row.validateEntry()) == requested && row.direction == "expense")
        val assignment = YearMonth.parse(requireNotNull(row.assignedPeriod))
        require(assignment.year in 1..9999 && assignment != requested)
    }
}

private fun Month.validateInsights() {
    val catalog = spending.categories.associateBy { it.id }
    require(catalog.size == spending.categories.size)
    require(catalog.values.all { it.id > 0 && it.direction == "expense" })
    require(spending.total == summary.expenses)
    val buckets = mutableSetOf<Long?>()
    val positiveBuckets = mutableSetOf<Long?>()
    for (bucket in spending.buckets) {
        require(bucket.amount in 0L..spending.total && buckets.add(bucket.category?.id))
        bucket.category?.let { require(catalog[it.id] == it) }
        if (bucket.amount > 0) positiveBuckets.add(bucket.category?.id)
    }
    require((spending.total == 0L) == positiveBuckets.isEmpty())

    // Check the two drill-downs by identity. Amounts and progress come from the server.
    require(budgets.allocated >= 0 && budgets.covered >= 0)
    val limits = mutableMapOf<Long, Category>()
    val references = mutableMapOf<Long, Long>()
    for (line in budgets.lines) {
        val id = line.category.id
        require(id > 0 && limits.put(id, line.category) == null)
        if (line.category.direction == "income") require(id !in catalog)
        else require(catalog[id] == line.category)
        require(line.limit >= 0 && line.spent >= 0)
        for (entryId in line.entryIds) require(references.put(entryId, id) == null)
    }
    val assignedCategories = mutableSetOf<Long?>()
    val datePrefix = "$period-"
    for (row in entries) {
        if (row.direction != "expense") continue
        val category = row.category
        if (row.amount > 0) assignedCategories.add(row.spendingCategory?.id)
        if (category != null) {
            if (category.direction == "income") require(category.id !in catalog)
            else require(catalog[category.id] == category)
            if (category.id in limits && row.date.startsWith(datePrefix)) {
                require(limits[category.id] == category && references.remove(row.id) == category.id)
            }
        }
    }
    require(assignedCategories == positiveBuckets)
    for (row in extraBudgetEntries) {
        val category = requireNotNull(row.category)
        require(limits[category.id] == category && references.remove(row.id) == category.id)
    }
    require(references.isEmpty())

    val goalIds = mutableSetOf<Long>()
    for (goal in goals) {
        require(goal.id > 0 && goalIds.add(goal.id))
        require(goal.target >= 0 && (goal.progress >= 0 || goal.kind == "savings"))
        when (goal.kind) {
            "spending" -> require(goal.basis == "month" && goal.period == period)
            "savings", "debt" -> require(goal.basis == "to_date" && goal.period == null)
            else -> error("Unexpected goal kind")
        }
        goal.deadline?.let { require(LocalDate.parse(it).year in 1..9999) }
    }
}
