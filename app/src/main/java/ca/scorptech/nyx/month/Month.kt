package ca.scorptech.nyx.month

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient

/** Read-only fields used by the shell. Totals and daily closing values come from the same read. */
@Serializable
internal data class Month(
    @SerialName("owner_id") val ownerId: Long,
    val period: String,
    val today: String,
    @SerialName("earliest_period") val earliestPeriod: String,
    @SerialName("latest_period") val latestPeriod: String,
    val summary: Summary,
    val entries: List<Entry>,
    val spending: Spending,
    val budgets: Budgets,
    val goals: List<Goal> = emptyList(),
    @SerialName("month_id") val monthId: Long? = null,
    @SerialName("possible_duplicate_count") val possibleDuplicateCount: Int = 0,
    @SerialName("extra_budget_entries") val extraBudgetEntries: List<Entry> = emptyList(),
    // Joined by the repository, separate from the month wire response.
    @Transient val choices: Choices? = null,
    @SerialName("mobile_writes_enabled") val mobileWritesEnabled: Boolean = false,
) {
    // A normal copy may change rows and must get its own index. When only editor
    // metadata changes, keep the prepared rows without retaining old choices.
    @Transient private var index = activityIndex(entries)
    val activity get() = index.value

    fun withEditorAccess(choices: Choices?, writable: Boolean = mobileWritesEnabled): Month =
        copy(choices = choices, mobileWritesEnabled = writable).also { it.index = index }
}

internal class ActivityIndex(val dates: Map<String, List<Entry>>, val recent: List<Entry>)

private fun activityIndex(entries: List<Entry>) = lazy {
    val newestFirst = entries.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.id })
    ActivityIndex(newestFirst.groupBy { it.date }, newestFirst.take(2))
}

@Serializable
internal data class Goal(
    val id: Long,
    val name: String,
    val kind: String,
    @SerialName("target_hundredths") val target: Long,
    @SerialName("progress_hundredths") val progress: Long,
    val basis: String,
    val period: String? = null,
    val deadline: String? = null,
)

@Serializable
internal data class Summary(
    @SerialName("income_hundredths") val income: Long,
    @SerialName("expenses_hundredths") val expenses: Long,
    @SerialName("net_hundredths") val net: Long,
    val daily: List<Day>,
)

@Serializable
internal data class Day(
    val date: String,
    @SerialName("closing_hundredths") val closing: Long,
    @SerialName("adjusted_entry_ids") val adjustedEntryIds: List<Long> = emptyList(),
)

@Serializable
internal data class Entry(
    val id: Long,
    val version: String,
    val date: String,
    val description: String,
    val direction: String,
    @SerialName("amount_hundredths") val amount: Long,
    val category: Category?,
    @SerialName("assigned_period") val assignedPeriod: String? = null,
    val account: Account? = null,
)

// Legacy expenses can have an income category. Budgets still use the actual category.
internal val Entry.spendingCategory get() = category?.takeIf { it.direction == "expense" }

@Serializable
internal data class Category(val id: Long, val name: String, val direction: String = "expense")

@Serializable
internal data class Account(val id: Long, val name: String)

internal data class Choices(
    val accounts: List<Account>,
    val categories: List<Category>,
    val recentCategoryIds: List<Long>,
)

internal fun Month.editorChoices(): Choices {
    choices?.let { return it }
    val rows = entries + extraBudgetEntries
    val recent = rows.sortedByDescending { it.date }.mapNotNull { it.category }
    return Choices(
        rows.mapNotNull { it.account }.distinctBy { it.id },
        (spending.categories + recent).distinctBy { it.id },
        recent.map { it.id }.distinct(),
    )
}

@Serializable
internal data class Spending(
    @SerialName("total_hundredths") val total: Long,
    val buckets: List<Bucket>,
    val categories: List<Category> = buckets.mapNotNull { it.category },
)

@Serializable
internal data class Bucket(
    val category: Category?,
    @SerialName("amount_hundredths") val amount: Long,
)

@Serializable
internal data class Budgets(
    @SerialName("allocated_hundredths") val allocated: Long,
    @SerialName("covered_hundredths") val covered: Long,
    @SerialName("left_hundredths") val left: Long,
    val lines: List<BudgetLine> = emptyList(),
)

@Serializable
internal data class BudgetLine(
    val category: Category,
    @SerialName("limit_hundredths") val limit: Long,
    @SerialName("spent_hundredths") val spent: Long,
    @SerialName("remaining_hundredths") val remaining: Long,
    @SerialName("entry_ids") val entryIds: List<Long>,
)

internal fun Month.budgetEntries(line: BudgetLine): List<Entry> {
    val ids = line.entryIds.toSet()
    return (entries + extraBudgetEntries).filter {
        it.id in ids && it.direction == "expense" && it.category?.id == line.category.id &&
            it.date.startsWith("$period-")
    }.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.id })
}

// Wire dates are full ISO calendar dates, including the year.
internal fun Month.activityGroups() = activity.dates

internal fun Month.recentEntries() = activity.recent
