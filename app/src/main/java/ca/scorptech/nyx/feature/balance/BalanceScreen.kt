package ca.scorptech.nyx.feature.balance

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.Budgets
import ca.scorptech.nyx.month.Day
import ca.scorptech.nyx.month.Month

@Composable
internal fun BalanceScreen(month: Month, format: DisplayFormat, period: @Composable () -> Unit,
    profile: @Composable () -> Unit, onRecent: () -> Unit,
) {
    val label = format.month(month.period)
    val amount = format.formattedMoney(month.summary.net, cents = true)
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
                BasicText(
                    buildAnnotatedString {
                        append(amount.text)
                        amount.fraction?.let { range ->
                            addStyle(
                                SpanStyle(fontSize = .62.em, color = Color(0xFFDDDAF1), letterSpacing = (-.038).em),
                                range.first, range.last + 1,
                            )
                        }
                    },
                    Modifier.padding(horizontal = 48.dp).clearAndSetSemantics {
                        contentDescription = "Monthly balance, $label, ${amount.text}"
                    },
                    style = TextStyle(color = Snow, fontFamily = Figures, letterSpacing = (-.05).em),
                    autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 60.sp),
                    maxLines = 1,
                )
                Box(Modifier.align(Alignment.CenterEnd)) { profile() }
            }
            Trace(month.summary.daily, format)
            period()
            Row(Modifier.fillMaxWidth().padding(horizontal = Edge), horizontalArrangement = Arrangement.SpaceBetween) {
                Flow("Income", "+" + format.money(month.summary.income), income = true)
                Flow("Expenses", "−" + format.money(month.summary.expenses), income = false)
            }
            Budget(month.budgets, format)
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
                    Orb(Icons.Outlined.Add, Ice, 31.dp)
                }
                month.entries.take(2).forEach { EntryRow(it, format, recent = true) }
            }
        }
    }
}

@Composable
private fun Flow(label: String, amount: String, income: Boolean) {
    val color = if (income) Mint else Coral
    Row(verticalAlignment = Alignment.CenterVertically) {
        Orb(if (income) Icons.Outlined.SouthWest else Icons.Outlined.NorthEast, color, 35.dp)
        Column(Modifier.padding(start = 9.dp)) {
            Text(label, color = Mist, fontSize = 14.sp)
            Text(amount, color = color, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        }
    }
}

@Composable
private fun Budget(budgets: Budgets, format: DisplayFormat) {
    if (budgets.allocated <= 0L) return
    val fraction = (budgets.covered.toFloat() / budgets.allocated).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().padding(horizontal = Edge, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Budget", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(format.money(budgets.left) + " left", color = Ice, fontSize = 14.sp)
            Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Mist)
        }
        Spacer(Modifier.height(11.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).background(Snow.copy(.11f), CircleShape)) {
            val fill = Brush.verticalGradient(listOf(Color(0xFFE3DCFF), Ice, Color(0xFF9273EA)))
            Spacer(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(fill, CircleShape))
        }
    }
}

@Composable
private fun Trace(days: List<Day>, format: DisplayFormat) {
    if (days.isEmpty()) return
    Column {
        Spacer(
            Modifier.fillMaxWidth().height(188.dp).drawWithCache {
                val min = days.minOf { it.closing }
                val span = days.maxOf { it.closing }.toDouble() - min
                val pad = 13.dp.toPx()
                val points = days.mapIndexed { index, day ->
                    val ratio = if (span == 0.0) .5f else ((day.closing.toDouble() - min) / span).toFloat()
                    Offset(
                        pad + (size.width - pad * 2) * index / days.lastIndex.coerceAtLeast(1),
                        pad + (size.height - pad * 2) * (1f - ratio),
                    )
                }
                val last = points.last()
                val line = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                }
                val area = Path().apply {
                    addPath(line)
                    lineTo(last.x, size.height)
                    lineTo(pad, size.height)
                    close()
                }
                val wash = Brush.verticalGradient(
                    0f to Ice.copy(.38f), .5f to Ice.copy(.05f), 1f to Color.Transparent,
                )
                val glow = Brush.radialGradient(listOf(Ice.copy(.8f), Color.Transparent), last, 16.dp.toPx())
                onDrawBehind {
                    drawPath(area, wash)
                    for (i in 12 downTo 1) {
                        drawPath(
                            line, Ice.copy(.022f + .11f / i),
                            style = Stroke(i * 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
                        )
                    }
                    drawPath(line, Ice, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(line, Snow.copy(.73f), style = Stroke(.85.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawCircle(glow, 16.dp.toPx(), last)
                    drawCircle(Ice, 6.dp.toPx(), last)
                    drawCircle(Snow, 3.8.dp.toPx(), last)
                }
            },
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = Edge), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(format.day(days.first().date), color = Mist, fontSize = 13.sp)
            Text(format.day(days.last().date), color = Mist, fontSize = 13.sp)
        }
    }
}
