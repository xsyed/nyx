package ca.scorptech.nyx

import ca.scorptech.nyx.feature.editor.Field
import ca.scorptech.nyx.feature.editor.SaveRequest
import ca.scorptech.nyx.feature.editor.SaveResult
import ca.scorptech.nyx.feature.editor.SaveResult.Failure
import ca.scorptech.nyx.month.Account
import ca.scorptech.nyx.month.Category
import ca.scorptech.nyx.month.Choices
import ca.scorptech.nyx.month.Month
import ca.scorptech.nyx.month.editorChoices
import java.io.IOException
import java.time.YearMonth
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody
import okio.BufferedSink
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path

private val jsonType = "application/json".toMediaType()

private interface EditorService {
    @GET("choices/")
    suspend fun choices(@Header("Authorization") bearer: String): Response<JsonObject>

    @POST("months/{period}/transactions/")
    suspend fun add(
        @Header("Authorization") bearer: String,
        @Path("period") period: String,
        @Body body: RequestBody,
    ): Response<JsonObject>

    @POST("transactions/{id}/{action}/")
    suspend fun change(
        @Header("Authorization") bearer: String,
        @Path("id") id: Long,
        @Path("action") action: String,
        @Body body: RequestBody,
    ): Response<JsonObject>
}

// A 503 with Retry-After: 0 can trigger a follow-up even with connection retries disabled.
private class SinglePost(private val bytes: ByteArray) : RequestBody() {
    override fun isOneShot() = true
    override fun contentType() = jsonType
    override fun contentLength() = bytes.size.toLong()
    override fun writeTo(sink: BufferedSink) { sink.write(bytes) }
}

