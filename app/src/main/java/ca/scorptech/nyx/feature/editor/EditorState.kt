package ca.scorptech.nyx.feature.editor

import ca.scorptech.nyx.month.Entry
import ca.scorptech.nyx.month.Month
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class EntryDraft(
    val ownerId: Long,
    val period: String,
    val original: Entry,
    val edited: Entry = original,
)

internal class EditorState {
    private val current = MutableStateFlow<EntryDraft?>(null)
    val draft = current.asStateFlow()

    fun open(month: Month, entryId: Long) {
        check(current.value == null)
        current.value = EntryDraft(month.ownerId, month.period, month.entries.single { it.id == entryId })
    }

    fun edit(description: String, amount: Long) {
        val open = checkNotNull(current.value)
        current.value = open.copy(edited = open.edited.copy(description = description, amount = amount))
    }

    fun clear() {
        current.value = null
    }
}
