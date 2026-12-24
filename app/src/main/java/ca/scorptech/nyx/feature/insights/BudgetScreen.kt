package ca.scorptech.nyx.feature.insights

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.ShellState
import ca.scorptech.nyx.Tab
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.*

@Composable
internal fun BudgetPages(
    month: Month, format: DisplayFormat, period: @Composable () -> Unit,
    shell: ShellState, origin: Tab, open: ((Long) -> Unit)?, root: @Composable () -> Unit,
) {
    val pages = rememberSaveableStateHolder()
    val budgets = month.budgets
    val category = shell.budgetCategory
    if (!shell.budgetsOpen || !LocalTabVisible.current) {
        pages.SaveableStateProvider("root", root)
    } else if (category != null) {
        val line = budgets.lines.find { it.category.id == category }
        val entries = remember(month, line) { line?.let { month.budgetEntries(it) }.orEmpty() }
        LazyColumn(Modifier.fillMaxSize(), state = key(month.period) { rememberLazyListState() },
            contentPadding = PaddingValues(horizontal = Edge, vertical = 6.dp)) {
            item { ReturnTo("Budgets", shell::back, "budgetBack") }
            if (line != null) item { BudgetRow(line, format, Ice, Modifier) }
            item { period() }
            if (entries.isEmpty()) item {
                Text(if (line == null) "No category budget" else "No spending", color = Mist,
                    modifier = Modifier.padding(vertical = 24.dp))
            }
            items(entries, key = { it.id }) { entry ->
                EntryRow(entry, format, entry.assignedPeriod ?: month.period, onOpen = open)
            }
        }
    } else pages.SaveableStateProvider("budgets") {
        val lines = remember(budgets) { budgets.lines.sortedByDescending { it.limit } }
        LazyColumn(Modifier.fillMaxSize(), state = key(month.period) { rememberLazyListState() },
            contentPadding = PaddingValues(horizontal = Edge, vertical = 6.dp)) {
            item { ReturnTo(origin.name, shell::back, "budgetBack") }
            item {
                Column(Modifier.padding(top = 36.dp, bottom = 20.dp)) {
                    if (budgets.allocated <= 0) Text("No category budgets", fontSize = 24.sp)
                    else {
                        Text("Budget · ${format.money(budgets.covered)} of ${format.money(budgets.allocated)}",
                            color = Mist, fontSize = 15.sp)
                        Text(format.remaining(budgets.left), Modifier.padding(vertical = 6.dp),
                            color = if (budgets.left < 0) Coral else Ice,
                            fontFamily = Figures, fontSize = 42.sp, letterSpacing = (-1.5).sp)
                        Text(format.budgetUsage(budgets), color = Mist, fontSize = 14.sp)
                    }
                }
            }
            item { period() }
            item { Spacer(Modifier.height(20.dp)) }
            items(lines, key = { it.category.id }) { line ->
                val tint = shell.insights.world(line.category.id).study.tint
                BudgetRow(line, format, tint, Modifier.clickable(role = Role.Button,
                    onClickLabel = "View dated entries") { shell.budgetCategory = line.category.id })
            }
        }
    }
}

@Composable
private fun BudgetRow(
    line: BudgetLine, format: DisplayFormat, tint: Color, modifier: Modifier,
) {
    val color = if (line.remaining < 0) Coral else Mist
    Column(modifier.fillMaxWidth().heightIn(min = 96.dp), verticalArrangement = Arrangement.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clearAndSetSemantics { }) { InsightIcon(line.category.name, line.category.id) }
            Text(line.category.name, Modifier.weight(1f).padding(horizontal = 8.dp), fontSize = 15.sp)
            Text("${format.money(line.spent)} / ${format.money(line.limit)}", color = color, fontSize = 14.sp)
        }
        Spacer(Modifier.height(12.dp))
        BudgetBar(line.spent, line.limit, tint)
        Text(format.remaining(line.remaining), Modifier.align(Alignment.End).padding(top = 5.dp),
            color = color, fontSize = 12.sp)
    }
}
