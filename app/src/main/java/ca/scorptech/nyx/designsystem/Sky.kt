package ca.scorptech.nyx.designsystem

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import kotlin.random.Random

/** Drop the infinite transition entirely when a scene is clipped or the app is paused. */
internal class SkyMotion {
    private var visible by mutableStateOf(false)
    val trackVisibility = Modifier.onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }

    @Composable
    fun phase(durationMillis: Int): State<Float>? {
        val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
        if (!visible || lifecycle != Lifecycle.State.RESUMED || scale?.scaleFactor == 0f) return null
        return rememberInfiniteTransition(label = "Sky").animateFloat(
            0f, durationMillis.toFloat(),
            infiniteRepeatable(tween(durationMillis, easing = LinearEasing)), label = "Sky time",
        )
    }
}

internal fun Modifier.starField() = drawWithCache {
    val random = Random(517)
    val points = List(94) { Offset(random.nextFloat() * size.width, random.nextFloat() * size.height * .82f) }
    val distant = Brush.radialGradient(
        listOf(Color(0x291D164C), Color.Transparent), Offset(size.width * .76f, size.height * .2f), size.width * .59f,
    )
    val nebula = Brush.radialGradient(
        listOf(Color(0x362E1D52), Color.Transparent), Offset(size.width * .15f, size.height * .35f), size.width * .38f,
    )
    val dockGlow = Brush.radialGradient(
        listOf(Color(0x60473489), Color.Transparent), Offset(size.width * .84f, size.height), size.width * .45f,
    )
    val glint = Brush.radialGradient(listOf(Ice.copy(.18f), Color.Transparent), Offset.Zero, 5.dp.toPx())
    onDrawBehind {
        drawRect(distant)
        drawRect(nebula)
        drawRect(dockGlow)
        points.forEachIndexed { i, point ->
            val bright = i % 11 == 0
            if (bright) translate(point.x, point.y) { drawCircle(glint, 5.dp.toPx(), Offset.Zero) }
            drawCircle(Snow.copy(if (bright) .53f else .19f), if (bright) .97.dp.toPx() else .48.dp.toPx(), point)
        }
    }
}

/** Clipped, deterministic orbit artwork. Cache the texture and ring geometry across recompositions. */
@Composable
internal fun Planet(modifier: Modifier, closeUp: Boolean) {
    Box(modifier.drawWithCache {
        val w = size.width
        val radius = w * if (closeUp) .548f else .133f
        val center = Offset(w * if (closeUp) .94f else .61f, size.height * if (closeUp) .62f else .49f)
        val light = center - Offset(radius * .64f, radius * .76f)
        val halo = Brush.radialGradient(
            listOf(Color(0xE3BFA0FF), Color(0x5B8063DE), Color.Transparent), light, radius * .69f,
        )
        val topFade = Brush.verticalGradient(
            listOf(Night, Color.Transparent), endY = size.height * .1f,
        )
        val sphere = Path().apply { addOval(Rect(center, radius)) }
        val glow = Brush.linearGradient(
            0f to Color(0xFFFFFAFE), .065f to Color(0xFFC6B0FA), .23f to Color(0xFF7963B9),
            .51f to Color(0xFF292143), .68f to Color(0xFF090817), .92f to Color(0xFF0F0C21),
            1f to Color(0xFF292342), start = light,
            end = center + (center - light) * (if (closeUp) .47f else 1f),
        )
        val rim = Brush.radialGradient(
            0f to Color.Transparent, .91f to Color.Transparent, .99f to Ice.copy(.12f), 1f to Snow.copy(.3f),
            center = center, radius = radius,
        )
        val noise = Random(124)
        val bands = List(220) {
            val y = center.y + (noise.nextFloat() * 2 - 1) * radius
            val bend = (center.y - y) * .31f
            Path().apply {
                moveTo(center.x - radius * 1.2f, y)
                quadraticTo(center.x, y + bend, center.x + radius * 1.2f, y)
            } to Stroke(width = radius * (.002f + noise.nextFloat() * .023f))
        }
        val rings = List(42) { i ->
            val axis = radius * (1.44f + i * .007f)
            val height = axis * .245f
            Rect(center - Offset(axis, height), Size(axis * 2, height * 2))
        }
        val moon = Offset(w * .463f, size.height * .15f)
        val moonSize = w * .017f
        val moonShade = Brush.radialGradient(
            listOf(Color(0xFF100D21), Night, Ice), moon + Offset(moonSize, moonSize) * .35f, moonSize * 1.66f,
        )
        val lowerFade = Brush.verticalGradient(
            listOf(Color.Transparent, Night), size.height * .81f, size.height,
        )
        val leftFade = Brush.horizontalGradient(
            listOf(Night, Color.Transparent), w * .23f, w * .53f,
        )
        fun DrawScope.orbit(front: Boolean) {
            rotate(if (closeUp) -37f else -29f, center) {
                rings.forEachIndexed { index, ring ->
                    if (index in 9..11 || index in 31..34) return@forEachIndexed
                    val shade = if (index < 8) .64f else .12f + (index % 5) * .05f
                    drawArc(
                        Color(0xFFC8B5F7).copy(shade), if (front) 0f else 180f, 180f, false,
                        ring.topLeft, ring.size, style = Stroke(radius * .0085f),
                    )
                }
            }
        }
        onDrawBehind {
            clipRect {
                drawRect(halo)
                drawRect(topFade)
                orbit(false)
                drawCircle(glow, radius, center)
                clipPath(sphere) {
                    rotate(if (closeUp) -38f else -29f, center) {
                        bands.forEachIndexed { i, (path, stroke) ->
                            drawPath(path, if (i % 3 == 0) Ice.copy(.035f) else Night.copy(.032f), style = stroke)
                        }
                    }
                }
                drawCircle(rim, radius, center)
                orbit(true)
                if (closeUp) {
                    drawRect(leftFade)
                    drawRect(lowerFade)
                    drawCircle(moonShade, moonSize, moon)
                }
            }
        }
    })
}
