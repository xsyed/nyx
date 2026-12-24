package ca.scorptech.nyx.feature.balance

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*

@Composable
internal fun BalanceAmount(amount: FormattedMoney, description: String, roll: Boolean) {
    val text = amount.text
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val old = remember(text) { layout.takeIf { roll } }
    val duration = 305 + 15 * text.length
    val elapsed = remember(text) { Animatable(if (old == null) duration.toFloat() else 0f) }
    LaunchedEffect(text) {
        if (old != null) elapsed.animateTo(duration.toFloat(), tween(duration, easing = LinearEasing))
    }
    BasicText(
        buildAnnotatedString {
            append(text)
            amount.fraction?.let { range ->
                addStyle(
                    SpanStyle(fontSize = .62.em, color = Color(0xFFDDDAF1), letterSpacing = (-.038).em),
                    range.first, range.last + 1,
                )
            }
        },
        Modifier.padding(horizontal = 48.dp).clearAndSetSemantics {
            contentDescription = description
            if (roll) liveRegion = LiveRegionMode.Polite
        }.drawWithContent {
            val next = layout
            val time = elapsed.value
            if (old == null || next == null || time >= duration || next.layoutInput.text.text != text) {
                drawContent()
                return@drawWithContent
            }
            val before = old.layoutInput.text.text
            val fade = old.size != next.size || before.length != text.length ||
                text.indices.any { text[it] != before[it] && (!text[it].isDigit() || !before[it].isDigit()) }
            if (fade) {
                val offset = Offset((size.width - old.size.width) / 2, (size.height - old.size.height) / 2)
                drawText(old, topLeft = offset, alpha = (1 - time / 230f).coerceAtLeast(0f))
                drawText(next, alpha = (time / 305f).coerceAtMost(1f))
                return@drawWithContent
            }
            var stagger = 0
            text.indices.forEach { i ->
                val box = next.getBoundingBox(i)
                clipRect(left = box.left, right = box.right) {
                    if (before[i] == text[i]) {
                        drawText(next)
                    } else {
                        val local = time - 15f * stagger++
                        val exit = (local / 230f).coerceIn(0f, 1f)
                        val enter = (local / 305f).coerceIn(0f, 1f)
                        drawText(old, topLeft = Offset(0f, -size.height * exit), alpha = 1 - exit)
                        drawText(next, topLeft = Offset(0f, size.height * (1 - enter)), alpha = enter)
                    }
                }
            }
        },
        onTextLayout = { layout = it },
        style = TextStyle(color = Snow, fontFamily = Figures, letterSpacing = (-.05).em, fontFeatureSettings = "tnum"),
        autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 54.sp),
        maxLines = 1,
    )
}
