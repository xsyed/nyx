package ca.scorptech.nyx.feature.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.Month
import kotlin.math.roundToInt

@Composable
internal fun InsightsScreen(month: Month, format: DisplayFormat, period: @Composable () -> Unit) {
    val spending = month.spending
    val lead = spending.buckets.maxByOrNull { it.amount }
    if (lead == null) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            period()
            Text("No spending")
        }
        return
    }
    val name = lead.category?.name ?: "Uncategorized"
    val share = if (spending.total > 0) (lead.amount * 100.0 / spending.total).roundToInt() else 0
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val sceneWidth = maxWidth
        Column(
            Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = sceneWidth * .93f)) {
                Planet(Modifier.matchParentSize(), closeUp = true)
                Column(
                    Modifier.padding(start = Edge, top = sceneWidth * .2f),
                    verticalArrangement = Arrangement.spacedBy(9.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CategoryIcon(name)
                        Text(name, Modifier.padding(start = 8.dp), fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    }
                    Text("$share%", fontSize = 58.sp, fontFamily = Figures, letterSpacing = (-2.7).sp)
                    Text(format.money(lead.amount), fontFamily = Figures, fontSize = 28.sp, color = Snow.copy(.86f))
                    LabelWithIcon("View entries", Icons.Outlined.ChevronRight, trailing = true)
                }
            }
            Column(Modifier.padding(top = 32.dp)) {
                period()
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        Modifier.background(Ice.copy(.14f), CircleShape).glass(true)
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryIcon(name)
                        Text(name, Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
                    }
                    CategoryIcon("Travel")
                    CategoryIcon("Food")
                    CategoryIcon("Transport")
                    LabelWithIcon("All", Icons.Outlined.GridView)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = Edge), verticalAlignment = Alignment.CenterVertically) {
                LabelWithIcon("Spending split", Icons.Outlined.PieChartOutline)
                Spacer(Modifier.weight(1f))
                Text(format.money(spending.total), fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Mist)
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(34.dp, Alignment.CenterHorizontally),
            ) {
                LabelWithIcon("Budgets", Icons.Outlined.AccountBalanceWallet)
                LabelWithIcon("Goals", Icons.Outlined.TrackChanges)
            }
        }
    }
}

@Composable
private fun LabelWithIcon(label: String, icon: ImageVector, trailing: Boolean = false) {
    Row(
        Modifier.heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!trailing) Icon(icon, null, Modifier.size(18.dp), tint = Ice)
        Text(label, fontSize = 14.sp, color = Snow.copy(.88f))
        if (trailing) Icon(icon, null, Modifier.size(16.dp), tint = Mist)
    }
}
