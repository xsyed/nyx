package ca.scorptech.nyx

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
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
class RegressionJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(matcher).assertIsDisplayed()
    }

    private fun action(text: String) = compose.onNode(hasText(text) and hasClickAction())
    private fun control(name: String) = compose.onNodeWithContentDescription(name)
    private fun groceries(amount: String) = hasText("Groceries") and hasText("−\$$amount")

    private fun assertCovered() {
        await(hasText("Nyx"))
        compose.onNodeWithText("November draft").assertDoesNotExist()
        compose.onNodeWithText("Edit entry").assertDoesNotExist()
        control("Amount").assertDoesNotExist()
        control("Description").assertDoesNotExist()
        compose.onNodeWithText("November 2026").assertDoesNotExist()
        compose.onNodeWithText("Metro pass").assertDoesNotExist()
        compose.onNodeWithContentDescription("Monthly balance,", substring = true).assertDoesNotExist()
        compose.onAllNodes(isSelected()).assertCountEquals(0)
    }

    @Test
    fun pixelExpenseJourney() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("fixture", "idle")
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            await(hasContentDescription("Monthly balance, December 2026, $1,660.00"))
            action("Balance").assertIsSelected()
            compose.onNodeWithText("$1,011 left").assertIsDisplayed()
            action("Recent").performScrollTo().performClick()
            action("Activity").assertIsSelected()
            await(hasText("Thursday · Dec 24"))
            compose.onNode(hasText("Cashback") and hasText("+$25.00")).assertIsDisplayed()
            await(groceries("45.20")).performClick()
            await(hasText("Edit entry"))
            control("Amount").assert(hasText("45.20")).performTextReplacement("50.20")
            action("Save changes").performClick()
            await(groceries("50.20"))
            compose.onNode(groceries("45.20")).assertDoesNotExist()
            action("Balance").performClick()
            await(hasContentDescription("Monthly balance, December 2026, $1,655.00"))
            compose.onNodeWithTag("balanceTrace").performSemanticsAction(SemanticsActions.OnClick)
            await(hasContentDescription("Daily balance, Dec 24, $1,655.00"))
            compose.onNodeWithText("$1,006 left").assertIsDisplayed()

            action("Insights").performClick()
            await(hasText("43%"))
            action("Insights").assertIsSelected()
            compose.onNodeWithText("December 2026").assertIsDisplayed()
            compose.onNodeWithTag("balanceTrace").assertDoesNotExist()
            compose.onNodeWithText("Recent").assertDoesNotExist()
            compose.onNode(hasContentDescription("Housing") and isSelected()).assertIsDisplayed()
            compose.onNodeWithTag("categoryRail").performScrollToNode(hasContentDescription("Food"))
            compose.onNode(hasContentDescription("Food") and hasClickAction()).performClick()
            await(hasText("21%"))
            compose.onNodeWithText("$525").assertIsDisplayed()
            compose.onNodeWithText("$2,545").performScrollTo().assertIsDisplayed()
            action("Budgets").performScrollTo().performClick()
            await(hasText("Budget · $1,994 of $3,000"))
            compose.onNodeWithText("$1,006 left").assertIsDisplayed()
            val list = compose.onNode(hasScrollToIndexAction())
            list.performScrollToNode(hasText("Food"))
            compose.onNode(hasText("Food") and hasText("$525 / $600") and hasText("$75 left")).performClick()
            await(groceries("50.20"))
            compose.onNodeWithText("Cashback").assertDoesNotExist()
            control("Previous month").performClick()
            await(groceries("51.98"))
            compose.onNodeWithText("November 2026").assertIsDisplayed()
            compose.onNode(groceries("50.20")).assertDoesNotExist()

            action("Activity").performClick()
            await(hasText("Tuesday · Nov 24"))
            await(groceries("51.98")).performClick()
            await(hasText("Edit entry"))
            control("Description").performTextReplacement("November draft")
            control("Amount").performTextReplacement("53.00")
            scenario.moveToState(Lifecycle.State.STARTED)
            compose.mainClock.advanceTimeByFrame()
            scenario.moveToState(Lifecycle.State.RESUMED)
            await(hasText("Simulate unlock"))
            assertCovered()
            action("Simulate unlock").performClick()
            await(hasText("Save changes") and isEnabled())
            control("Description").assert(hasText("November draft"))
            control("Amount").assert(hasText("53.00"))
            control("Transaction date").assert(hasText("2026-11-24"))
            action("Save changes").performClick()
            await(hasText("November draft") and hasText("−$53.00"))
            action("Activity").assertIsSelected()
            compose.onNode(groceries("51.98")).assertDoesNotExist()
            action("Balance").performClick()
            await(hasContentDescription("Monthly balance, November 2026, $1,826.57"))
            control("Account").performClick()
            action("Sign out").performClick()
            assertCovered()
            scenario.recreate()
            assertCovered()
            compose.onNodeWithText("Simulate unlock").assertDoesNotExist()
        }
    }
}
