package ca.scorptech.nyx.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.Goal
import ca.scorptech.nyx.month.Month
import kotlin.math.roundToLong

internal val goalOrder = compareBy<Goal> { it.deadline == null }.thenBy { it.deadline }
    .thenBy { it.name }.thenBy { it.id }

internal fun Goal.periodLabel(format: DisplayFormat, selected: String) =
    if (basis == "month") format.month(period ?: selected) else "To date"

internal val Goal.fraction get() = if (target > 0) progress.toDouble() / target else null

private val Goal.action get() = when (kind) {
    "savings" -> "Saved"
    "debt" -> "Paid"
    else -> "Spent"
}

private val Goal.percentage get() = fraction?.let { "${(it * 100).roundToLong()}%" }

@Composable
internal fun GoalsScreen(month: Month, format: DisplayFormat, period: @Composable () -> Unit, back: () -> Unit) {
    val goals = remember(month.goals) { month.goals.sortedWith(goalOrder) }
    val first = goals.firstOrNull()
    Column(Modifier.fillMaxSize().padding(horizontal = Edge)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            ReturnTo("Insights", back, "goalsBack")
            if (first == null) IconButton(onClick = back) { Icon(Icons.Outlined.Close, "Close") }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val space = maxHeight * .16f
            LazyColumn(Modifier.fillMaxSize().testTag("goalList"),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(top = space, bottom = 32.dp)) {
                if (first != null) item {
                    Box(Modifier.fillMaxWidth(.69f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                        GoalRing(first.fraction)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(first.action, color = Mist, fontSize = 14.sp)
                            first.percentage?.let {
                                Text(it, fontFamily = Figures, fontSize = 34.sp, letterSpacing = (-1.4).sp)
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                item { period() }
                if (first == null) item {
                    Text("No goals", Modifier.padding(top = 24.dp), fontSize = 24.sp)
                } else item {
                    Column(Modifier.padding(top = 22.dp, bottom = space).semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(first.name, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        Text(format.money(first.progress), Modifier.padding(vertical = 6.dp),
                            fontFamily = Figures, fontSize = 42.sp, letterSpacing = (-1.5).sp)
                        Text(first.targetLabel(format), color = Mist)
                        Text(first.periodLabel(format, month.period), Modifier.padding(top = 4.dp), color = Ice)
                    }
                }
                items(goals.drop(1), key = { it.id }) { goal ->
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(58.dp)) { GoalRing(goal.fraction) }
                        Column(Modifier.weight(1f).padding(start = 16.dp)) {
                            Text(goal.name, fontWeight = FontWeight.SemiBold)
                            Text("${goal.action} ${format.money(goal.progress)} ${goal.targetLabel(format)}", color = Mist)
                            Text(listOfNotNull(goal.periodLabel(format, month.period), goal.percentage)
                                .joinToString(" · "), color = Ice)
                        }
                    }
                }
            }
        }
    }
}

private fun Goal.targetLabel(format: DisplayFormat) =
    if (target > 0) "of ${format.money(target)}" else "· No target"

@Composable
private fun GoalRing(fraction: Double?) {
    Canvas(Modifier.fillMaxSize()) {
        val radius = size.minDimension / 2
        val width = radius * .26f
        val inset = Offset(width / 2, width / 2)
        val bounds = Size(radius * 2 - width, radius * 2 - width)
        fun glass(edge: Color, shadow: Color, light: Color) = Brush.radialGradient(
            0f to Color.Transparent, .739f to Color.Transparent, .74f to edge,
            .76f to shadow, .9f to light, .97f to shadow, .99f to edge, 1f to edge,
            center = center, radius = radius,
        )
        drawCircle(Brush.radialGradient(listOf(Color(0xFF090C1D), Color.Transparent)))
        drawArc(glass(Color(0xFFC6D5E7), Color(0xFF121827), Color(0xFF38455C)),
            -90f, 360f, false, inset, bounds, style = Stroke(width))
        if (fraction != null && fraction > 0) {
            drawArc(glass(Color(0xFFF1EBFF), Color(0xFF8275CA), Color(0xFFD0BDFF)),
                -90f, 360f * fraction.coerceAtMost(1.0).toFloat(), false, inset, bounds, style = Stroke(width))
        }
        drawArc(Brush.radialGradient(listOf(Snow.copy(.85f), Color.Transparent),
            center = Offset(radius * .54f, radius * .27f), radius = width * .92f),
            -90f, 360f, false, inset, bounds, style = Stroke(width))
    }
}
