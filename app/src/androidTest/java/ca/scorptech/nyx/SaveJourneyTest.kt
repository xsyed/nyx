package ca.scorptech.nyx

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaveJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun launch(fixture: String): ActivityScenario<MainActivity> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("fixture", fixture))
    }

    private fun await(matcher: SemanticsMatcher): SemanticsNodeInteraction {
        compose.waitUntil(10_000) { compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(matcher).assertIsDisplayed()
    }

    private fun action(text: String) = compose.onNode(hasText(text) and hasClickAction())
    private fun control(name: String) = compose.onNodeWithContentDescription(name)
    private val groceries = hasText("Groceries") and hasText("−$45.20")

    private fun askDelete() {
        control("Delete entry").performScrollTo().performClick()
        await(hasText("Delete entry?"))
        compose.onNodeWithText("Groceries · $45.20").assertIsDisplayed()
        compose.onNodeWithText("This can’t be undone.").assertIsDisplayed()
    }

    private fun awaitRemoval() {
        compose.waitUntil(10_000) {
            compose.onAllNodes(groceries).fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodesWithText("Reload totals").fetchSemanticsNodes().isEmpty()
        }
        action("Activity").assertIsSelected()
        compose.onNodeWithText("Edit entry").assertDoesNotExist()
        compose.onNode(groceries).assertDoesNotExist()
        compose.onNode(hasText("Farmers market") and hasText("−$96.40")).assertIsDisplayed()
    }

    @Test
    fun keepThenConfirmDelete() {
        launch("delete-retry").use {
            await(groceries)
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
            val neighbor = hasText("Cashback") and hasText("+$25.00")
            val anchor = await(neighbor).fetchSemanticsNode().boundsInRoot.top
            compose.onNode(groceries).performClick()
            await(hasText("Edit entry"))
            control("Amount").performTextReplacement("50.20")
            control("Description").performTextReplacement("Draft purchase")
            askDelete()
            compose.onNodeWithText("Draft purchase · $50.20").assertDoesNotExist()
            action("Keep").performClick()
            compose.onNodeWithText("Delete entry?").assertDoesNotExist()
            control("Amount").assert(hasText("50.20")).assertIsEnabled()
            control("Description").assert(hasText("Draft purchase")).assertIsEnabled()
            compose.onNodeWithText("Delete unconfirmed").assertDoesNotExist()
            action("Save changes").assertIsEnabled()

            askDelete()
            action("Delete").performClick()
            await(hasText("Delete unconfirmed"))
            control("Amount").assert(hasText("50.20")).assertIsNotEnabled()
            control("Description").assert(hasText("Draft purchase")).assertIsNotEnabled()
            control("Delete entry").assertIsNotEnabled()
            compose.onNodeWithText("Save changes").assertDoesNotExist()
            compose.onNodeWithText("Reload totals").assertDoesNotExist()
            action("Retry delete").performClick()
            await(hasText("Deleted · Totals out of date"))
            compose.onNodeWithText("Edit entry").assertDoesNotExist()
            compose.onNodeWithText("Retry delete").assertDoesNotExist()
            compose.onNode(groceries).assertIsDisplayed()
            action("Reload totals").performClick()
            awaitRemoval()
            assertEquals(anchor, compose.onNode(neighbor).fetchSemanticsNode().boundsInRoot.top, 1f)
            action("Balance").performClick()
            await(hasContentDescription("Monthly balance, December 2026, $1,705.20"))
            compose.onNodeWithText("−$2,494.80").assertIsDisplayed()
            compose.onNodeWithText("$1,056.20 left").assertIsDisplayed()
        }
    }

    @Test
    fun deleteConflictsRequireDiscardBeforeReload() {
        for (missing in listOf(false, true)) {
            launch(if (missing) "delete-missing" else "delete-conflict").use {
                await(groceries).performClick()
                await(hasText("Edit entry"))
                control("Description").performTextReplacement("Phone draft")
                askDelete()
                action("Delete").performClick()
                await(hasText(if (missing) "Entry deleted" else "Entry changed on the web"))
                compose.onNodeWithText("Retry delete").assertDoesNotExist()
                control("Delete entry").assertIsNotEnabled()
                action("Reload").performClick()
                action("Keep draft").performClick()
                control("Description").assert(hasText("Phone draft")).assertIsNotEnabled()
                action("Reload").performClick()
                action("Discard and reload").performClick()
                if (missing) awaitRemoval() else await(hasText("Web purchase") and hasText("−$45.20"))
                compose.onNodeWithText("Phone draft").assertDoesNotExist()
                compose.onNode(groceries).assertDoesNotExist()
            }
        }
    }

    @Test
    fun saveRetryAndRefreshAllTabs() {
        launch("save-retry").use {
            await(groceries)
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
            val anchor = compose.onNode(groceries).assertIsDisplayed().fetchSemanticsNode().boundsInRoot.top
            compose.onNode(groceries).performClick()
            await(hasText("Edit entry"))
            control("Amount").performTextReplacement("50.20")
            action("Save changes").performClick()
            await(hasText("Save unconfirmed"))
            control("Amount").assert(hasText("50.20")).assertIsNotEnabled()
            control("Description").assert(hasText("Groceries")).assertIsNotEnabled()
            compose.onNodeWithText("Reload totals").assertDoesNotExist()
            action("Retry save").performClick()
            await(hasText("Reload totals"))
            compose.onNodeWithText("Saved · Totals out of date").assertIsDisplayed()
            compose.onNodeWithText("Edit entry").assertDoesNotExist()
            compose.onNodeWithText("Retry save").assertDoesNotExist()
            compose.onNode(groceries).assertIsDisplayed()
            action("Reload totals").performClick()
            val saved = await(hasText("Groceries") and hasText("−$50.20"))
            assertEquals(anchor, saved.fetchSemanticsNode().boundsInRoot.top, 1f)
            compose.onNode(groceries).assertDoesNotExist()
            compose.onNodeWithText("Reload totals").assertDoesNotExist()
            action("Activity").assertIsSelected()

            action("Balance").performClick()
            await(hasContentDescription("Monthly balance, December 2026, $1,655.00"))
            compose.onNodeWithText("+$4,200").assertIsDisplayed()
            compose.onNodeWithText("−$2,545").assertIsDisplayed()
            compose.onNodeWithText("$1,006 left").assertIsDisplayed()
            compose.onNodeWithText("66.5% used").assertDoesNotExist()
            compose.onNodeWithTag("balanceTrace").performSemanticsAction(SemanticsActions.OnClick)
            await(hasContentDescription("Daily balance, Dec 24, $1,655.00"))
            action("Budget").performScrollTo().performClick()
            await(hasText("Budget · $1,994 of $3,000"))
            compose.onNodeWithText("66.5% used").assertIsDisplayed()
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Food"))
            compose.onNode(hasText("Food") and hasText("$525 / $600") and hasText("$75 left")).assertIsDisplayed()
            action("Insights").performClick()
            await(hasText("43%"))
            compose.onNodeWithTag("categoryRail").performScrollToNode(hasContentDescription("Food"))
            compose.onNode(hasContentDescription("Food") and hasClickAction()).performClick()
            await(hasText("21%"))
            compose.onNodeWithText("$525").assertIsDisplayed()
            compose.onNodeWithText("$2,545").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("$520").assertDoesNotExist()
        }

        launch("empty").use {
            await(hasText("No entries in December"))
            action("Add entry").performClick()
            await(hasText("Save entry"))
            control("Amount").performTextReplacement("12.34")
            control("Description").performTextReplacement("First purchase")
            action("Save entry").performClick()
            await(hasText("First purchase") and hasText("−$12.34"))
            compose.onNodeWithText("No entries in December").assertDoesNotExist()
            compose.onNodeWithText("Save entry").assertDoesNotExist()
            action("Balance").performClick()
            await(hasText("−$12.34") and hasText("First purchase"))
            compose.onNodeWithText("Expenses").assertIsDisplayed()
        }
    }

    @Test
    fun expiredSaveStaysCoveredUntilSignInAndWaitsForRetry() {
        launch("save-expired").use {
            await(groceries).performClick()
            await(hasText("Edit entry"))
            control("Description").performTextReplacement("Market visit")
            action("Save changes").performClick()
            await(hasText("Simulate sign in"))
            compose.onNodeWithText("Market visit").assertDoesNotExist()
            compose.onNode(groceries).assertDoesNotExist()
            control("Amount").assertDoesNotExist()
            action("Simulate sign in").performClick()
            await(hasText("Retry save") and isEnabled())
            control("Description").assert(hasText("Market visit")).assertIsNotEnabled()
            action("Retry save").performClick()
            await(hasText("Market visit") and hasText("−$45.20"))
            compose.onNodeWithText("Retry save").assertDoesNotExist()
        }
    }

    @Test
    fun rejectedAndConflictingEditsKeepTheTypedValues() {
        launch("save-rejected").use {
            await(groceries).performClick()
            await(hasText("Edit entry"))
            control("Description").performTextReplacement("Market")
            action("Save changes").performClick()
            await(hasText("Check the description."))
            control("Description").assert(hasText("Market")).performTextReplacement("Local market")
            action("Save changes").performClick()
            await(hasText("Local market") and hasText("−$45.20"))
            compose.onNode(groceries).assertDoesNotExist()
        }
        launch("save-conflict").use {
            await(groceries).performClick()
            await(hasText("Edit entry"))
            control("Description").performTextReplacement("Phone purchase")
            action("Save changes").performClick()
            await(hasText("Entry changed on the web"))
            action("Reload").performClick()
            action("Keep draft").performClick()
            control("Description").assert(hasText("Phone purchase"))
            compose.onNodeWithText("Retry save").assertDoesNotExist()
            action("Reload").performClick()
            action("Discard and reload").performClick()
            await(hasText("Web purchase") and hasText("−$45.20"))
            compose.onNodeWithText("Phone purchase").assertDoesNotExist()
        }
    }
}
