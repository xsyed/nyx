package ca.scorptech.nyx.feature.insights

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import ca.scorptech.nyx.R
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Bundled nodpi art only. Three ringed worlds occupy at most 12 MiB in the cache. */
internal object PlanetTextures {
    private val cache = LruCache<Int, ImageBitmap>(3)
    private val renderer = Dispatchers.Default.limitedParallelism(1)

    fun peek(study: Study) = cache.get(study.image)

    // Serialize generation so a tap on an in-flight neighbor reuses its work.
    suspend fun load(resources: Resources, study: Study): ImageBitmap = peek(study) ?: withContext(renderer) {
        peek(study) ?: run {
            val sphere = BitmapFactory.decodeResource(resources, study.image).asImageBitmap()
            val texture = if (study.opening == 0f) sphere else renderRings(study, sphere)
            texture.prepareToDraw()
            cache.put(study.image, texture)
            texture
        }
    }
}

internal fun rim(tint: Color, pivot: Offset, radius: Float) = Brush.radialGradient(
    .89f to Color.Transparent, .91f to tint.copy(.24f), 1f to Color.Transparent,
    center = pivot, radius = radius * 1.1f,
)

// Composite the two halves in Flyby's 1024-unit space once, keeping the original
// fine gaps and opacity. The whole texture rotates with the category variation.
private fun renderRings(study: Study, sphere: ImageBitmap): ImageBitmap {
    val texture = ImageBitmap(1024, 1024)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(texture), Size(1024f, 1024f)) {
        val jade = study.image == R.drawable.world_jade
        val ringColor = lerp(study.tint, Color.White, .28f)
        val stroke = Stroke(1.14f)
        fun DrawScope.rings(front: Boolean) {
            rotate(study.tilt) {
                for (i in 0..161) {
                    if (i in 95..104 || i in 139..141 || (jade && i in 53..76)) continue
                    val a = if (jade) 303 + i * 1.08f else 318f + i
                    val b = a * study.opening
                    val opacity = when {
                        i < 25 -> i / 60f
                        i < 90 -> .73f
                        else -> .35f
                    } * (.62f + .19f * sin(i * .68f)) * (if (front) 1f else .48f)
                    drawArc(ringColor.copy(opacity), if (front) 0f else 180f, 180f, false,
                        center - Offset(a, b), Size(a * 2, b * 2), style = stroke)
                }
            }
        }
        rings(false)
        drawImage(sphere, center - Offset(sphere.width / 2f, sphere.height / 2f))
        drawCircle(rim(study.tint, center, 273f), 273f * 1.1f)
        rings(true)
    }
    return texture
}
