package ca.scorptech.nyx.feature.editor

import ca.scorptech.nyx.designsystem.AmountFormat
import ca.scorptech.nyx.month.*
import java.text.DecimalFormatSymbols
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import java.util.UUID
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
    val confirmingDelete: Boolean = false,
    val pending: SaveRequest? = null,
    val saving: Boolean = false,
    val failure: SaveResult.Failure? = null,
    val rejected: Map<Field, String> = emptyMap(),
) {
    val conflict = failure == SaveResult.Failure.Changed || failure == SaveResult.Failure.Missing
    val deleting = pending is SaveRequest.Delete
    val frozen = confirmingDelete || pending != null || conflict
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
        putAll(rejected)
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

    private fun update(vararg fields: Field, change: EntryDraft.() -> EntryDraft) {
        val draft = current.value ?: return
        if (fields.isNotEmpty() && draft.frozen) return
        val next = draft.change()
        current.value = if (fields.isEmpty() || next == draft) next else
            next.copy(rejected = draft.rejected - fields.toSet(), failure = null)
    }

    fun refreshChoices(month: Month) = update {
        if (ownerId == month.ownerId && !frozen) copy(choices = month.editorChoices()) else this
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

    fun editDescription(description: String) = update(Field.Description) { copy(description = description) }
    fun edit(description: String, amount: Long) = update(Field.Description, Field.Amount) {
        copy(description = description, rawAmount = AmountFormat(amountLocale).input(amount))
    }

    fun editAmount(raw: String) = update(Field.Amount) { copy(rawAmount = raw) }
    fun editDate(date: String) = update(Field.Date) { copy(date = date) }
    fun chooseCategory(category: Category?) = update(Field.Category) { copy(category = category) }
    fun chooseAccount(account: Account?) = update(Field.Account) { copy(account = account) }
    fun chooseDirection(value: String) = update(Field.Direction, Field.Category) {
        copy(direction = value, category = category?.takeIf { it.direction == value })
    }

    fun askDelete() = update {
        if (original != null && !frozen) copy(confirmingDelete = true) else this
    }

    fun keep() = update { copy(confirmingDelete = false) }

    fun beginDelete(ownerId: Long): SaveRequest.Delete? {
        val draft = current.value ?: return null
        val saved = draft.original ?: return null
        if (draft.ownerId != ownerId || draft.saving || draft.conflict) return null
        val request = when (val pending = draft.pending) {
            is SaveRequest.Delete -> pending
            null -> if (draft.confirmingDelete) {
                SaveRequest.Delete(UUID.randomUUID().toString(), saved.id, saved.version)
            } else return null
            else -> return null
        }
        current.value = draft.copy(confirmingDelete = false, pending = request, saving = true, failure = null)
        return request
    }

    fun beginSave(ownerId: Long): SaveRequest? {
        val draft = current.value ?: return null
        if (draft.ownerId != ownerId || draft.saving || draft.conflict ||
            draft.confirmingDelete || draft.deleting) return null
        if (draft.pending == null && draft.errors.isNotEmpty()) {
            current.value = draft.copy(attempted = true)
            return null
        }
        if (draft.pending == null && draft.original != null && draft.edited == draft.original) {
            clear()
            return null
        }
        val request = draft.pending ?: draft.request()
        current.value = draft.copy(pending = request, attempted = true, saving = true, failure = null)
        return request
    }

    fun reject(result: SaveResult.Invalid) = update {
        copy(pending = null, saving = false, rejected = result.fields)
    }

    fun fail(reason: SaveResult.Failure) = update {
        val retry = reason == SaveResult.Failure.Unconfirmed || reason == SaveResult.Failure.Expired
        copy(pending = pending.takeIf { retry }, saving = false, failure = reason)
    }

    fun restore(draft: EntryDraft, verifiedOwner: Long) {
        if (draft.ownerId == verifiedOwner) current.value = draft
    }

    fun clear() {
        current.value = null
    }
}
