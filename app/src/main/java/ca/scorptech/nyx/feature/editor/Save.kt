package ca.scorptech.nyx.feature.editor

import java.util.UUID

/** Null patch means omitted. ChoiceChange(null) explicitly removes a choice. */
internal data class ChoiceChange(val id: Long?)

internal sealed interface SaveRequest {
    val key: String

    data class Add(
        override val key: String,
        val period: String,
        val date: String,
        val description: String,
        val amount: Long,
        val direction: String,
        val categoryId: Long?,
        val accountId: Long?,
    ) : SaveRequest

    sealed interface Existing : SaveRequest {
        val entryId: Long
        val expectedVersion: String
    }

    data class Delete(
        override val key: String,
        override val entryId: Long,
        override val expectedVersion: String,
    ) : Existing

    data class Edit(
        override val key: String,
        override val entryId: Long,
        override val expectedVersion: String,
        val date: String? = null,
        val description: String? = null,
        val amount: Long? = null,
        val direction: String? = null,
        val category: ChoiceChange? = null,
        val account: ChoiceChange? = null,
    ) : Existing
}

internal fun EntryDraft.request(): SaveRequest {
    val key = UUID.randomUUID().toString()
    val value = checkNotNull(amount)
    val name = description.trim()
    val old = original ?: return SaveRequest.Add(key, period, date, name, value, direction,
        category?.id, account?.id)
    return SaveRequest.Edit(
        key, old.id, old.version,
        date.takeIf { it != old.date },
        name.takeIf { it != old.description },
        value.takeIf { it != old.amount },
        direction.takeIf { it != old.direction },
        ChoiceChange(category?.id).takeIf { it.id != old.category?.id },
        ChoiceChange(account?.id).takeIf { it.id != old.account?.id },
    )
}

internal sealed interface SaveResult {
    data class Receipt(
        val key: String, val action: String, val entryId: Long, val version: String?,
        val affectedPeriods: Set<String>,
    ) : SaveResult {
        fun matches(request: SaveRequest, period: String) =
            key == request.key && period in affectedPeriods && when (request) {
                is SaveRequest.Add -> action == "create" && entryId > 0 && !version.isNullOrBlank()
                is SaveRequest.Edit -> action == "edit" && entryId == request.entryId && !version.isNullOrBlank()
                is SaveRequest.Delete -> action == "delete" && entryId == request.entryId && version == null
            }
    }

    data class Invalid(val fields: Map<Field, String>) : SaveResult
    enum class Failure(val message: String) : SaveResult {
        Unconfirmed("Save unconfirmed"),
        Expired("Sign in again to save."),
        Invalid("Check the entry and try again."),
        Changed("Entry changed on the web"),
        Missing("Entry deleted"),
        Denied("You don’t have permission to change this entry."),
        KeyMismatch("This request already belongs to another change."),
    }
}
