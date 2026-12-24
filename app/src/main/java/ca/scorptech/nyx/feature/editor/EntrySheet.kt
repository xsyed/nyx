package ca.scorptech.nyx.feature.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ca.scorptech.nyx.designsystem.AmountFormat

/** In-memory draft entry point. Saving is outside the read-only ledger slice. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EntrySheet(draft: EntryDraft, editor: EditorState) {
    var confirm by remember { mutableStateOf(false) }
    val original = draft.original
    val initial = original?.let { AmountFormat(draft.amountLocale).input(it.amount) }.orEmpty()
    val changed by rememberUpdatedState(
        draft.description != original?.description.orEmpty() || draft.rawAmount != initial,
    )
    fun close() {
        if (changed) confirm = true else editor.clear()
    }
    ModalBottomSheet(onDismissRequest = ::close, sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            if (target == SheetValue.Hidden && changed) {
                confirm = true
                false
            } else true
        },
    )) {
        Column(Modifier.padding(horizontal = 24.dp).verticalScroll(rememberScrollState()).imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (original == null) "Add entry" else "Edit entry", style = MaterialTheme.typography.titleLarge)
            Text(draft.date)
            OutlinedTextField(draft.rawAmount, editor::editAmount, label = { Text("Amount") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            OutlinedTextField(draft.description, editor::editDescription, label = { Text("Description") })
            TextButton(onClick = ::close) { Text("Close") }
        }
    }
    if (confirm) {
        AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Discard changes?") },
            confirmButton = { TextButton(onClick = editor::clear) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Keep editing") } })
    }
}
