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
    val original: Entry,
    val amountLocale: Locale,
    val rawAmount: String = AmountFormat(amountLocale).input(original.amount),
    val description: String = original.description,
) {
    val edited: Entry? = AmountFormat(amountLocale).parse(rawAmount)?.let {
        original.copy(description = description, amount = it)
    }
}

internal class EditorState {
    private val current = MutableStateFlow<EntryDraft?>(null)
    val draft = current.asStateFlow()

    fun open(month: Month, entryId: Long, locale: Locale = Locale.getDefault(Locale.Category.FORMAT)) {
        check(current.value == null)
        current.value = EntryDraft(month.ownerId, month.period, month.entries.single { it.id == entryId }, locale)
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
