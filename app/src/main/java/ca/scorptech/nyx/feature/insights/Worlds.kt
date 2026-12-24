package ca.scorptech.nyx.feature.insights

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import ca.scorptech.nyx.R
import ca.scorptech.nyx.designsystem.Night
import ca.scorptech.nyx.designsystem.SkyMotion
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
internal fun Scene(
    world: World, period: String, direction: Int, modifier: Modifier,
    previous: World? = null, next: World? = null, ambient: Boolean = true,
) {
    // The month state keeps its direction after a read. Entering Insights or
    // closing a detail should not replay an earlier month change.
    var shownPeriod by remember { mutableStateOf(period) }
    val travel = remember(period) { Animatable(if (shownPeriod == period) 0f else direction.toFloat()) }
    val satellite = remember(period) { Animatable(travel.value) }
    SideEffect { shownPeriod = period }
    LaunchedEffect(period) { if (travel.value != 0f) travel.animateTo(0f, tween(620)) }
    LaunchedEffect(period) { if (satellite.value != 0f) satellite.animateTo(0f, tween(780)) }
    val sky = remember { SkyMotion() }
    Box(modifier.clipToBounds().then(sky.trackVisibility)) {
        AnimatedContent(
            world, Modifier.fillMaxSize(),
            transitionSpec = {
                (fadeIn(tween(480)) togetherWith fadeOut(tween(330))).using(null)
            }, label = "Category",
        ) { target ->
            // The scene never changes size. Move the artwork on its layer,
            // without scheduling layout for each frame of a category slide.
            val slide = transition.animateFloat(
                transitionSpec = { tween(if (targetState == EnterExitState.Visible) 480 else 330) },
                label = "Planet slide",
            ) { phase ->
                when (phase) {
                    EnterExitState.PreEnter -> 1f
                    EnterExitState.Visible -> 0f
                    EnterExitState.PostExit -> -1f
                }
            }
            Sphere(target, target == world, previous?.study, next?.study, Modifier.graphicsLayer {
                translationX = size.width * (travel.value * .38f + slide.value / 3f)
            })
        }
        Orbit(world.study.tint, if (ambient) sky else null, satellite)
    }
}

@Composable
private fun Orbit(tint: Color, sky: SkyMotion?, satellite: Animatable<Float, AnimationVector1D>) {
    val clock = sky?.phase(34_000)
    Satellite(tint, clock, satellite)
    if (clock != null) Stars(clock)
}

// Keep the layer only as large as its artwork. The clock is read in the layer
// callback, so drifting across the sky needs no new layout, paths or shaders.
private fun Modifier.inSky(
    dimensions: Density.(Int) -> IntSize,
    position: GraphicsLayerScope.(Int, Int) -> Unit,
) = fillMaxSize().layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val size = dimensions(width)
    val art = measurable.measure(Constraints.fixed(size.width, size.height))
    layout(width, height) {
        art.placeWithLayer(0, 0) { position(width, height) }
    }
}

@Composable
private fun Satellite(tint: Color, clock: State<Float>?, travel: Animatable<Float, AnimationVector1D>) {
    Box(Modifier.inSky({ width ->
        val side = (width * .102f).roundToInt().coerceAtLeast(1)
        IntSize(side, side)
    }) { width, height ->
        val angle = (clock?.value ?: 0f) / 34_000f * (2 * PI).toFloat()
        translationX = width * (.463f + .045f * sin(angle) + travel.value * .55f) - size.width / 2
        translationY = height * (.15f + .018f * (1 - cos(angle))) - size.height / 2
    }.drawWithCache {
        val r = size.width / 6
        val center = size.center
        val glow = Brush.radialGradient(listOf(tint.copy(.34f), Color.Transparent), center, r * 3)
        val moon = Brush.radialGradient(listOf(Night, Night, tint), center + Offset(r, r) * .32f, r * 1.5f)
        onDrawBehind {
            drawCircle(glow, r * 3)
            drawCircle(moon, r)
        }
    })
}

