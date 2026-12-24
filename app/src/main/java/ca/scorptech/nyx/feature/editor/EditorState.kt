package ca.scorptech.nyx.feature.editor

import ca.scorptech.nyx.designsystem.AmountFormat
import ca.scorptech.nyx.month.*
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class Field { Amount, Description, Direction, Category, Account, Date }

internal data class EntryDraft(
    val ownerId: Long,
    val period: String,
    val original: Entry?,
    val amountLocale: Locale,
    val initialDate: String,
    val choices: Choices,
    val date: String = initialDate,
    val rawAmount: String = original?.let { AmountFormat(amountLocale).input(it.amount) }.orEmpty(),
    val description: String = original?.description.orEmpty(),
    val direction: String = original?.direction ?: "expense",
    val category: Category? = original?.category,
    val account: Account? = original?.account,
    val attempted: Boolean = false,
) {
    val amount = AmountFormat(amountLocale).parse(rawAmount)
    val categories = choices.categories.filter { it.direction == direction }
    val shortcuts = choices.recentCategoryIds.distinct().mapNotNull { id ->
        categories.find { it.id == id }
    }.take(6)
    val changed = description != original?.description.orEmpty() ||
        rawAmount != original?.let { AmountFormat(amountLocale).input(it.amount) }.orEmpty() ||
        date != initialDate || direction != (original?.direction ?: "expense") ||
        category?.id != original?.category?.id || account?.id != original?.account?.id

    val errors = buildMap {
        if (amount == null) put(Field.Amount,
            "Enter a positive amount up to ${AmountFormat(amountLocale).input(9_999_999_999L)} with at most two decimal places.")
        val trimmed = description.trim()
        if (trimmed.codePointCount(0, trimmed.length) !in 1..500)
            put(Field.Description, "Enter a description of 1–500 characters.")
        if (direction != "expense" && direction != "income" &&
            !(direction == "unassigned" && original?.direction == direction))
            put(Field.Direction, "Choose Expense or Income.")
        if (category != null && (category.direction != direction || categories.none { it.id == category.id }))
            put(Field.Category, "Choose an available category.")
        if (account != null && choices.accounts.none { it.id == account.id })
            put(Field.Account, "Choose an available account.")
        val actual = runCatching { LocalDate.parse(date) }.getOrNull()
        if (actual == null || (date != original?.date && YearMonth.from(actual).toString() != period))
            put(Field.Date, "Choose a date in $period.")
    }

    val edited: Entry? = if (errors.isEmpty()) original?.copy(
        description = description.trim(), amount = checkNotNull(amount), date = date,
        direction = direction, category = category, account = account,
    ) else null
}

internal class EditorState {
    private val current = MutableStateFlow<EntryDraft?>(null)
    val draft = current.asStateFlow()

    fun open(month: Month, entryId: Long, locale: Locale = Locale.getDefault(Locale.Category.FORMAT)) {
        check(current.value == null)
        val entry = month.entries.find { it.id == entryId }
            ?: month.extraBudgetEntries.single { it.id == entryId }
        current.value = EntryDraft(month.ownerId, entry.assignedPeriod ?: month.period, entry, locale,
            entry.date, month.editorChoices())
    }

    fun add(month: Month, locale: Locale) {
        check(current.value == null)
        val period = YearMonth.parse(month.period)
        val date = LocalDate.parse(month.today).coerceIn(period.atDay(1), period.atEndOfMonth())
        current.value = EntryDraft(month.ownerId, month.period, null, locale, date.toString(), month.editorChoices())
    }

    private fun update(change: EntryDraft.() -> EntryDraft) {
        current.value = current.value?.change()
    }

    fun refreshChoices(month: Month) = update {
        if (ownerId == month.ownerId) copy(choices = month.editorChoices()) else this
    }

    fun localize(locale: Locale) = update {
        // Never reinterpret invalid pasted input as a valid amount on a locale change.
        if (locale == amountLocale || (rawAmount.isNotEmpty() && amount == null)) return@update this
        val old = DecimalFormatSymbols.getInstance(amountLocale)
        val new = DecimalFormatSymbols.getInstance(locale)
        val localized = rawAmount.map { c ->
            if (c == old.decimalSeparator) new.decimalSeparator else new.zeroDigit + c.digitToInt()
        }.joinToString("")
        copy(amountLocale = locale, rawAmount = localized)
    }

    fun editDescription(description: String) = update { copy(description = description) }
    fun edit(description: String, amount: Long) = update {
        copy(description = description, rawAmount = AmountFormat(amountLocale).input(amount))
    }

    fun editAmount(raw: String) = update { copy(rawAmount = raw) }
    fun editDate(date: String) = update { copy(date = date) }
    fun chooseCategory(category: Category?) = update { copy(category = category) }
    fun chooseAccount(account: Account?) = update { copy(account = account) }
    fun chooseDirection(value: String) = update {
        copy(direction = value, category = category?.takeIf { it.direction == value })
    }

    fun validate() = update { copy(attempted = true) }

    fun clear() {
        current.value = null
    }
}
