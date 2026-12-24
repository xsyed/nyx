package ca.scorptech.nyx

import ca.scorptech.nyx.feature.editor.ChoiceChange
import ca.scorptech.nyx.feature.editor.Field
import ca.scorptech.nyx.feature.editor.SaveRequest
import ca.scorptech.nyx.feature.editor.SaveResult
import ca.scorptech.nyx.feature.editor.SaveResult.Failure
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class RemoteEditorTest {
    private val server = MockWebServer()
    private val editor = RemoteEditor(server.url("/").toString().removeSuffix("/")) {
        if (it == null) "first" else "renewed"
    }
    private val examples = Json.parseToJsonElement(
        checkNotNull(javaClass.getResourceAsStream("/mobile-v1.json")).bufferedReader().use { it.readText() }
    ).jsonObject.getValue("examples").jsonObject
    private val owner = 2L
    private val version = "2026-12-01T14:30:00.123456Z"
    private val delete = SaveRequest.Delete("e166304c-e232-40eb-afd0-357cc440d207", 302, version)

    @After fun stop() = server.shutdown()

    private fun exchange(name: String, part: String = "response") =
        examples.getValue(name).jsonObject.getValue(part).jsonObject

    private fun JsonObject.owned(id: Long = owner) =
        JsonObject(getValue("body").jsonObject + ("owner_id" to JsonPrimitive(id)))

    private fun enqueue(name: String, body: JsonObject = exchange(name).owned()) {
        val status = exchange(name).getValue("status").jsonPrimitive.int
        server.enqueue(MockResponse().setResponseCode(status).setBody(body.toString()))
    }

    @Test fun choicesRequireEnabledSnapshotAndMatchingOwner() = runBlocking {
        val month = exchange("five_rows").owned().decodeSnapshot(
            owner, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 1),
        )
        assertSame(month, editor.withChoices(month))
        assertEquals(0, server.requestCount)
        val writable = month.copy(mobileWritesEnabled = true)
        enqueue("choices")
        val choices = checkNotNull(editor.withChoices(writable).choices)
        assertEquals("Checking", choices.accounts.single().name)
        assertEquals("Salary", choices.categories.single { it.direction == "income" }.name)
        assertTrue(choices.recentCategoryIds.isNotEmpty())
        assertEquals("/expense-tracker/api/mobile/v1/choices/", server.takeRequest().path)
        for (bad in listOf(exchange("choices").owned(3), exchange("choices").getValue("body").jsonObject)) {
            enqueue("choices", bad)
            assertTrue(runCatching { editor.withChoices(writable) }.isFailure)
        }
    }

    @Test fun postMatchesContractIncludingNullVersusOmission() = runBlocking {
        val add = SaveRequest.Add("2cc6cbc7-a0bd-48f4-ab88-c55f401c22d0", "2027-01", "2027-01-01",
            "Postage", 9_999_999_999, "expense", null, null)
        val edit = SaveRequest.Edit("50dcc525-c064-44b9-9f42-89df53f809ac", 302, version,
            date = "2026-12-31", account = ChoiceChange(null))
        for ((name, request) in listOf("create_maximum" to add, "edit_date" to edit, "delete" to delete)) {
            enqueue(name)
            val receipt = editor.save(owner, request) as SaveResult.Receipt
            assertTrue(receipt.matches(request, if (request == add) "2027-01" else "2026-12"))
            val expected = exchange(name, "request")
            val sent = server.takeRequest()
            assertEquals("POST", sent.method)
            assertEquals(expected.getValue("path").jsonPrimitive.content, sent.path)
            assertEquals("application/json", sent.getHeader("Content-Type"))
            assertEquals(expected.owned(), Json.parseToJsonElement(sent.body.readUtf8()))
        }
    }

    @Test fun unauthorizedRepeatsOnceWithIdenticalBytes() = runBlocking {
        enqueue("expired")
        enqueue("delete")
        assertTrue(editor.save(owner, delete) is SaveResult.Receipt)
        val first = server.takeRequest()
        val retry = server.takeRequest()
        assertEquals("Bearer first", first.getHeader("Authorization"))
        assertEquals("Bearer renewed", retry.getHeader("Authorization"))
        assertEquals(first.body.readUtf8(), retry.body.readUtf8())
        repeat(2) { enqueue("expired") }
        assertEquals(Failure.Expired, editor.save(owner, delete))
        assertEquals(4, server.requestCount)
    }

    @Test fun uncertainOutcomesNeverTriggerAutomaticReplay() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setHeader("Retry-After", "0"))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        val receipt = exchange("delete").owned()
        enqueue("delete", exchange("delete").owned(3))
        enqueue("delete", JsonObject(receipt + ("entry_id" to JsonPrimitive("302"))))
        enqueue("delete", JsonObject(receipt + ("operation_key" to JsonPrimitive("different"))))
        enqueue("delete", JsonObject(receipt - "version"))
        enqueue("delete")
        repeat(6) { index ->
            assertEquals(Failure.Unconfirmed, editor.save(owner, delete))
            assertEquals(index + 1, server.requestCount)
        }
        assertTrue(editor.save(owner, delete) is SaveResult.Receipt)
        val original = server.takeRequest().body.readUtf8()
        repeat(6) { assertEquals(original, server.takeRequest().body.readUtf8()) }
    }

    @Test fun distinguishesDefiniteRejections() = runBlocking {
        val edit = SaveRequest.Edit(delete.key, delete.entryId, version, category = ChoiceChange(999))
        enqueue("foreign_category")
        val invalid = editor.save(owner, edit) as SaveResult.Invalid
        assertEquals(setOf(Field.Category), invalid.fields.keys)
        server.enqueue(MockResponse().setResponseCode(400).setBody(
            """{"code":"invalid_fields","field_errors":null,"retryable":false}"""
        ))
        assertEquals(Failure.Invalid, editor.save(owner, edit))
        for ((name, failure) in listOf("denied" to Failure.Denied, "missing_entry" to Failure.Missing,
            "stale" to Failure.Changed, "reused_key" to Failure.KeyMismatch)) {
            enqueue(name)
            assertEquals(failure, editor.save(owner, edit))
        }
        assertEquals(6, server.requestCount)
    }
}
