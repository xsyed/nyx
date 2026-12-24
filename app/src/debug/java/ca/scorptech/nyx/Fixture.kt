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
    val clock: Clock = Clock.fixed(Instant.parse("2026-12-24T12:00:00Z"), ZoneOffset.UTC)
    val locale: Locale = Locale.US

    init {
        require(month.ownerId == 1L && month.today == LocalDate.now(clock).toString())
    }

    companion object {
        const val ASSET = "mobile-v1.json"

        fun load(name: String?, source: String): Fixture {
            val start = when (name) {
                "balance", null -> Tab.Balance
                "activity" -> Tab.Activity
                "housing" -> Tab.Insights
                else -> null // Privacy and unknown states stay covered.
            }
            val json = Json { ignoreUnknownKeys = true }
            val body = listOf("examples", "stream", "response", "body")
                .fold(json.parseToJsonElement(source)) { node, key -> node.jsonObject.getValue(key) }
            return Fixture(start, json.decodeFromJsonElement<Month>(body))
        }
    }
}
