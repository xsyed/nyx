package ca.scorptech.nyx

import android.accessibilityservice.AccessibilityService
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsEnabled
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.access.unlockPrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

// Opt in on a Pixel with a screen lock. Only the Android prompt is real, never the grant or ledger.
@RunWith(AndroidJUnit4::class)
internal class PixelUnlockTest : EmulatorSessionHarness() {
    @Test fun systemPromptAppearsWithoutATapAndCancelsSafely() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("systemPrompt") == "true")
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val model = PhoneModel(account, { _, _, _ -> error("Unexpected read") }, { elapsed }, { today })
                val launch = unlockPrompt(activity, model::unlocked)
                activity.setContent {
                    SessionTheme {
                        activity.SessionScreen(model, launchBrowser = { error("Unexpected browser") },
                            launchUnlock = { prompts++; launch() }, openWebsite = { error("Unexpected website") })
                    }
                }
            }
            compose.waitUntil(10_000) {
                val root = automation.rootInActiveWindow
                root?.packageName == "com.android.systemui" &&
                    root.findAccessibilityNodeInfosByText("Unlock Nyx").isNotEmpty()
            }
            assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
            compose.waitUntil(5_000) {
                automation.rootInActiveWindow?.packageName == "ca.scorptech.nyx.staging.emulator"
            }
            visible("Unlock Nyx").assertIsEnabled()
            hidden()
            assertEquals(1, prompts)
        }
    }
}
