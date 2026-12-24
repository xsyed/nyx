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

internal val spendingRank = compareByDescending<Bucket> { it.amount }.thenBy { it.label }.thenBy { it.key }

internal fun Month.spendingEntries(key: Long) = entries.filter {
    it.direction == "expense" && (it.spendingCategory?.id ?: 0L) == key &&
        (it.assignedPeriod == null || it.assignedPeriod == period)
}.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.id })

internal fun Spending.rankedOptions(includeUncategorized: Boolean): List<Bucket> {
    val rows = options()
    val all = if (includeUncategorized && rows.none { it.key == 0L }) rows + Bucket(null, 0) else rows
    return all.sortedWith(spendingRank)
}

internal fun List<Bucket>.focusIndex(choice: Long?): Int {
    if (choice != null) indexOfFirst { it.key == choice }.takeIf { it >= 0 }?.let { return it }
    return if (isNotEmpty() && first().amount > 0) 0 else -1
}

internal fun Spending.focus(choice: Long?): Bucket? =
    rankedOptions(choice == 0L).run { getOrNull(focusIndex(choice)) }

internal fun Spending.share(amount: Long): String? = when {
    total <= 0 -> null
    amount > 0 && amount * 100.0 < total -> "<1%"
    else -> "${(amount * 100.0 / total).roundToInt()}%"
}

internal enum class Panel { Categories, Budgets }

// The visible tab can win a race with background preparation without waiting on a lock.
internal class CategoryPicker(val spending: Spending) {
    private val ranked by lazy(LazyThreadSafetyMode.PUBLICATION) { spending.rankedOptions(false) }
    private val explicit by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (ranked.any { it.key == 0L }) ranked else spending.rankedOptions(true)
    }

    fun options(includeUncategorized: Boolean) = if (includeUncategorized) explicit else ranked
}

internal class InsightsState {
    var choice by mutableStateOf<Long?>(null)
        private set
    var selectionVersion by mutableIntStateOf(0)
        private set
    var panel by mutableStateOf<Panel?>(null)
    var goalsOpen by mutableStateOf(false)
    var split by mutableStateOf(false)
    var detail by mutableStateOf<Long?>(null)

    fun back() {
        when {
            goalsOpen -> goalsOpen = false
            detail != null -> detail = null
            else -> split = false
        }
    }

    private val worlds = mutableMapOf<Long, World>()
    private var picker: CategoryPicker? = null

    fun pickerFor(spending: Spending) = picker?.takeIf { it.spending === spending } ?: CategoryPicker(spending)

    fun choose(key: Long) {
        selectionVersion++
        choice = key
        panel = null
    }

    // Only successful, current reads are authoritative about category deletion.
    fun accept(spending: Spending) {
        if (choice != 0L && spending.categories.none { it.id == choice }) choice = null
        if (detail != 0L && spending.categories.none { it.id == detail }) detail = null
        registerArtwork(spending)
    }

    fun registerArtwork(spending: Spending) {
        picker = pickerFor(spending)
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

    fun discardPicker() {
        picker = null
    }

    fun clear() {
        selectionVersion = 0
        choice = null
        panel = null
        split = false
        detail = null
        goalsOpen = false
        discardPicker()
        worlds.clear()
    }
}
