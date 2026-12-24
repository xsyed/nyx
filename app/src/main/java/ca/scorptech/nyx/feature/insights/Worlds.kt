package ca.scorptech.nyx.feature.insights

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import ca.scorptech.nyx.R
import ca.scorptech.nyx.designsystem.Night
import kotlin.math.*

internal data class Study(
    val name: String, val image: Int, val tint: Color, val tilt: Float = 0f, val opening: Float = 0f,
)

// Sphere textures include the day/night shadow from Flyby's drawWorld material studies.
internal val studies = listOf(
    Study("Housing", R.drawable.world_saturn, Color(0xFFB397FF), -19.37f, .25f),
    Study("Travel", R.drawable.world_jade, Color(0xFF49DFAE), 7.45f, .36f),
    Study("Food", R.drawable.world_cyclone, Color(0xFFFFA863)),
    Study("Transport", R.drawable.world_jet, Color(0xFF4A94FF)),
    Study("Other", R.drawable.world_crater, Color(0xFFBDD2ED)),
    Study("Gifts", R.drawable.world_coral, Color(0xFFEF836D), -3.44f, .17f),
    Study("Health", R.drawable.world_boreal, Color(0xFF5CBDAA)),
    Study("Concerts", R.drawable.world_honey, Color(0xFFFFC14E), 20.05f, .11f),
    Study("Clothes", R.drawable.world_cap, Color(0xFF80EBE4), 59.01f, .56f),
    Study("Childcare", R.drawable.world_cloud, Color(0xFFA09AF7)),
    Study("Insurance", R.drawable.world_fault, Color(0xFF93B3C5)),
    Study("Pets", R.drawable.world_desert, Color(0xFFEDAA74)),
    Study("Books", R.drawable.world_haze, Color(0xFF758DFF)),
    Study("Fitness", R.drawable.world_vortex, Color(0xFF70C484)),
    Study("Phone", R.drawable.world_electric, Color(0xFF349DE8)),
    Study("Education", R.drawable.world_strata, Color(0xFF8C85DD), 38.39f, .29f),
    Study("Coffee", R.drawable.world_ridge, Color(0xFFBC875F)),
    Study("Personal care", R.drawable.world_pearl, Color(0xFFEDB099)),
    Study("Subscriptions", R.drawable.world_debris, Color(0xFF8F65DC), -8.02f, .48f),
    Study("Electricity", R.drawable.world_lava, Color(0xFFFF863E)),
    Study("Internet", R.drawable.world_ocean, Color(0xFF7086DE)),
    Study("Hobbies", R.drawable.world_amethyst, Color(0xFFB576F5)),
    Study("Donations", R.drawable.world_glacier, Color(0xFF70BCDE)),
    Study("Dining out", R.drawable.world_copper, Color(0xFFF27C52)),
)

internal data class World(val id: Long, val study: Study, val variation: Float)

@Composable
internal fun Scene(world: World, direction: Int, modifier: Modifier) {
    val travel = remember { Animatable(if (direction == 0) 0f else direction.toFloat()) }
    val satellite = remember { Animatable(travel.value) }
    LaunchedEffect(Unit) { travel.animateTo(0f, tween(620)) }
    LaunchedEffect(Unit) { satellite.animateTo(0f, tween(780)) }
    var visible by remember { mutableStateOf(false) }
    Box(modifier.clipToBounds().onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }) {
        AnimatedContent(
            world, Modifier.fillMaxSize().graphicsLayer { translationX = size.width * travel.value * .38f },
            transitionSpec = {
                (fadeIn(tween(480)) + slideInHorizontally(tween(480)) { it / 3 }) togetherWith
                    (fadeOut(tween(330)) + slideOutHorizontally(tween(330)) { -it / 3 })
            }, label = "Category",
        ) { target -> Sphere(target) }
        val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
        val scale = rememberCoroutineScope().coroutineContext[MotionDurationScale]
        val active = visible && lifecycle == Lifecycle.State.RESUMED && scale?.scaleFactor != 0f
        val clock = if (active) rememberInfiniteTransition(label = "Orbit").animateFloat(
            0f, 34_000f, infiniteRepeatable(tween(34_000, easing = LinearEasing)), label = "Sky time",
        ) else null
        Canvas(Modifier.fillMaxSize()) {
            val time = clock?.value ?: 0f
            if (clock != null) drawSky(time % 17_000f)
            val angle = time / 34_000f * (2 * PI).toFloat()
            val r = size.width * .017f
            val moon = Offset(size.width * (.463f + .045f * sin(angle) + satellite.value * .55f),
                size.height * (.15f + .018f * (1 - cos(angle))))
            drawCircle(Brush.radialGradient(listOf(world.study.tint.copy(.34f), Color.Transparent), moon, r * 3), r * 3, moon)
            drawCircle(Brush.radialGradient(listOf(Night, Night, world.study.tint), moon + Offset(r, r) * .32f, r * 1.5f), r, moon)
        }
    }
}

