package ca.scorptech.nyx

import ca.scorptech.nyx.feature.editor.*
import ca.scorptech.nyx.feature.editor.SaveResult.Failure
import ca.scorptech.nyx.month.*
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/** One synthetic owner's server state. The app still receives just one month per read. */
internal class FixtureLedger(seed: List<Month>) {
    private val owner = seed.map { it.ownerId }.distinct().single()
    private val months = seed.associateBy { it.period }.toMutableMap()
    private val rows = seed.flatMap { month ->
        month.entries.map { it.copy(assignedPeriod = it.assignedPeriod ?: month.period) } + month.extraBudgetEntries
    }.associateBy { it.id }.toMutableMap()
    private var nextId = (rows.keys.maxOrNull() ?: 0L) + 1
    private val receipts = mutableMapOf<String, Pair<SaveRequest, SaveResult.Receipt>>()
    private val rules = mutableMapOf<String, Long>()

    fun learnedCategory(description: String) = rules[description.trim().lowercase()]

    @Synchronized
    fun read(ownerId: Long, period: YearMonth, today: LocalDate): Month {
        require(ownerId == owner)
        val month = months.getValue(period.toString())
        return month.copy(today = today.toString()).recalculate(rows.values)
    }

    @Synchronized
    fun save(ownerId: Long, request: SaveRequest): SaveResult {
        if (owner != ownerId) return Failure.Denied
        receipts[request.key]?.let { (original, receipt) ->
            return if (request == original) receipt else Failure.KeyMismatch
        }
        val old = when (request) {
            is SaveRequest.Add -> null
            is SaveRequest.Existing -> {
                val row = rows[request.entryId] ?: return Failure.Missing
                if (row.version != request.expectedVersion) return Failure.Changed
                row
            }
        }
        val period = when (request) {
            is SaveRequest.Add -> request.period
            is SaveRequest.Existing -> checkNotNull(old?.assignedPeriod)
        }
        val version = Instant.parse("2027-01-01T17:00:00Z").plusNanos((receipts.size + 1) * 1000L).toString()
        val categoryId: Long?
        val accountId: Long?
        val entry = when (request) {
            is SaveRequest.Delete -> {
                checkNotNull(old)
                val receipt = SaveResult.Receipt(request.key, "delete", old.id, null,
                    setOf(period, old.date.take(7)))
                rows.remove(old.id)
                receipts[request.key] = request to receipt
                return receipt
            }
            is SaveRequest.Add -> {
                categoryId = request.categoryId
                accountId = request.accountId
                Entry(nextId, version, request.date, request.description.trim(),
                    request.direction, request.amount, null, period)
            }
            is SaveRequest.Edit -> {
                checkNotNull(old)
                categoryId = if (request.category == null) old.category?.id else request.category.id
                accountId = if (request.account == null) old.account?.id else request.account.id
                old.copy(version = version, date = request.date ?: old.date,
                    description = request.description?.trim() ?: old.description,
                    direction = request.direction ?: old.direction, amount = request.amount ?: old.amount)
            }
        }
        val month = months[period] ?: return Failure.Missing
        val choices = month.editorChoices()
        val category = choices.categories.find { it.id == categoryId && it.direction == entry.direction }
        val account = choices.accounts.find { it.id == accountId }
        val errors = buildMap {
            if (entry.amount !in 1L..9_999_999_999L) put(Field.Amount, "Check the amount.")
            if (entry.description.codePointCount(0, entry.description.length) !in 1..500)
                put(Field.Description, "Check the description.")
            if (entry.direction !in listOf("expense", "income") &&
                !(old?.direction == "unassigned" && entry.direction == old.direction))
                put(Field.Direction, "Choose Expense or Income.")
            if (entry.date != old?.date && (runCatching { LocalDate.parse(entry.date) }.isFailure ||
                    !entry.date.startsWith("$period-"))) put(Field.Date, "Choose a date in $period.")
            if (categoryId != null && category == null) put(Field.Category, "Choose an available category.")
            if (accountId != null && account == null) put(Field.Account, "Choose an available account.")
        }
        if (errors.isNotEmpty()) return SaveResult.Invalid(errors)

        val receipt = SaveResult.Receipt(request.key, if (old == null) "create" else "edit", entry.id,
            version, setOfNotNull(period, old?.date?.take(7), entry.date.take(7)))
        if (month.monthId == null && old == null) {
            months[period] = month.copy(monthId = (months.values.mapNotNull { it.monthId }.maxOrNull() ?: 0L) + 1)
        }
        if (old == null) nextId++
        rows[entry.id] = entry.copy(category = category, account = account)
        if (old != null && categoryId != null && old.category?.id != categoryId) {
            rules[entry.description.trim().lowercase()] = categoryId
        }
        receipts[request.key] = request to receipt
        return receipt
    }
}

internal fun Month.recalculate(rows: Collection<Entry>): Month {
    val ledger = rows.filter { it.assignedPeriod == period }
        .sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.id })
    val expenses = ledger.filter { it.direction == "expense" }
    val income = ledger.filter { it.direction == "income" }.sumOf { it.amount }
    val total = expenses.sumOf { it.amount }
    val buckets = expenses.groupBy { it.category }.map { (category, items) ->
        Bucket(category, items.sumOf { it.amount })
    }
    val lines = budgets.lines.map { line ->
        val matches = rows.filter { it.direction == "expense" && it.category?.id == line.category.id &&
            it.date.startsWith("$period-") }
        val spent = matches.sumOf { it.amount }
        line.copy(spent = spent, remaining = line.limit - spent, entryIds = matches.map { it.id })
    }
    val budgetIds = lines.flatMap { it.entryIds }.toSet()
    val allocated = lines.sumOf { it.limit }
    val covered = lines.sumOf { it.spent }
    val calendar = YearMonth.parse(period)
    val first = calendar.atDay(1).toString()
    val last = if (today.startsWith("$period-")) {
        maxOf(today, ledger.firstOrNull { it.date.startsWith("$period-") }?.date ?: today)
    } else calendar.atEndOfMonth().toString()
    val byDay = ledger.groupBy { it.date.coerceIn(first, last) }
    var closing = 0L
    val daily = (1..LocalDate.parse(last).dayOfMonth).map { day ->
        val date = calendar.atDay(day).toString()
        val entries = byDay[date].orEmpty()
        entries.forEach {
            when (it.direction) {
                "income" -> closing += it.amount
                "expense" -> closing -= it.amount
            }
        }
        Day(date, closing, entries.filter { it.date != date }.map { it.id })
    }
    return copy(
        entries = ledger, summary = Summary(income, total, income - total, daily),
        possibleDuplicateCount = if (possibleDuplicateCount == 0) 0 else ledger.size - ledger.distinctBy {
            listOf(it.date, it.description, it.amount, it.account?.id)
        }.size,
        spending = spending.copy(total = total, buckets = buckets),
        budgets = Budgets(allocated, covered, allocated - covered, lines),
        extraBudgetEntries = rows.filter { it.assignedPeriod != period && it.id in budgetIds },
        goals = goals.map { goal ->
            if (goal.name == "Travel cap") goal.copy(progress = expenses.filter { it.category?.name == "Travel" }
                .sumOf { it.amount }) else goal
        },
    )
}
