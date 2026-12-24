package ca.scorptech.nyx

import ca.scorptech.nyx.month.Month
import ca.scorptech.nyx.month.MonthRepository
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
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
    ): Response<Month>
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
        var rejected: String? = null
        repeat(2) {
            val access = token(rejected) ?: throw SignInRequired()
            val reply = service.month("Bearer $access", period.toString(), today.toString())
            if (reply.code() == 200) {
                val month = requireNotNull(reply.body())
                require(month.ownerId > 0 && (owner == null || owner == month.ownerId))
                require(month.period == period.toString() && month.today == today.toString())
                require(YearMonth.parse(month.earliestPeriod) <= YearMonth.parse(month.latestPeriod))
                require(month.summary.daily.last().closing == month.summary.net)
                month.summary.daily.forEachIndexed { index, day ->
                    require(day.date == period.atDay(index + 1).toString())
                }
                require(month.entries.all { row ->
                    LocalDate.parse(row.date)
                    row.id > 0 && row.amount > 0 && row.direction in listOf("expense", "income", "unassigned") &&
                        row.assignedPeriod == month.period
                })
                return month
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
