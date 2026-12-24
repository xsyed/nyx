package ca.scorptech.nyx.feature.editor

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.LoadStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val fieldShape = RoundedCornerShape(16.dp)
private val panel = Brush.verticalGradient(
    0f to Color(0xFF292142), .38f to Color(0xFF100F1E), 1f to Color(0xFF090910),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EntrySheet(
    draft: EntryDraft, editor: EditorState, status: LoadStatus,
    save: () -> Unit, delete: () -> Unit, refresh: () -> Unit,
) {
    var confirm by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<Field?>(null) }
    val adding = draft.original == null
    val offline = status == LoadStatus.Stale || status == LoadStatus.Failed
    fun close() {
        val current = editor.draft.value ?: return
        if (current.pending != null || current.confirmingDelete) return
        if (current.changed || current.conflict) confirm = true else editor.clear()
    }
    val sheet = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            val current = editor.draft.value
            if (target == SheetValue.Hidden && current != null && (current.changed || current.frozen)) {
                close()
                false
            } else true
        },
    )
    ModalBottomSheet(
        onDismissRequest = ::close, sheetState = sheet, dragHandle = null,
        containerColor = Color(0xFF090910), contentColor = Snow,
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
        scrimColor = Night.copy(.74f),
    ) {
        // Keep even the text controls' transient editing state out of saved instance state.
        CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
            val focus = LocalFocusManager.current
            val keyboard = LocalSoftwareKeyboardController.current
            val amount = remember { FocusRequester() }
            val scroll = rememberScrollState()
            val scope = rememberCoroutineScope()
            val errors = if (draft.attempted) draft.errors else emptyMap()
            LaunchedEffect(draft.rejected) {
                if (draft.rejected.isNotEmpty()) {
                    scroll.animateScrollTo(if (Field.Amount in errors || Field.Description in errors) 0 else scroll.maxValue)
                }
            }
            fun choose(field: Field) {
                focus.clearFocus()
                picker = field
            }
            LaunchedEffect(Unit) {
                if (adding && !draft.changed && !draft.attempted) {
                    snapshotFlow { sheet.currentValue }.first { it == SheetValue.Expanded }
                    amount.requestFocus()
                    keyboard?.show()
                }
            }
            val backdrop = if (draft.confirmingDelete) Modifier.blur(8.dp).alpha(.32f) else Modifier
            Column(Modifier.fillMaxWidth().then(backdrop).background(panel).imePadding().navigationBarsPadding()) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 23.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(10.dp))
                    Spacer(Modifier.size(34.dp, 3.dp).background(Mist.copy(.45f), CircleShape))
                    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        IconButton(onClick = { focus.clearFocus(); close() }, enabled = draft.pending == null,
                            modifier = Modifier.align(Alignment.CenterStart).semantics {
                                text = AnnotatedString("Close")
                            }) {
                            Icon(Icons.Outlined.Close, null, Modifier.size(18.dp))
                        }
                        Text(if (adding) "Add entry" else "Edit entry", Modifier.semantics { heading() },
                            fontSize = 16.sp, fontWeight = FontWeight.Medium)
                        if (!adding) {
                            IconButton(
                                onClick = { focus.clearFocus(); editor.askDelete() },
                                enabled = !draft.frozen && status == LoadStatus.Ready,
                                modifier = Modifier.align(Alignment.CenterEnd),
                            ) {
                                Icon(Icons.Outlined.DeleteOutline, "Delete entry", Modifier.size(19.dp), Coral)
                            }
                        }
                    }
                    Direction(draft, editor)
                    Problem(errors[Field.Direction])
                    Amount(draft, editor, amount, errors[Field.Amount])
                    Problem(errors[Field.Amount])
                    Spacer(Modifier.height(12.dp))
                    Description(draft, editor, errors[Field.Description])
                    Problem(errors[Field.Description])
                    if (draft.direction != "unassigned") {
                        Shortcuts(draft, editor)
                        Row(Modifier.fillMaxWidth().field("Category", draft.category?.name ?: "Uncategorized", !draft.frozen) {
                            choose(Field.Category)
                        },
                            verticalAlignment = Alignment.CenterVertically) {
                            val category = draft.category
                            if (category == null) Icon(Icons.Outlined.RadioButtonUnchecked, null,
                                Modifier.size(16.dp), Ice)
                            else Box(Modifier.clearAndSetSemantics { }) { CategoryIcon(category.name, id = category.id) }
                            Text(category?.name ?: "Uncategorized",
                                Modifier.weight(1f).padding(horizontal = 10.dp), fontSize = 14.sp)
                            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(15.dp), Mist)
                        }
                        Problem(errors[Field.Category])
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.weight(1f).field("Entry account", draft.account?.name ?: "No account", !draft.frozen) {
                            choose(Field.Account)
                        },
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Outlined.AccountBalanceWallet, null, Modifier.size(16.dp), Mist)
                            Text(draft.account?.name ?: "No account", Modifier.weight(1f).padding(start = 6.dp),
                                fontSize = 13.sp)
                            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(14.dp), Mist)
                        }
                        Row(Modifier.weight(1.12f).field("Transaction date", draft.date, !draft.frozen) { choose(Field.Date) },
                            verticalAlignment = Alignment.CenterVertically) {
                            Text(draft.date, Modifier.weight(1f), fontSize = 13.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                            Icon(Icons.Outlined.CalendarToday, null, Modifier.size(15.dp), Mist)
                        }
                    }
                    Problem(errors[Field.Account])
                    Problem(errors[Field.Date])
                    if (!draft.date.startsWith("${draft.period}-")) {
                        Text("Assigned to ${DisplayFormat(draft.amountLocale).month(draft.period)}",
                            Modifier.padding(top = 6.dp), color = Mist, fontSize = 13.sp)
                    }
                }
                Column(Modifier.padding(horizontal = 23.dp, vertical = 16.dp)) {
                    draft.failure?.let {
                        val message = if (draft.deleting && it == SaveResult.Failure.Unconfirmed)
                            "Delete unconfirmed" else it.message
                        Text(message, Modifier.fillMaxWidth().padding(bottom = 12.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite }, color = Coral, fontSize = 13.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                    if (offline) Problem(if (draft.deleting) "Connect to retry deletion." else "Connect to save this entry.")
                    val label = when {
                        draft.deleting && draft.saving -> "Deleting…"
                        draft.saving -> "Saving…"
                        offline -> "Retry connection"
                        draft.conflict -> "Reload"
                        draft.deleting -> "Retry delete"
                        draft.pending != null -> "Retry save"
                        adding -> "Save entry"
                        else -> "Save changes"
                    }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 50.dp).clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFFDED4FF), Ice)))
                            .clickable(enabled = !draft.confirmingDelete && !draft.saving &&
                                (status == LoadStatus.Ready || offline), role = Role.Button) {
                                focus.clearFocus()
                                when {
                                    offline -> refresh()
                                    draft.conflict -> confirm = true
                                    draft.deleting -> delete()
                                    else -> {
                                        save()
                                        if (draft.errors.isNotEmpty()) scope.launch {
                                            scroll.animateScrollTo(if (Field.Amount in draft.errors ||
                                                Field.Description in draft.errors) 0 else scroll.maxValue)
                                        }
                                    }
                                }
                            },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(if (draft.deleting) Icons.Outlined.DeleteOutline else Icons.Outlined.Check,
                            null, Modifier.size(16.dp), Night)
                        Spacer(Modifier.width(7.dp))
                        Text(label, color = Color(0xFF17122D),
                            fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
            when (picker) {
                Field.Category -> ChoiceDialog("Category", draft.categories, draft.category,
                    "Uncategorized", { it.name }, editor::chooseCategory) { picker = null }
                Field.Account -> ChoiceDialog("Account", draft.choices.accounts, draft.account,
                    "No account", { it.name }, editor::chooseAccount) { picker = null }
                Field.Date -> DateDialog(draft, editor) { picker = null }
                else -> Unit
            }
            if (draft.confirmingDelete) {
                DeleteDialog(checkNotNull(draft.original), draft.amountLocale, status == LoadStatus.Ready,
                    editor::keep, delete)
            } else if (confirm) {
                AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Discard changes?") },
                    confirmButton = { TextButton(onClick = {
                        editor.clear()
                        if (draft.conflict) refresh()
                    }) { Text(if (draft.conflict) "Discard and reload" else "Discard") } },
                    dismissButton = { TextButton(onClick = { confirm = false }) {
                        Text(if (draft.conflict) "Keep draft" else "Keep editing")
                    } })
            }
        }
    }
}

