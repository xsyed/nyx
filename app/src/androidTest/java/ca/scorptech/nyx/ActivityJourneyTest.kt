package ca.scorptech.nyx

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActivityJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun launch(fixture: String): ActivityScenario<MainActivity> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return ActivityScenario.launch<MainActivity>(Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("fixture", fixture))
    }

    private fun awaitText(value: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(value).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(value).assertIsDisplayed()
    }

    @Test
    fun recentToActivityAndReview() {
        launch("review").use {
            awaitText("Recent")
            val neutral = hasText("Imported purchase ", substring = true) and hasText("$50.00")
            compose.onNode(neutral).assertIsDisplayed()
            compose.onNodeWithText("Metro pass").performScrollTo().assertIsDisplayed()
            compose.onNodeWithText("Cashback").assertDoesNotExist()
            compose.onNodeWithText("Recent").performScrollTo().performClick()
            val tab = compose.onNode(hasText("Activity") and hasClickAction())
            tab.assertIsSelected()
            val notice = "2 possible duplicates · Review on web"
            awaitText(notice)
            compose.onNodeWithText("Friday · Jan 1, 2027").assertIsDisplayed()
            compose.onNode(neutral).assert(hasText("Unassigned", substring = true))
                .assert(hasText("Assigned to December 2026", substring = true))
            compose.onNodeWithText("−$50.00").assertDoesNotExist()
            compose.onNode(neutral).performClick()
            awaitText("Edit entry")
            compose.onNode(hasSetTextAction() and hasText("Imported purchase " + "with a long description ".repeat(8)))
                .assertExists()
            compose.onNodeWithText("Close").performScrollTo().performClick()
            compose.onNodeWithText(notice).performClick()
            awaitText("https://scorptech.ca/expense-tracker/months/12/")
            compose.onNodeWithText("Complete review").performClick()
            compose.waitUntil(10_000) { compose.onAllNodesWithText(notice).fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithText("Review on web", substring = true).assertDoesNotExist()
            tab.assertIsSelected()
            val metro = compose.onNode(hasText("Metro pass") and hasText("−$28.00"))
            val cashback = compose.onNode(hasText("Cashback") and hasText("+$25.00"))
            val groceries = compose.onNode(hasText("Groceries") and hasText("−$45.20"))
            assertTrue(metro.assertIsDisplayed().getUnclippedBoundsInRoot().bottom <=
                cashback.assertIsDisplayed().getUnclippedBoundsInRoot().top)
            assertTrue(cashback.getUnclippedBoundsInRoot().bottom <= groceries.assertIsDisplayed().getUnclippedBoundsInRoot().top)
            val last = hasText("Paycheck") and hasText("+$2,100.00")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(last)
            val bounds = compose.onNode(last).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(bounds.bottom <= tab.getUnclippedBoundsInRoot().top)
        }
        launch("empty").use {
            awaitText("No entries in December")
            compose.onNodeWithText("Try again").assertDoesNotExist()
            compose.onNodeWithText("Add entry").performClick()
            awaitText("2026-12-24")
            compose.onNodeWithText("Close").performScrollTo().performClick()
        }
        launch("load-error").use {
            awaitText("Couldn’t load December")
            compose.onNodeWithText("Add entry").assertDoesNotExist()
            compose.onNodeWithContentDescription("Add entry").assertDoesNotExist()
            compose.onNodeWithText("No entries in December").assertDoesNotExist()
            compose.onNodeWithText("Try again").performClick()
            awaitText("Thursday · Dec 24")
            compose.onNodeWithText("Groceries").assertIsDisplayed()
            compose.onNodeWithText("Couldn’t load December").assertDoesNotExist()
            compose.onNodeWithText("Review on web", substring = true).assertDoesNotExist()
        }
    }
}
