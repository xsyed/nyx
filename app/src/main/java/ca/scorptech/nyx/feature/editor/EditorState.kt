package ca.scorptech.nyx.feature.editor

import ca.scorptech.nyx.designsystem.AmountFormat
import ca.scorptech.nyx.month.Entry
import ca.scorptech.nyx.month.Month
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class EntryDraft(
    val ownerId: Long,
    val period: String,
    val original: Entry?,
    val amountLocale: Locale,
    val date: String,
    val rawAmount: String = original?.let { AmountFormat(amountLocale).input(it.amount) }.orEmpty(),
    val description: String = original?.description.orEmpty(),
) {
    val edited: Entry? = AmountFormat(amountLocale).parse(rawAmount)?.let {
        original?.copy(description = description, amount = it)
    }
}

internal class EditorState {
    private val current = MutableStateFlow<EntryDraft?>(null)
    val draft = current.asStateFlow()

    fun open(month: Month, entryId: Long, locale: Locale = Locale.getDefault(Locale.Category.FORMAT)) {
        check(current.value == null)
        val entry = month.entries.find { it.id == entryId }
            ?: month.extraBudgetEntries.single { it.id == entryId }
        current.value = EntryDraft(month.ownerId, entry.assignedPeriod ?: month.period, entry, locale, entry.date)
    }

    fun add(month: Month, locale: Locale) {
        check(current.value == null)
        val period = java.time.YearMonth.parse(month.period)
        val date = java.time.LocalDate.parse(month.today).coerceIn(period.atDay(1), period.atEndOfMonth())
        current.value = EntryDraft(month.ownerId, month.period, null, locale, date.toString())
    }

    fun editDescription(description: String) {
        current.value = checkNotNull(current.value).copy(description = description)
    }

    fun edit(description: String, amount: Long) {
        val open = checkNotNull(current.value)
        current.value = open.copy(description = description, rawAmount = AmountFormat(open.amountLocale).input(amount))
    }

    fun editAmount(raw: String) {
        current.value = checkNotNull(current.value).copy(rawAmount = raw)
    }

    fun clear() {
        current.value = null
    }
}
