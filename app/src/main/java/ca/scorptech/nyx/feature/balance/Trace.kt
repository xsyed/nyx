package ca.scorptech.nyx.feature.balance

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.Day
import ca.scorptech.nyx.month.Month
import kotlin.math.abs
import kotlin.math.roundToInt

private val inset = 13.dp

// Straight segments stay within each pair of actual closing values.
internal fun tracePoints(days: List<Day>, width: Float, height: Float, pad: Float): List<Offset> {
    if (days.isEmpty()) return emptyList()
    val low = days.minOf { it.closing }
    val span = days.maxOf { it.closing }.toDouble() - low
    return days.mapIndexed { i, day ->
        val x = if (days.size == 1) width / 2 else pad + (width - 2 * pad) * i / days.lastIndex
        val ratio = if (span == 0.0) .5f else ((day.closing.toDouble() - low) / span).toFloat()
        Offset(x, pad + (height - 2 * pad) * (1 - ratio))
    }
}

@Composable
internal fun Trace(month: Month, format: DisplayFormat, selected: Int?, select: (Int?) -> Unit) {
    val days = month.summary.daily
    if (days.isEmpty()) return
    val day = selected?.let { days[it] }
    val notes = remember(day, month.entries, format) {
        day?.adjustedEntryIds.orEmpty().distinct().mapNotNull { id ->
            val entry = month.entries.firstOrNull { it.id == id } ?: return@mapNotNull null
            val sign = when (entry.direction) {
                "income" -> "+"
                "expense" -> "−"
                else -> return@mapNotNull null
            }
            "Includes $sign${format.money(entry.amount)} from ${format.day(entry.date)}"
        }
    }
    val current by rememberUpdatedState(selected)
    var revealed by rememberSaveable { mutableStateOf(false) }
    val reveal = remember { Animatable(if (revealed) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!revealed) {
            revealed = true
            reveal.animateTo(1f, tween(280))
        }
    }
    val sky = remember { SkyMotion() }
    val artwork = remember(days) {
        Modifier.traceArtwork(days, { current }, { reveal.value })
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(188.dp).then(sky.trackVisibility)) {
            if (selected == null) TraceStars(sky)
            Spacer(
                Modifier.matchParentSize().testTag("balanceTrace").semantics {
                    contentDescription = "Daily balances, ${format.month(month.period)}"
                    stateDescription = if (day == null) "Monthly balance" else
                        (listOf(format.day(day.date), format.money(day.closing, true)) + notes).joinToString(", ")
                    onClick(if (selected == null) "Inspect last day" else "Unpin") {
                        select(if (selected == null) days.lastIndex else null)
                        true
                    }
                    customActions = buildList {
                        if (selected == null || selected > 0) add(CustomAccessibilityAction("Previous day") {
                            select(selected?.minus(1) ?: days.lastIndex)
                            true
                        })
                        if (selected == null || selected < days.lastIndex) add(CustomAccessibilityAction("Next day") {
                            select(selected?.plus(1) ?: 0)
                            true
                        })
                    }
                }.pointerInput(days) {
                    val pad = inset.toPx()
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        var dragging = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (change.isConsumed || event.changes.size > 1) break
                                val delta = change.position - down.position
                                if (!dragging && delta.getDistance() > viewConfiguration.touchSlop) {
                                    if (abs(delta.y) > abs(delta.x)) break
                                    dragging = true
                                }
                                val fraction = ((change.position.x - pad) / (size.width - 2 * pad)).coerceIn(0f, 1f)
                                val index = (fraction * days.lastIndex).roundToInt()
                                if (!change.pressed) {
                                    change.consume()
                                    if (!dragging) select(index.takeUnless { it == current })
                                    break
                                }
                                if (dragging) {
                                    change.consume()
                                    select(index)
                                }
                            }
                        } finally {
                            if (dragging) select(null)
                        }
                    }
                }.then(artwork),
            )
        }
        if (day == null && days.size > 1) {
            Row(Modifier.fillMaxWidth().padding(horizontal = Edge), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(format.day(days.first().date), color = Subtle, fontSize = 12.sp)
                Text(format.day(days.last().date), color = Subtle, fontSize = 12.sp)
            }
        } else {
            Text(format.day((day ?: days.first()).date), color = Ice, fontSize = 13.sp)
            notes.forEach { Text(it, Modifier.padding(horizontal = Edge), color = Snow, fontSize = 14.sp) }
        }
    }
}

private fun Modifier.traceArtwork(
    days: List<Day>,
    selected: () -> Int?,
    reveal: () -> Float,
) = drawWithCache {
    val points = tracePoints(days, size.width, size.height, inset.toPx())
    val line = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    val area = Path().apply {
        addPath(line)
        lineTo(points.last().x, size.height)
        lineTo(points.first().x, size.height)
        close()
    }
    val wash = Brush.verticalGradient(
        0f to Ice.copy(.38f), .5f to Ice.copy(.05f), 1f to Color.Transparent,
    )
    val glow = Brush.radialGradient(listOf(Ice.copy(.8f), Color.Transparent), Offset.Zero, 16.dp.toPx())
    val strokes = (12 downTo 1).map { i ->
        Ice.copy(.022f + .11f / i) to Stroke(i * 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
    } + listOf(
        Ice to Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        Snow.copy(.73f) to Stroke(.85.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    onDrawBehind {
        val index = selected()
        val marker = points[index ?: points.lastIndex]
        clipRect(right = size.width * if (index == null) reveal() else 1f) {
            if (points.size > 1) {
                drawPath(area, wash)
                strokes.forEach { (color, stroke) -> drawPath(line, color, style = stroke) }
            }
            if (index != null) drawLine(Ice.copy(.45f), Offset(marker.x, 0f), Offset(marker.x, size.height))
            translate(marker.x, marker.y) {
                drawCircle(glow, 16.dp.toPx(), Offset.Zero)
                drawCircle(Ice, 6.dp.toPx(), Offset.Zero)
                drawCircle(Snow, 3.8.dp.toPx(), Offset.Zero)
            }
        }
    }
}

// Keep visibility changes and animation invalidations out of the graph itself.
@Composable
private fun TraceStars(sky: SkyMotion) {
    val ambient = sky.phase(17_000) ?: return
    Spacer(Modifier.fillMaxWidth().height(6.dp).graphicsLayer().drawBehind { drawStars(ambient.value) })
}

private fun DrawScope.drawStars(time: Float) {
    // Reserve the outer margin above the highest possible closing point.
    val y = 3.dp.toPx()
    for (i in 1..3) {
        val alpha = (1f - abs(time - i * 4200f) / 950f).coerceAtLeast(0f)
        if (alpha > 0f) drawCircle(Snow.copy(.55f * alpha), 1.dp.toPx(), Offset(size.width * i / 5, y))
    }
    val phase = (time - 15000f) / 850f
    if (phase in 0f..1f) {
        val head = Offset(size.width * (.12f + .55f * phase), y)
        drawLine(Ice.copy(.45f * (1 - phase)), head - Offset(28.dp.toPx() * phase, 0f), head, 1.dp.toPx())
    }
}
