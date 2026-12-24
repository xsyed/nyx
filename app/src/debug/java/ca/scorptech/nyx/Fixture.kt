package ca.scorptech.nyx

import ca.scorptech.nyx.month.Month
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

internal class Fixture private constructor(val start: Tab?, val month: Month) {
    val clock get() = fixedClock
    val locale get() = displayLocale

    init {
        require(month.ownerId == 1L && month.today == LocalDate.now(clock).toString())
    }

    companion object {
        const val ASSET = "mobile-v1.json"

        val fixedClock: Clock = Clock.fixed(Instant.parse("2026-12-24T12:00:00Z"), ZoneOffset.UTC)
        val displayLocale = Locale.US

        fun startTab(name: String?) = when (name) {
            "balance", "review", "idle", null -> Tab.Balance
            "activity", "long-activity", "empty", "load-error", "add", "edit" -> Tab.Activity
            "save-error", "save-retry", "save-rejected", "save-conflict", "save-expired" -> Tab.Activity
            "delete", "delete-retry", "delete-conflict", "delete-missing" -> Tab.Activity
            "housing", "travel", "all", "split", "detail", "budgets", "goals" -> Tab.Insights
            else -> null // Privacy and unknown states stay covered.
        }

        fun load(name: String?, source: String) = Fixture(startTab(name), example(source, "stream"))

        fun example(source: String, keyName: String): Month {
            val json = Json { ignoreUnknownKeys = true }
            val body = listOf("examples", keyName, "response", "body")
                .fold(json.parseToJsonElement(source)) { node, key -> node.jsonObject.getValue(key) }
            return json.decodeFromJsonElement<Month>(body)
        }
    }
}
