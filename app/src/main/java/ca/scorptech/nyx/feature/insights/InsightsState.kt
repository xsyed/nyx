package ca.scorptech.nyx.feature.insights

import androidx.compose.runtime.*
import ca.scorptech.nyx.month.*
import kotlin.math.roundToInt

// Wire IDs are positive. Zero distinguishes explicit Uncategorized from automatic selection.
internal val Bucket.key get() = category?.id ?: 0L
internal val Bucket.label get() = category?.name ?: "Uncategorized"

internal fun Spending.options(): List<Bucket> {
    val amounts = buckets.associateBy { it.key }
    return categories.map { Bucket(it, amounts[it.id]?.amount ?: 0L) } + listOfNotNull(amounts[0L])
}

internal fun Spending.focus(choice: Long?): Bucket? {
    val rows = options()
    return rows.firstOrNull { it.key == choice } ?: rows.filter { it.amount > 0 }.minWithOrNull(
        compareByDescending<Bucket> { it.amount }.thenBy { it.label }.thenBy { it.key },
    )
}

internal fun Spending.share(amount: Long): String? = when {
    total <= 0 -> null
    amount > 0 && amount * 100.0 < total -> "<1%"
    else -> "${(amount * 100.0 / total).roundToInt()}%"
}

internal enum class Panel { Categories, Budgets, Goals }

internal class InsightsState {
    var choice by mutableStateOf<Long?>(null)
        private set
    var selectionVersion by mutableIntStateOf(0)
        private set
    var panel by mutableStateOf<Panel?>(null)
    private val worlds = mutableMapOf<Long, World>()

    fun choose(key: Long) {
        selectionVersion++
        choice = key
        panel = null
    }

    // Only successful, current reads are authoritative about category deletion.
    fun accept(spending: Spending) {
        if (choice != 0L && spending.categories.none { it.id == choice }) choice = null
        spending.categories.forEach { category ->
            worlds.getOrPut(category.id) {
                val match = studies.find { it.name == category.name }
                val id = category.id
                World(id, match ?: studies[(id % studies.size).toInt()],
                    if (match == null) ((id / studies.size) % 31 - 15).toFloat() else 0f)
            }
        }
    }

    fun world(key: Long) = worlds[key] ?: World(key, studies[4], 0f)

    fun clear() {
        selectionVersion = 0
        choice = null
        panel = null
        worlds.clear()
    }
}
