package ca.scorptech.nyx

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.month.*
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BudgetJourneyTest {
    @get:Rule val compose = createComposeRule()

    private fun awaitText(text: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    @Test
    fun budgetDrillDownUsesActualDate() {
        val source = InstrumentationRegistry.getInstrumentation().targetContext.assets
            .open(Fixture.ASSET).bufferedReader().use { it.readText() }
        val december = Fixture.example(source, "stream").copy(latestPeriod = "2027-01")
        val january = Fixture.example(source, "absent_month").copy(ownerId = december.ownerId, today = december.today)
        val repository = MonthRepository { _, period, _ ->
            if (period.toString() == december.period) december else january
        }
        val model = MonthViewModel(december.ownerId, Fixture.fixedClock, repository)
        compose.setContent {
            val state = model.state.collectAsState().value!!
            NyxTheme { NyxShell(state, Locale.US, model.shell, model::step, model::refresh, signOut = {}) }
        }
        compose.runOnIdle { model.foreground() }
        awaitText("Budget")
        compose.onNodeWithText("$1,011 left").assertIsDisplayed()
        compose.onNodeWithText("66.3% used").assertDoesNotExist()
        compose.onNodeWithText("Budget").performClick()
        awaitText("Budget · $1,989 of $3,000")
        compose.onNodeWithText("$1,011 left").assertIsDisplayed()
        compose.onNodeWithText("66.3% used").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("$40 over"))
        compose.onNode(hasText("Transport") and hasText("$40 over")).assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(0)
        compose.onNodeWithTag("budgetBack").performClick()
        awaitText("Recent")

        compose.onNodeWithText("Insights").performClick()
        awaitText("$1,100")
        compose.onNodeWithText("Budgets").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Next month").performClick()
        awaitText("Budget · $45 of $45")
        compose.onNodeWithText("January 2027").assertIsDisplayed()
        compose.onNode(hasText("Food") and hasText("$0 left")).performClick()
        awaitText("Food · Jan 1, 2027 · Assigned to December 2026")
        compose.onNodeWithText("Market").performClick()
        awaitText("Edit entry")
        compose.onNodeWithText("2027-01-01").assertIsDisplayed()
        compose.runOnIdle { assertEquals("2026-12", model.shell.editor.draft.value?.period) }
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("January 2027").assertIsDisplayed()
        compose.onNodeWithTag("budgetBack").performClick()
        awaitText("Budget · $45 of $45")
        compose.onNodeWithTag("budgetBack").performClick()
        awaitText("No spending")
        compose.onNodeWithText("Activity").performClick()
        awaitText("No entries in January")
        compose.onNodeWithText("Market").assertDoesNotExist()
        compose.runOnIdle { assertEquals(january, model.state.value?.snapshot) }
    }
}
