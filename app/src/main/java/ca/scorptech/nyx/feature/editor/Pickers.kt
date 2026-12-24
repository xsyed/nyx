package ca.scorptech.nyx.feature.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import ca.scorptech.nyx.designsystem.Ice
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

@Composable
internal fun <T : Any> ChoiceDialog(
    title: String, choices: List<T>, selected: T?, none: String, name: (T) -> String,
    choose: (T?) -> Unit, dismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = dismiss, title = { Text(title) },
        confirmButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
        text = {
            LazyColumn(Modifier.fillMaxWidth().selectableGroup()) {
                items(listOf<T?>(null) + choices.sortedBy(name)) { option ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 50.dp)
                            .selectable(option == selected, role = Role.RadioButton) {
                                choose(option)
                                dismiss()
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(option?.let(name) ?: none, Modifier.weight(1f))
                        if (option == selected) Icon(Icons.Outlined.Check, null, tint = Ice)
                    }
                }
            }
        },
    )
}

private fun LocalDate.pickerMillis() = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
private fun Long.pickerDate() = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateDialog(draft: EntryDraft, editor: EditorState, dismiss: () -> Unit) {
    val period = YearMonth.parse(draft.period)
    val initial = LocalDate.parse(draft.date).takeIf { YearMonth.from(it) == period }
    val allowed = remember(period) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                YearMonth.from(utcTimeMillis.pickerDate()) == period
        }
    }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.pickerMillis(),
        initialDisplayedMonthMillis = period.atDay(1).pickerMillis(),
        yearRange = period.year..period.year, selectableDates = allowed,
    )
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            TextButton(enabled = state.selectedDateMillis != null, onClick = {
                state.selectedDateMillis?.let { editor.editDate(it.pickerDate().toString()) }
                dismiss()
            }) { Text("OK") }
        },
        dismissButton = {
            if (draft.original != null && !draft.initialDate.startsWith("${draft.period}-")) {
                TextButton(onClick = { editor.editDate(draft.initialDate); dismiss() }) { Text("Original date") }
            }
            TextButton(onClick = dismiss) { Text("Cancel") }
        },
    ) {
        DatePicker(state, title = null, headline = null, showModeToggle = false)
    }
}
