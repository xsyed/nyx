package ca.scorptech.nyx.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val planetColors = listOf(
    Ice, Color(0xFF51DFBC), Color(0xFFFFA863), Color(0xFF66BBFF), Color(0xFFFF98BC),
    Color(0xFF90E1FA), Color(0xFFFDD481), Color(0xFFB8DF86), Color(0xFF9996FF),
)

// Keep the same small symbol across screens and renames. No image loads in the scrolling list.
@Composable
internal fun MiniPlanet(id: Long, label: String?, orb: Boolean) {
    val tint = planetColors[(id % planetColors.size).toInt()]
    Box(Modifier.size(if (orb) 36.dp else 24.dp)
        .then(if (label == null) Modifier else Modifier.semantics { contentDescription = label })
        .drawWithCache {
            val center = Offset(size.width / 2, size.height / 2)
            val radius = size.minDimension * if (orb) .255f else .36f
            val light = center - Offset(.55f, .68f) * radius
            val surface = Brush.radialGradient(
                0f to lerp(tint, Snow, .85f), .28f to tint, .75f to lerp(tint, Night, .72f), 1f to Night,
                center = light, radius = radius * 1.88f,
            )
            val halo = Brush.radialGradient(listOf(tint.copy(.32f), Color.Transparent), center, radius * 1.92f)
            val ring = Size(radius * 2.68f, radius * (.56f + (id % 3) * .12f))
            val origin = center - Offset(ring.width, ring.height) / 2f
            val stroke = Stroke(radius * .115f)
            val tilt = -34f + (id % 7) * 10f
            onDrawBehind {
                drawCircle(halo)
                rotate(tilt) {
                    drawArc(tint.copy(.65f), 180f, 180f, false, origin, ring, style = stroke)
                    drawCircle(surface, radius)
                    drawCircle(tint.copy(.42f), radius, style = Stroke(radius * .07f))
                    drawArc(lerp(tint, Snow, .42f), 0f, 180f, false, origin, ring, style = stroke)
                }
            }
        })
}
