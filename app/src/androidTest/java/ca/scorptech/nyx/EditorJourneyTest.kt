package ca.scorptech.nyx

import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.SystemClock
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.inspector.WindowInspector
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EditorJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun launch(fixture: String): ActivityScenario<MainActivity> =
        ActivityScenario.launch<MainActivity>(Intent(instrumentation.targetContext, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("fixture", fixture))

    private fun awaitText(value: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(value).assertIsDisplayed()
    }

    private fun keyboard(visible: Boolean) {
        compose.waitUntil(10_000) {
            compose.runOnUiThread {
                WindowInspector.getGlobalWindowViews().any {
                    it.hasWindowFocus() && it.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) == visible
                }
            }
        }
    }

    // IME visibility can change before the sheet finishes moving, even with reduced motion.
    private fun SemanticsNodeInteraction.awaitStableBounds(): SemanticsNodeInteraction {
        var previous = fetchSemanticsNode().boundsInRoot
        var since = SystemClock.uptimeMillis()
        compose.waitUntil(10_000) {
            val bounds = fetchSemanticsNode().boundsInRoot
            val now = SystemClock.uptimeMillis()
            if (bounds != previous || bounds.isEmpty) {
                previous = bounds
                since = now
            }
            now - since >= 150
        }
        return assertIsDisplayed()
    }

    private fun back() {
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    private fun control(label: String) = compose.onNodeWithContentDescription(label)
    private fun action(label: String) = compose.onNode(hasText(label) and hasClickAction())

    private fun assertEditDraft() {
        awaitText("Edit entry")
        // Resuming the activity refreshes the month asynchronously.
        compose.waitUntil(10_000) {
            compose.onAllNodes(hasText("Save changes") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        control("Description").assert(hasText("Market trip"))
        control("Entry account").assert(hasText("No account"))
        action("Save changes").assertIsDisplayed().assertIsEnabled()
    }

    private fun awaitRotation(orientation: Int) {
        compose.waitUntil(10_000) {
            compose.runOnUiThread {
                WindowInspector.getGlobalWindowViews().any {
                    it.hasWindowFocus() && it.resources.configuration.orientation == orientation &&
                        (it.width > it.height) == (orientation == Configuration.ORIENTATION_LANDSCAPE)
                }
            }
        }
        assertEditDraft()
    }

    private fun keepAfterDismissAttempt() {
        awaitText("Discard changes?")
        action("Keep editing").performClick()
        compose.onNodeWithText("Discard changes?").assertDoesNotExist()
        assertEditDraft()
    }

    @Test
    fun openValidateAndProtectDraft() {
        launch("idle").use { scenario ->
            awaitText("Recent")
            control("Add entry").performScrollTo().performClick()
            awaitText("Add entry")
            keyboard(true)
            control("Amount").assertIsFocused().performTextReplacement("1.234")
            compose.onNodeWithText("Save entry").awaitStableBounds().assertIsEnabled()
            back()
            keyboard(false)
            compose.onNodeWithText("Discard changes?").assertDoesNotExist()
            action("Save entry").awaitStableBounds().performClick()
            compose.onNodeWithText("Enter a positive amount", substring = true).assertIsDisplayed()
            awaitText("Enter a description of 1–500 characters.")
            control("Amount").performClick().assertIsFocused().performTextReplacement("50.20")
            keyboard(true)
            control("Description").performScrollTo().awaitStableBounds().performClick()
                .assertIsFocused().performTextReplacement("Weekend wages")
            keyboard(true)
            control("Description").awaitStableBounds().performImeAction()
            keyboard(false)
            // The underlying Balance list can also contain a clickable Income category.
            val incomeDirection = hasText("Income") and isSelectable() and hasClickAction()
            compose.onNode(incomeDirection).performScrollTo().awaitStableBounds().performClick().assertIsSelected()
            control("Category").performScrollTo().performClick()
            awaitText("Category")
            compose.onNodeWithText("Food").assertDoesNotExist()
            action("Salary").performClick()
            control("Category").assert(hasText("Salary"))
            control("Entry account").performScrollTo().performClick()
            action("Cash").performClick()
            control("Entry account").assert(hasText("Cash"))
            control("Transaction date").performScrollTo().performClick()
            awaitText("OK")
            back()
            compose.onNodeWithText("OK").assertDoesNotExist()
            control("Transaction date").assert(hasText("2026-12-24"))
            compose.onNodeWithText("Discard changes?").assertDoesNotExist()
            control("Transaction date").performClick()
            val december23 = hasText("23") or hasText("December 23", substring = true) or
                hasContentDescription("December 23", substring = true)
            compose.onNode(december23 and hasClickAction()).performClick()
            action("OK").performClick()
            control("Transaction date").assert(hasText("2026-12-23"))

            scenario.moveToState(Lifecycle.State.STARTED)
            // Apply the pause cover before resuming. Only resumed roots expose test semantics.
            compose.mainClock.advanceTimeByFrame()
            scenario.moveToState(Lifecycle.State.RESUMED)
            awaitText("Simulate unlock")
            compose.onNodeWithText("Nyx").assertIsDisplayed()
            compose.onNodeWithText("Add entry").assertDoesNotExist()
            control("Amount").assertDoesNotExist()
            control("Description").assertDoesNotExist()
            compose.onNodeWithText("Weekend wages").assertDoesNotExist()
            action("Simulate unlock").performClick()
            awaitText("Add entry")
            control("Amount").assert(hasText("50.20"))
            control("Description").assert(hasText("Weekend wages"))
            compose.onNode(incomeDirection).assertIsSelected()
            control("Category").assert(hasText("Salary"))
            control("Entry account").assert(hasText("Cash"))
            control("Transaction date").assert(hasText("2026-12-23"))
            back()
            awaitText("Discard changes?")
            action("Keep editing").performClick()
            control("Description").assert(hasText("Weekend wages"))
            action("Expense").performClick()
            control("Category").assert(hasText("Uncategorized"))
            compose.onNodeWithText("Salary").assertDoesNotExist()
            control("Food").performClick().assertIsSelected()
            control("Category").assert(hasText("Food"))
            action("Close").performScrollTo().performClick()
            action("Discard").performClick()
            awaitText("Recent")
            compose.onNodeWithText("Weekend wages").assertDoesNotExist()
        }

        launch("activity").use { scenario ->
            awaitText("Groceries")
            control("Add entry").performClick()
            awaitText("Add entry")
            keyboard(true)
            back()
            keyboard(false)
            back()
            compose.onNodeWithText("Add entry").assertDoesNotExist()
            action("Groceries").performClick()
            awaitText("Edit entry")
            keyboard(false)
            control("Amount").assertIsNotFocused().assert(hasText("45.20"))
            control("Entry account").assert(hasText("Checking")).performClick()
            action("No account").performClick()
            control("Description").performTextReplacement("Market trip")
            scenario.recreate()
            assertEditDraft()

            var originalRequest = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            scenario.onActivity { originalRequest = it.requestedOrientation }
            try {
                scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
                awaitRotation(Configuration.ORIENTATION_LANDSCAPE)
                control("Entry account").performScrollTo().assertIsDisplayed()
                action("Save changes").assertIsDisplayed()
                scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
                awaitRotation(Configuration.ORIENTATION_PORTRAIT)
            } finally {
                scenario.onActivity { it.requestedOrientation = originalRequest }
            }

            // Target the sheet window, not the Activity list underneath its scrim.
            val window = compose.onNode(isRoot() and hasAnyDescendant(hasText("Edit entry")))
            val title = compose.onNodeWithText("Edit entry").fetchSemanticsNode().boundsInRoot
            val save = action("Save changes").fetchSemanticsNode().boundsInRoot
            window.performTouchInput { swipeDown(startY = title.center.y, endY = save.center.y) }
            keepAfterDismissAttempt()
            window.performTouchInput { click(Offset(center.x, title.top / 2f)) }
            keepAfterDismissAttempt()

            action("Close").performClick()
            awaitText("Discard changes?")
            action("Discard").performClick()
            action("Activity").assertIsSelected()
            awaitText("Groceries")
            compose.onNodeWithText("Market trip").assertDoesNotExist()
        }
    }
}
