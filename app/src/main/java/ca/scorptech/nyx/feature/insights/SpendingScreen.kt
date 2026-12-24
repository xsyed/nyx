package ca.scorptech.nyx.feature.insights

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.*
import kotlin.math.atan2

@Composable
internal fun ReturnTo(origin: String, back: () -> Unit, tag: String = "spendingBack") {
    Row(
        Modifier.padding(top = 8.dp).heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClickLabel = "Back to $origin", onClick = back)
            .testTag(tag).padding(end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.ChevronLeft, null, Modifier.size(18.dp), tint = Ice)
        Text(origin, Modifier.padding(start = 8.dp), color = Ice)
    }
}

@Composable
internal fun SpendingSplit(
    spending: Spending, format: DisplayFormat, period: @Composable () -> Unit, state: InsightsState,
) {
    val rows = remember(spending) {
        spending.buckets.filter { spending.total > 0 && it.amount > 0 }.sortedWith(spendingRank)
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("spendingList"),
        contentPadding = PaddingValues(horizontal = Edge, vertical = 6.dp),
    ) {
        item { ReturnTo("Insights", state::back) }
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (rows.isEmpty()) {
                    Text("No spending", Modifier.padding(vertical = 32.dp), fontSize = 26.sp)
                } else {
                    Donut(rows, spending.total, format, state)
                }
            }
        }
        item { period() }
        items(rows, key = { it.key }) { row ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 58.dp)
                    .clickable(role = Role.Button, onClickLabel = "View entries") { state.detail = row.key },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.clearAndSetSemantics { }) { InsightIcon(row.label, row.category?.id) }
                Text(row.label, Modifier.weight(1f).padding(horizontal = 12.dp))
                Text(format.money(row.amount), fontWeight = FontWeight.Medium)
                Icon(Icons.Outlined.ChevronRight, null, Modifier.padding(start = 12.dp).size(16.dp), tint = Mist)
            }
        }
    }
}

private data class Segment(val key: Long, val start: Float, val sweep: Float, val tint: Color)

@Composable
private fun Donut(rows: List<Bucket>, total: Long, format: DisplayFormat, state: InsightsState) {
    val arcs = remember(rows, total, state) {
        var start = 0f
        rows.map { row ->
            val sweep = (360.0 * row.amount / total).toFloat()
            Segment(row.key, start, sweep, state.world(row.key).study.tint).also { start += sweep }
        }
    }
    // The ranked buttons below expose every segment, including the smallest ones, to TalkBack.
    Box(Modifier.widthIn(max = 360.dp).fillMaxWidth(.70f), contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxWidth().aspectRatio(1f).testTag("spendingDonut")
                .pointerInput(arcs) {
                    detectTapGestures { point ->
                        val delta = point - Offset(size.width / 2f, size.height / 2f)
                        val radius = size.width / 2f
                        if (delta.getDistance() !in radius * .735f..radius) return@detectTapGestures
                        val angle = (atan2(delta.y, delta.x) * 180f / kotlin.math.PI + 450) % 360
                        arcs.lastOrNull { angle >= it.start }?.let { state.detail = it.key }
                    }
                },
        ) {
            val radius = size.minDimension / 2
            val stroke = radius * .265f
            val inset = Offset(stroke / 2, stroke / 2)
            val bounds = Size(size.width - stroke, size.height - stroke)
            for (arc in arcs) {
                val gap = if (arcs.size == 1) 0f else minOf(1.8f, arc.sweep * .25f)
                val glass = Brush.radialGradient(
                    .735f to Snow, .76f to arc.tint, .97f to arc.tint, 1f to Snow, radius = radius,
                )
                fun layer(brush: Brush) {
                    drawArc(brush, arc.start - 90 + gap / 2, arc.sweep - gap, false,
                        inset, bounds, style = Stroke(stroke))
                }
                layer(glass)
                layer(Brush.radialGradient(
                    .74f to Color.Transparent, .78f to Night.copy(.24f), .89f to Snow.copy(.52f),
                    .96f to Color.Transparent, .99f to Snow.copy(.7f), radius = radius,
                ))
            }
        }
        Column(Modifier.fillMaxWidth(.68f).semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Spent", color = Mist, fontSize = 14.sp)
            Text(format.money(total), fontFamily = Figures, fontSize = 35.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun SpendingDetail(
    month: Month, key: Long, fromSplit: Boolean, format: DisplayFormat,
    period: @Composable () -> Unit, back: () -> Unit, open: ((Long) -> Unit)?,
) {
    val bucket = remember(month.spending, key) {
        month.spending.options().find { it.key == key } ?: if (key == 0L) Bucket(null, 0) else null
    }
    // A preview can predate a category added on the website. Keep the origin until a fresh read.
    if (bucket == null) {
        Column(Modifier.fillMaxSize().padding(horizontal = Edge)) {
            ReturnTo(if (fromSplit) "Spending" else "Insights", back)
            period()
            Text("Category unavailable", color = Mist)
        }
        return
    }
    val entries = remember(month, key) { month.spendingEntries(key) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Edge, vertical = 6.dp)) {
        item { ReturnTo(if (fromSplit) "Spending" else "Insights", back) }
        item {
            Row(Modifier.fillMaxWidth().padding(top = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clearAndSetSemantics { }) { InsightIcon(bucket.label, bucket.category?.id) }
                Text(bucket.label, Modifier.weight(1f).padding(horizontal = 9.dp),
                    fontWeight = FontWeight.Medium, fontSize = 16.sp)
                month.spending.share(bucket.amount)?.let { Text("$it of spending", color = Mist, fontSize = 14.sp) }
            }
            Text(format.money(bucket.amount), Modifier.padding(top = 6.dp, bottom = 24.dp),
                fontFamily = Figures, fontSize = 42.sp, letterSpacing = (-1.5).sp)
        }
        item { period() }
        if (entries.isEmpty()) item { Text("No spending", Modifier.padding(vertical = 24.dp), color = Mist) }
        items(entries, key = { it.id }) { entry ->
            EntryRow(entry, format, month.period, recent = true, onOpen = open)
        }
    }
}