private fun DrawScope.drawSky(time: Float) {
    fun twinkle(x: Float, y: Float, peak: Float) {
        val brightness = 1f - abs(time - peak) / 950f
        if (brightness <= 0f) return
        val point = Offset(size.width * x, size.height * y)
        drawCircle(Color.White.copy(.12f * brightness), 2.dp.toPx(), point)
        drawCircle(Color.White.copy(.72f * brightness), .8.dp.toPx(), point)
    }
    twinkle(.31f, .06f, 1800f)
    twinkle(.12f, .84f, 5900f)
    twinkle(.36f, .19f, 9800f)
    twinkle(.07f, .11f, 15300f)

    // Cross the open sky above the category label.
    val progress = (time - 12_000f) / 850f
    if (progress !in 0f..1f) return
    val brightness = sin(PI.toFloat() * progress).coerceAtLeast(0f)
    val head = Offset(size.width * (.04f + .36f * progress), size.height * (.03f + .1f * progress))
    val tail = head - Offset(36.dp.toPx(), 10.dp.toPx()) * brightness
    if (brightness > 0f) {
        val trail = Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(.8f * brightness)), tail, head)
        drawLine(trail, tail, head, 1.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun Sphere(world: World) {
    val study = world.study
    val image = ImageBitmap.imageResource(study.image)
    Box(Modifier.fillMaxSize().testTag("sphere-${study.name}").drawWithCache {
        val unit = size.width * 2.07f / 1024f
        val pivot = Offset(size.width * .94f, size.height * .62f)
        val radius = 273 * unit
        val light = pivot - Offset(.72f, .72f) * radius
        val halo = Brush.radialGradient(listOf(study.tint.copy(.86f), Color.Transparent), light, radius * .72f)
        val edge = Brush.radialGradient(
            .89f to Color.Transparent, .91f to study.tint.copy(.24f), 1f to Color.Transparent,
            center = pivot, radius = radius * 1.1f,
        )
        val fade = Brush.verticalGradient(
            0f to Night, .08f to Color.Transparent, .8f to Color.Transparent, 1f to Night,
        )
        val shade = Brush.horizontalGradient(
            0f to Night, .23f to Night.copy(.91f), .45f to Night.copy(.28f), .7f to Color.Transparent,
        )
        val side = (550 * unit).roundToInt()
        val origin = IntOffset((pivot.x - side / 2f).roundToInt(), (pivot.y - side / 2f).roundToInt())
        val jade = study.image == R.drawable.world_jade
        val ringColor = lerp(study.tint, Color.White, .28f)
        val stroke = Stroke(1.14f * unit)
        fun DrawScope.rings(front: Boolean) {
            if (study.opening == 0f) return
            rotate(study.tilt, pivot) {
                for (i in 0..161) {
                    if (i in 95..104 || i in 139..141 || (jade && i in 53..76)) continue
                    val a = (if (jade) 303 + i * 1.08f else 318f + i) * unit
                    val b = a * study.opening
                    val opacity = when {
                        i < 25 -> i / 60f
                        i < 90 -> .73f
                        else -> .35f
                    } * (.62f + .19f * sin(i * .68f)) * (if (front) 1f else .48f)
                    drawArc(ringColor.copy(opacity), if (front) 0f else 180f, 180f, false,
                        pivot - Offset(a, b), Size(a * 2, b * 2), style = stroke)
                }
            }
        }
        onDrawBehind {
            drawRect(halo)
            rotate(-13f + world.variation, pivot) {
                rings(false)
                drawImage(image, dstOffset = origin, dstSize = IntSize(side, side))
                drawCircle(edge, radius * 1.1f, pivot)
                rings(true)
            }
            drawRect(shade)
            drawRect(fade)
        }
    })
}