private data class Twinkle(val x: Float, val y: Float, val peak: Float)
private val stars = listOf(
    Twinkle(.31f, .06f, 1800f), Twinkle(.12f, .84f, 5900f),
    Twinkle(.36f, .19f, 9800f), Twinkle(.07f, .11f, 15300f),
)

@Composable
private fun Stars(clock: State<Float>) {
    // Twinkles never overlap, so one sprite can serve the whole cycle.
    Box(Modifier.inSky({ IntSize(4.dp.roundToPx(), 4.dp.roundToPx()) }) { width, height ->
        val time = clock.value % 17_000f
        val star = stars.firstOrNull { abs(time - it.peak) < 950f }
        if (star == null) {
            alpha = 0f
        } else {
            alpha = 1f - abs(time - star.peak) / 950f
            translationX = width * star.x - size.width / 2
            translationY = height * star.y - size.height / 2
        }
    }.drawBehind {
        drawCircle(Color.White.copy(.12f))
        drawCircle(Color.White.copy(.72f), .8.dp.toPx())
    })
    // Anchor the trail at its bright end, above the category label.
    Box(Modifier.inSky({ IntSize(37.36.dp.roundToPx(), 2.dp.roundToPx()) }) { width, height ->
        val progress = (clock.value % 17_000f - 12_000f) / 850f
        if (progress !in 0f..1f) {
            alpha = 0f
        } else {
            alpha = sin(PI.toFloat() * progress).coerceAtLeast(0f)
            scaleX = alpha
            rotationZ = 15.52f
            transformOrigin = TransformOrigin(1f, .5f)
            translationX = width * (.04f + .36f * progress) - size.width
            translationY = height * (.03f + .1f * progress) - size.height / 2
        }
    }.drawWithCache {
        val trail = Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(.8f)))
        onDrawBehind {
            drawLine(trail, Offset(0f, center.y), Offset(size.width, center.y), 1.dp.toPx(), StrokeCap.Round)
        }
    })
}

@Composable
private fun Sphere(world: World, active: Boolean, previous: Study?, next: Study?, modifier: Modifier) {
    val study = world.study
    val resources = LocalResources.current
    var texture by remember(study.image) { mutableStateOf<ImageBitmap?>(PlanetTextures.peek(study)) }
    if (active) {
        LaunchedEffect(study, previous, next) {
            texture = PlanetTextures.load(resources, study)
            if (previous != null) PlanetTextures.load(resources, previous)
            if (next != null) PlanetTextures.load(resources, next)
        }
    }
    Box(modifier.fillMaxSize().testTag("sphere-${study.name}").drawWithCache {
        val image = texture
        val unit = size.width * 2.07f / 1024f
        val pivot = Offset(size.width * .94f, size.height * .62f)
        val radius = 273 * unit
        val light = pivot - Offset(.72f, .72f) * radius
        val halo = Brush.radialGradient(listOf(study.tint.copy(.86f), Color.Transparent), light, radius * .72f)
        val edge = if (image == null || study.opening == 0f) rim(study.tint, pivot, radius) else null
        // Match the new world's light and silhouette even on a cold decode.
        val preview = if (image == null) Brush.radialGradient(
            0f to Color.White, .19f to study.tint, .78f to Night,
            center = light, radius = radius * 1.75f,
        ) else null
        val fade = Brush.verticalGradient(
            0f to Night, .08f to Color.Transparent, .8f to Color.Transparent, 1f to Night,
        )
        val shade = Brush.horizontalGradient(
            0f to Night, .23f to Night.copy(.91f), .45f to Night.copy(.28f), .7f to Color.Transparent,
        )
        val side = ((image?.width ?: 550) * unit).roundToInt()
        val origin = IntOffset((pivot.x - side / 2f).roundToInt(), (pivot.y - side / 2f).roundToInt())
        onDrawBehind {
            drawRect(halo)
            rotate(-13f + world.variation, pivot) {
                if (preview != null) drawCircle(preview, radius, pivot)
                if (image != null) drawImage(image, dstOffset = origin, dstSize = IntSize(side, side))
                if (edge != null) drawCircle(edge, radius * 1.1f, pivot)
            }
            drawRect(shade)
            drawRect(fade)
        }
    })
}