internal class RemoteEditor(origin: String, private val token: suspend (String?) -> String?) : PhoneEditor {
    private val service = Retrofit.Builder()
        .baseUrl("$origin/expense-tracker/api/mobile/v1/")
        .client(OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false).retryOnConnectionFailure(false).build())
        .addConverterFactory(Json.asConverterFactory(jsonType))
        .build().create(EditorService::class.java)

    private suspend fun authorized(send: suspend (String) -> Response<JsonObject>): Response<JsonObject> {
        var rejected: String? = null
        repeat(2) {
            currentCoroutineContext().ensureActive()
            val access = token(rejected) ?: throw SignInRequired()
            currentCoroutineContext().ensureActive()
            val reply = send("Bearer $access")
            if (reply.code() != 401) return reply
            reply.errorBody()?.close()
            rejected = access
        }
        throw SignInRequired()
    }

    override suspend fun withChoices(month: Month): Month {
        if (!month.mobileWritesEnabled) return month
        val reply = authorized(service::choices)
        reply.errorBody()?.close()
        when (reply.code()) {
            200 -> return month.copy(choices = requireNotNull(reply.body()).choicesFor(month))
            403 -> throw BalanceDenied()
            429, in 500..599 -> throw IOException()
            else -> error("Unexpected choices response")
        }
    }

    override suspend fun save(ownerId: Long, request: SaveRequest): SaveResult {
        if (ownerId <= 0) return Failure.Denied
        return try {
            val bytes = request.payload(ownerId).toString().encodeToByteArray()
            val reply = authorized { bearer ->
                val body = SinglePost(bytes)
                when (request) {
                    is SaveRequest.Add -> service.add(bearer, request.period, body)
                    is SaveRequest.Edit -> service.change(bearer, request.entryId, "edit", body)
                    is SaveRequest.Delete -> service.change(bearer, request.entryId, "delete", body)
                }
            }
            if (reply.isSuccessful) {
                require(reply.code() == if (request is SaveRequest.Add) 201 else 200)
                requireNotNull(reply.body()).receiptFor(ownerId, request)
            } else {
                reply.errorBody().use { body ->
                    when (reply.code()) {
                        403 -> Failure.Denied
                        400, 404, 409 -> Json.parseToJsonElement(requireNotNull(body).string())
                            .jsonObject.rejection(reply.code())
                        else -> Failure.Unconfirmed
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SignInRequired) {
            Failure.Expired
        } catch (_: Exception) {
            // Even a malformed receipt can follow a successful commit.
            Failure.Unconfirmed
        }
    }
}

private fun SaveRequest.payload(ownerId: Long) = buildJsonObject {
    val request = this@payload
    put("owner_id", ownerId)
    put("operation_key", request.key)
    if (request is SaveRequest.Existing) put("expected_version", request.expectedVersion)
    when (request) {
        is SaveRequest.Add -> {
            put("date", request.date)
            put("description", request.description)
            put("amount_hundredths", request.amount)
            put("direction", request.direction)
            put("category_id", request.categoryId)
            put("account_id", request.accountId)
        }
        is SaveRequest.Edit -> {
            request.date?.let { put("date", it) }
            request.description?.let { put("description", it) }
            request.amount?.let { put("amount_hundredths", it) }
            request.direction?.let { put("direction", it) }
            request.category?.let { put("category_id", it.id) }
            request.account?.let { put("account_id", it.id) }
        }
        is SaveRequest.Delete -> Unit
    }
}

private fun JsonObject.positiveId(key: String): Long {
    val value = getValue(key).jsonPrimitive
    val id = value.content.toLong()
    require(id > 0 && value == JsonPrimitive(id))
    return id
}

private fun JsonElement.text(): String {
    val value = jsonPrimitive
    require(value.isString && value.content.isNotBlank())
    return value.content
}

private fun JsonObject.choicesFor(month: Month): Choices {
    require(positiveId("owner_id") == month.ownerId)
    val accounts = getValue("accounts").jsonArray.map {
        val item = it.jsonObject
        Account(item.positiveId("id"), item.getValue("name").text())
    }
    val categories = getValue("categories").jsonArray.map {
        val item = it.jsonObject
        val direction = item.getValue("direction").text()
        require(direction == "income" || direction == "expense")
        Category(item.positiveId("id"), item.getValue("name").text(), direction)
    }
    require(accounts.distinctBy { it.id }.size == accounts.size)
    require(categories.distinctBy { it.id }.size == categories.size)
    return Choices(accounts, categories, month.editorChoices().recentCategoryIds)
}

private fun JsonObject.receiptFor(ownerId: Long, request: SaveRequest): SaveResult.Receipt {
    require(positiveId("owner_id") == ownerId)
    val periods = getValue("affected_periods").jsonArray.map {
        val period = it.text()
        require(period.length == 7 && YearMonth.parse(period).year in 1..9999)
        period
    }
    require(periods.isNotEmpty() && periods.distinct().size == periods.size)
    val receipt = SaveResult.Receipt(
        getValue("operation_key").text(),
        getValue("action").text(),
        positiveId("entry_id"),
        getValue("version").takeUnless { it == JsonNull }?.text(),
        periods.toSet(),
    )
    // Existing entries can be opened from another budget month. The editor checks
    // the actual assignment against the frozen draft before dismissing the sheet.
    val period = (request as? SaveRequest.Add)?.period ?: periods.first()
    require(receipt.matches(request, period))
    return receipt
}

private fun JsonObject.rejection(status: Int): SaveResult {
    val code = getValue("code").text()
    return when {
        status == 404 && code == "not_found" -> Failure.Missing
        status == 409 && code == "stale_version" -> Failure.Changed
        status == 409 && code == "operation_key_mismatch" -> Failure.KeyMismatch
        status == 400 && code == "invalid_fields" -> {
            val fields = this["field_errors"] as? JsonObject ?: return Failure.Invalid
            val errors = buildMap {
                for (field in fields.keys) when (field) {
                    "amount_hundredths" -> put(Field.Amount, "Enter a valid amount.")
                    "description" -> put(Field.Description, "Enter a description of 1–500 characters.")
                    "direction" -> put(Field.Direction, "Choose Expense or Income.")
                    "category_id" -> put(Field.Category, "Choose an available category.")
                    "account_id" -> put(Field.Account, "Choose an available account.")
                    "date" -> put(Field.Date, "Choose a date in the assigned month.")
                }
            }
            if (errors.isEmpty()) Failure.Invalid else SaveResult.Invalid(errors)
        }
        else -> Failure.Unconfirmed
    }
}