private fun Modifier.field(label: String, value: String, enabled: Boolean, onClick: () -> Unit) =
    heightIn(min = 50.dp).clip(fieldShape).background(Snow.copy(.055f))
        .semantics {
            contentDescription = label
            stateDescription = value
        }.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 6.dp)

@Composable
private fun Problem(message: String?) {
    if (message != null) Text(message, Modifier.fillMaxWidth().padding(vertical = 4.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }, color = Coral, fontSize = 13.sp)
}

@Composable
private fun Direction(draft: EntryDraft, editor: EditorState) {
    val unassigned = draft.original?.direction == "unassigned"
    Row(Modifier.widthIn(max = if (unassigned) 350.dp else 220.dp).selectableGroup()) {
        for (value in if (unassigned) listOf("expense", "income", "unassigned") else listOf("expense", "income")) {
            val selected = value == draft.direction
            val tint = if (!selected) Mist else when (value) {
                "income" -> Mint
                "expense" -> Coral
                else -> Snow
            }
            Box(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                .selectable(selected, enabled = !draft.frozen, role = Role.RadioButton) { editor.chooseDirection(value) },
                contentAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth().heightIn(min = 38.dp)
                    .then(if (selected) Modifier.glass(true) else Modifier),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (value != "unassigned") {
                        Icon(if (value == "income") Icons.Outlined.SouthWest else Icons.Outlined.NorthEast,
                            null, Modifier.size(15.dp), tint)
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(value.replaceFirstChar { it.uppercaseChar() }, color = tint, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun Amount(draft: EntryDraft, editor: EditorState, focus: FocusRequester, problem: String?) {
    val locale = draft.amountLocale
    val example = remember(locale) { DisplayFormat(locale).money(1) }
    val placeholder = remember(locale) { AmountFormat(locale).input(0) }
    val (sign, tint) = when (draft.direction) {
        "income" -> "+" to Mint
        "expense" -> "−" to Coral
        else -> "" to Mist
    }
    val style = LocalTextStyle.current.copy(fontFamily = Figures, fontSize = 44.sp, lineHeight = 54.sp,
        color = Snow, letterSpacing = (-1.4).sp)
    val measure = rememberTextMeasurer()
    val width = measure.measure(draft.rawAmount.ifEmpty { placeholder }.take(12), style, maxLines = 1).size.width
    val fieldWidth = with(LocalDensity.current) { (width.toDp() + 4.dp).coerceAtLeast(48.dp) }
    var focused by remember { mutableStateOf(false) }
    Row(Modifier.heightIn(min = 78.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(sign + example.takeWhile { !it.isDigit() }, color = tint, fontFamily = Figures, fontSize = 26.sp)
        BasicTextField(
            draft.rawAmount, editor::editAmount,
            Modifier.weight(1f, fill = false).padding(horizontal = 5.dp).width(fieldWidth)
                .heightIn(min = 48.dp).focusRequester(focus).onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = "Amount"; if (problem != null) error(problem) },
            enabled = !draft.frozen, singleLine = true, textStyle = style, cursorBrush = SolidColor(Ice),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            decorationBox = { input ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (draft.rawAmount.isEmpty()) Text(placeholder, color = Mist, style = style)
                    input()
                    if (focused || problem != null) Spacer(Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth().height(1.dp).background(if (problem != null) Coral else Ice))
                }
            },
        )
        Text(example.takeLastWhile { !it.isDigit() }, color = tint, fontFamily = Figures, fontSize = 26.sp)
    }
}

@Composable
private fun Description(draft: EntryDraft, editor: EditorState, problem: String?) {
    BasicTextField(
        draft.description, editor::editDescription,
        Modifier.fillMaxWidth().heightIn(min = 50.dp).background(Snow.copy(.055f), fieldShape)
            .semantics { contentDescription = "Description"; if (problem != null) error(problem) },
        textStyle = LocalTextStyle.current.copy(color = Snow, fontSize = 16.sp),
        enabled = !draft.frozen, cursorBrush = SolidColor(Ice), maxLines = 5,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        decorationBox = { input ->
            Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Notes, null, Modifier.size(18.dp), Mist)
                Spacer(Modifier.width(9.dp))
                Box {
                    if (draft.description.isEmpty()) Text("Description", color = Mist, fontSize = 16.sp)
                    input()
                }
            }
        },
    )
}

@Composable
private fun Shortcuts(draft: EntryDraft, editor: EditorState) {
    if (draft.shortcuts.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp).horizontalScroll(rememberScrollState())
        .selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
        for (category in draft.shortcuts) {
            val selected = category.id == draft.category?.id
            Box(Modifier.size(48.dp).clip(CircleShape).selectable(selected, enabled = !draft.frozen, role = Role.RadioButton) {
                editor.chooseCategory(category)
            }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp).background(Snow.copy(if (selected) .2f else .06f), CircleShape)
                    .then(if (selected) Modifier.glass(true) else Modifier), contentAlignment = Alignment.Center) {
                    CategoryIcon(category.name, id = category.id)
                }
            }
        }
    }
}
