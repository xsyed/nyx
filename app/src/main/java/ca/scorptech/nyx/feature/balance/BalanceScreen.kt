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
import ca.scorptech.nyx.month.Month
import ca.scorptech.nyx.month.activityGroups

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BalanceScreen(month: Month, format: DisplayFormat, period: @Composable () -> Unit,
    profile: @Composable () -> Unit, onOpen: ((Long?) -> Unit)?, onBudget: () -> Unit, onRecent: () -> Unit,
) {
    val label = format.month(month.period)
    val days = month.summary.daily
    var selected by remember(month.period, days) { mutableStateOf<Int?>(null) }
    val day = selected?.let { days[it] }
    val amount = format.formattedMoney(day?.closing ?: month.summary.net, cents = true)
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
                Flow("Income", "+" + format.money(month.summary.income), income = true)
                Flow("Expenses", "−" + format.money(month.summary.expenses), income = false)
            }
            Budget(month.budgets, format, onBudget)
            Column(Modifier.fillMaxWidth().padding(horizontal = Edge)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.heightIn(min = 48.dp).clickable(onClick = onRecent),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Recent", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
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
                val recent = remember(month.entries) { month.activityGroups().values.asSequence().flatten().take(2).toList() }
                recent.forEach { entry ->
                    EntryRow(entry, format, month.period, recent = true, onOpen = onOpen)
                }
            }
        }
    }
}

@Composable
private fun Flow(label: String, amount: String, income: Boolean) {
    val color = if (income) Mint else Coral
    // At large font sizes give each flow its own line and the full remaining width.
    val width = if (largeText) Modifier.fillMaxWidth() else Modifier
    Row(verticalAlignment = Alignment.CenterVertically) {
        Orb(if (income) Icons.Outlined.SouthWest else Icons.Outlined.NorthEast, color, 35.dp)
        Column(Modifier.padding(start = 9.dp).then(width)) {
            Text(label, width, color = Mist, fontSize = 14.sp)
            BasicText(
                amount,
                modifier = width,
                style = LocalTextStyle.current.copy(color = color, fontWeight = FontWeight.SemiBold),
                autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 18.sp),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun Budget(budgets: Budgets, format: DisplayFormat, onBudget: () -> Unit) {
    if (budgets.allocated <= 0L) return
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp)
        .clickable(role = Role.Button, onClickLabel = "View budgets", onClick = onBudget)
        .semantics { stateDescription = "${format.money(budgets.covered)} of ${format.money(budgets.allocated)}" }
        .padding(horizontal = Edge, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Budget", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(format.budgetUsage(budgets), color = Mist, fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Text(format.remaining(budgets.left), color = if (budgets.left < 0) Coral else Ice, fontSize = 14.sp)
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Mist)
        }
        Spacer(Modifier.height(11.dp))
        BudgetBar(budgets.covered, budgets.allocated)
    }
}
