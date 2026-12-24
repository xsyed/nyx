package ca.scorptech.nyx

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.feature.insights.PlanetTextures
import ca.scorptech.nyx.feature.insights.studies
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlanetTexturesTest {
    @Test
    fun ringArtworkSurvivesRenderingAndOnlyThreeTexturesStayCached() = runBlocking {
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        val housing = studies.single { it.name == "Housing" }
        val travel = studies.single { it.name == "Travel" }
        val saturn = PlanetTextures.load(resources, housing)
        val jade = PlanetTextures.load(resources, travel)

        // Sample both halves outside the disc and a clear gap in the outer band.
        // Coordinates follow each study's tilt in the 1024-unit reference frame.
        fun checkRing(
            name: String, bitmap: Bitmap, front: Pair<Int, Int>, rear: Pair<Int, Int>, gap: Pair<Int, Int>,
        ) {
            fun alpha(point: Pair<Int, Int>) = Color.alpha(bitmap.getPixel(point.first, point.second))
            assertEquals(1024, bitmap.width)
            assertEquals(1024, bitmap.height)
            assertEquals(255, Color.alpha(bitmap.getPixel(512, 512)))
            assertTrue("$name front ring", alpha(front) > 0)
            assertTrue("$name rear ring", alpha(rear) > 0)
            assertEquals("$name ring gap", 0, alpha(gap))
        }
        checkRing("Housing", saturn.asAndroidBitmap(), 843 to 419, 827 to 376, 901 to 403)
        checkRing("Travel", jade.asAndroidBitmap(), 842 to 588, 851 to 523, 900 to 601)

        val food = PlanetTextures.load(resources, studies.single { it.name == "Food" })
        assertEquals(550, food.width)
        assertSame(saturn, PlanetTextures.load(resources, housing))
        PlanetTextures.load(resources, studies.single { it.name == "Transport" })
        assertNull(PlanetTextures.peek(travel))
        assertSame(saturn, PlanetTextures.peek(housing))
    }
}
