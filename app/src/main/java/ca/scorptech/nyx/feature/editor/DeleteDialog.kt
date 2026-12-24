package ca.scorptech.nyx.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.Entry
import java.util.Locale

@Composable
internal fun DeleteDialog(
    saved: Entry, locale: Locale, ready: Boolean, keep: () -> Unit, delete: () -> Unit,
) {
    Dialog(onDismissRequest = keep, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val safeAction = remember { FocusRequester() }
        val shape = RoundedCornerShape(26.dp)
        val amount = DisplayFormat(locale).money(saved.amount, cents = true)
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth(.84f)
                .background(Brush.verticalGradient(listOf(Color(0xFF241F38), Color(0xFF12111F))), shape)
                .border(1.dp, Brush.verticalGradient(listOf(Snow.copy(.25f), Snow.copy(.06f))), shape)
                .padding(horizontal = 18.dp).padding(top = 24.dp, bottom = 17.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CategoryIcon(saved.category?.name ?: if (saved.direction == "income") "Income" else "Uncategorized",
                    orb = true, id = saved.category?.id)
                Text("Delete entry?", Modifier.padding(top = 10.dp).semantics { heading() },
                    fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Snow)
                Text("${saved.description} · $amount", Modifier.padding(top = 9.dp),
                    color = Snow, fontSize = 13.sp, textAlign = TextAlign.Center)
                Text("This can’t be undone.", Modifier.padding(top = 3.dp),
                    color = Mist, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            Row(Modifier.padding(top = 15.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                TextButton(
                    onClick = keep, modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .focusRequester(safeAction).background(Snow.copy(.06f), CircleShape)
                        .border(2.dp, Ice, CircleShape),
                ) { Text("Keep", color = Snow) }
                TextButton(
                    onClick = delete, enabled = ready,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).background(Coral.copy(.085f), CircleShape),
                ) { Text("Delete", color = if (ready) Coral else Mist) }
            }
        }
        LaunchedEffect(Unit) { safeAction.requestFocus() }
    }
}
