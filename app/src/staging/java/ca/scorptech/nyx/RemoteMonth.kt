package ca.scorptech.nyx

import ca.scorptech.nyx.month.Month
import ca.scorptech.nyx.month.MonthRepository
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
                    val month = requireNotNull(reply.body()).decodeSnapshot()
                    require(month.ownerId > 0 && (owner == null || owner == month.ownerId))
                    require(month.period == period.toString() && month.today == today.toString())
                    month.validateLedger(period, today)
                    month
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
private fun JsonObject.decodeSnapshot(): Month {
    requireInteger("owner_id")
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
    for (entry in getValue("entries").jsonArray) {
        val row = entry.jsonObject
        row.requireInteger("id")
        row.requireInteger("amount_hundredths")
        val account = row.getValue("account")
        if (account != JsonNull) account.jsonObject.requireInteger("id")
        val category = row.getValue("category")
        if (category != JsonNull) {
            category.jsonObject.requireInteger("id")
            require("direction" in category.jsonObject)
        }
    }
    return wire.decodeFromJsonElement<Month>(this)
}

private fun JsonObject.requireInteger(key: String) = getValue(key).requireInteger()

private fun JsonElement.requireInteger() {
    require(!jsonPrimitive.isString && jsonPrimitive.content.toLongOrNull() != null)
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
        require(row.id > 0 && ids.add(row.id) && row.assignedPeriod == period)
        require(row.amount in 1L..9_999_999_999L)
        require(row.direction == "expense" || row.direction == "income" || row.direction == "unassigned")
        row.category?.let { require(it.id > 0 && it.direction == row.direction) }
        row.account?.let { require(it.id > 0) }
        val date = LocalDate.parse(row.date)
        require(date.year in 1..9999)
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
}
