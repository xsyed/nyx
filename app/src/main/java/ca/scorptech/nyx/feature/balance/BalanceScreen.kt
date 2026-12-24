package ca.scorptech.nyx.feature.balance

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.Budgets
import ca.scorptech.nyx.month.Entry
import ca.scorptech.nyx.month.Month

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BalanceScreen(month: Month, format: DisplayFormat, period: @Composable () -> Unit,
    profile: @Composable () -> Unit, onOpen: ((Long?) -> Unit)?, onBudget: () -> Unit, onRecent: () -> Unit,
) {
    val label = remember(format, month.period) { format.month(month.period) }
    val days = month.summary.daily
    var selected by remember(month.period, days) { mutableStateOf<Int?>(null) }
    val day = selected?.let { days[it] }
    val closing = day?.closing ?: month.summary.net
    val amount = remember(format, closing) { format.formattedMoney(closing, cents = true) }
    val description = if (day == null) "Monthly balance, $label, ${amount.text}"
        else "Daily balance, ${format.day(day.date)}, ${amount.text}"
    BoxWithConstraints(Modifier.fillMaxSize()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly,
        ) {
            Box(
                Modifier.fillMaxWidth().padding(top = 18.dp, start = 8.dp, end = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                key(day == null) {
                    BalanceAmount(amount, description, roll = day == null)
                }
                Box(Modifier.align(Alignment.CenterEnd)) { profile() }
            }
            Trace(month, format, selected) { selected = it }
            period()
            FlowRow(Modifier.fillMaxWidth().padding(horizontal = Edge),
                horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Flow("Income", month.summary.income, format, income = true)
                Flow("Expenses", month.summary.expenses, format, income = false)
            }
            Budget(month.budgets, format, onBudget)
            Column(Modifier.fillMaxWidth().padding(horizontal = Edge)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.heightIn(min = 48.dp).clickable(onClick = onRecent),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Recent", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Mist)
                    }
                    Spacer(Modifier.weight(1f))
                    if (onOpen != null) {
                        androidx.compose.material3.IconButton(onClick = { onOpen(null) },
                            modifier = Modifier.semantics { contentDescription = "Add entry" }) {
                            Orb(Icons.Outlined.Add, Ice, 31.dp)
                        }
                    }
                }
                // Find the newest pair without sorting and grouping the entire ledger on each month switch.
                val recent = remember(month.entries) {
                    val order = compareBy<Entry> { it.date }.thenBy { it.id }
                    val first = month.entries.maxWithOrNull(order)
                    val second = month.entries.asSequence().filterNot { it === first }.maxWithOrNull(order)
                    listOfNotNull(first, second)
                }
                recent.forEach { entry ->
                    EntryRow(entry, format, month.period, recent = true, onOpen = onOpen)
                }
            }
        }
    }
}

@Composable
private fun Flow(label: String, value: Long, format: DisplayFormat, income: Boolean) {
    val color = if (income) Mint else Coral
    val amount = remember(value, format, income) { (if (income) "+" else "−") + format.money(value) }
    // At large font sizes give each flow its own line and the full remaining width.
    val width = if (largeText) Modifier.fillMaxWidth() else Modifier
    Row(verticalAlignment = Alignment.CenterVertically) {
        Orb(if (income) Icons.Outlined.SouthWest else Icons.Outlined.NorthEast, color, 32.dp)
        Column(Modifier.padding(start = 9.dp).then(width)) {
            Text(label, width, color = Mist, fontSize = 13.sp, lineHeight = 17.sp)
            BasicText(
                amount,
                modifier = width,
                style = LocalTextStyle.current.copy(color = color, fontWeight = FontWeight.SemiBold),
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 17.sp),
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Budget(budgets: Budgets, format: DisplayFormat, onBudget: () -> Unit) {
    if (budgets.allocated <= 0L) return
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clickable(role = Role.Button, onClickLabel = "View budgets", onClick = onBudget)
        .semantics { stateDescription = "${format.money(budgets.covered)} of ${format.money(budgets.allocated)}" }
        .padding(horizontal = Edge, vertical = 6.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Row(Modifier.padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Budget", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(format.budgetUsage(budgets), Modifier.padding(start = 9.dp), color = Mist, fontSize = 12.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(format.remaining(budgets.left), color = if (budgets.left < 0) Coral else Ice, fontSize = 14.sp)
                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Mist)
            }
        }
        Spacer(Modifier.height(11.dp))
        BudgetBar(budgets.covered, budgets.allocated)
    }
}
