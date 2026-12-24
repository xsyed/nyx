package ca.scorptech.nyx

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherIconTest {
    @Test
    fun violetVeilHasASeparateThemedSilhouette() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val icon = context.applicationInfo.loadIcon(context.packageManager) as AdaptiveIconDrawable
        val foreground = icon.foreground.render()
        val themed = requireNotNull(icon.monochrome).render()

        // Sample inside the globe, the moon and the open sky on the 108-unit artwork.
        val violet = foreground.getPixel(54, 54)
        assertTrue(Color.blue(violet) > Color.red(violet) && Color.red(violet) > Color.green(violet))
        for (layer in listOf(foreground, themed)) {
            assertTrue(Color.alpha(layer.getPixel(41, 30)) > 240)
            assertTrue(Color.alpha(layer.getPixel(54, 30)) < 15)
        }
        // The themed ring needs transparent space between it and the planet.
        assertTrue(Color.alpha(foreground.getPixel(56, 57)) > 240)
        assertTrue(Color.alpha(themed.getPixel(56, 57)) < 15)
        assertTrue(Color.alpha(themed.getPixel(58, 60)) > 240)
    }

    private fun Drawable.render(): Bitmap =
        Bitmap.createBitmap(108, 108, Bitmap.Config.ARGB_8888).also {
            setBounds(0, 0, it.width, it.height)
            draw(Canvas(it))
        }
}
