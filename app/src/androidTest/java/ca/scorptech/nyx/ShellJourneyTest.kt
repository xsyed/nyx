package ca.scorptech.nyx

import android.view.KeyEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShellJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val tabs = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
    private fun tab(name: String) = compose.onNode(tabs and hasText(name))
    private fun profile() = compose.onNodeWithContentDescription("Account")
    private fun back() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    private fun awaitBalance(amount: String) {
        val description = "Monthly balance, $amount"
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodesWithContentDescription(description).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(description).assertIsDisplayed()
        tab("Balance").assertIsSelected()
    }

    @Test
    fun interruptedTabSwitchesShowOneDestinationAndRestoreTheLedger() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitBalance("December 2026, $1,660.00")
            tab("Activity").performClick()
            val last = hasText("Paycheck") and hasText("+$2,100.00")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(last)
            compose.onNode(last).assertIsDisplayed()
            compose.mainClock.autoAdvance = false
            try {
                // Interrupt each entrance before its 160 ms animation finishes.
                for (name in listOf("Insights", "Balance", "Activity", "Insights", "Activity")) {
                    tab(name).performSemanticsAction(SemanticsActions.OnClick)
                    compose.mainClock.advanceTimeBy(48)
                    tab(name).assertIsSelected()
                    compose.onNodeWithText("December 2026").assertIsDisplayed()
                    compose.onNodeWithText("Loading…").assertDoesNotExist()
                    val destinations = mapOf(
                        "Balance" to hasTestTag("balanceTrace"),
                        "Activity" to last,
                        "Insights" to hasTestTag("planetScene"),
                    )
                    destinations.forEach { (label, matcher) ->
                        if (label == name) compose.onNode(matcher).assertIsDisplayed()
                        else compose.onNode(matcher).assertDoesNotExist()
                    }
                }
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.onNode(last).assertIsDisplayed()
            compose.onNodeWithContentDescription("Previous month").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithText("Metro pass").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithText("November 2026").assertIsDisplayed()
            compose.onNodeWithText("Metro pass").assertIsDisplayed()
        }
    }

    @Test
    fun tabsAndProfileRespectNavigation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            awaitBalance("December 2026, $1,660.00")
            compose.onAllNodes(tabs).assertCountEquals(3)
            compose.onNodeWithContentDescription("Next month").assertIsNotEnabled()
            profile().assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
            compose.onNodeWithText("Sign out").assertIsDisplayed()
            back()
            compose.onNodeWithText("Sign out").assertDoesNotExist()
            compose.onNodeWithContentDescription("Previous month").performClick()
            val november = "November 2026, $1,827.59"
            awaitBalance(november)
            compose.onNodeWithContentDescription("Next month").assertIsEnabled()

            for (name in listOf("Activity", "Insights")) {
                tab(name).performClick().assertIsSelected()
                compose.onNodeWithText("November 2026").assertIsDisplayed()
                compose.onNodeWithText("December 2026").assertDoesNotExist()
                profile().assertDoesNotExist()
            }
            compose.onNodeWithText("Spending split").assertIsDisplayed()
            back()
            awaitBalance(november)
            compose.onNodeWithText("Recent").performClick()
            tab("Activity").assertIsSelected()
            back()
            awaitBalance(november)

            profile().performClick()
            compose.onNodeWithText("Sign out").performClick()
            compose.onNodeWithText("Nyx").assertIsDisplayed()
            scenario.recreate()
            compose.onNodeWithText("Nyx").assertIsDisplayed()
            compose.onAllNodes(tabs).assertCountEquals(0)
            compose.onNodeWithContentDescription("Monthly balance", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Metro pass").assertDoesNotExist()
            profile().assertDoesNotExist()
        }
    }
}
