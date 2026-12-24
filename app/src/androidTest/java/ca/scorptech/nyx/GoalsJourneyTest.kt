package ca.scorptech.nyx

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.month.*
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GoalsJourneyTest {
    @get:Rule val compose = createComposeRule()

    private fun awaitText(label: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(label).assertIsDisplayed()
    }

    @Test
    fun goalProgressFollowsItsBasis() {
        val fixtures = FixtureRepository(InstrumentationRegistry.getInstrumentation().targetContext.assets)
        val repository = MonthRepository { owner, period, today ->
            val month = fixtures.read(owner, period, today)
            // No matching spending bucket or savings/debt categories in November.
            if (period.monthValue == 11) month.copy(
                spending = Spending(0, emptyList(), month.spending.categories.filter { it.name == "Travel" }),
                entries = emptyList(), summary = Summary(0, 0, 0, emptyList()), budgets = Budgets(0, 0, 0),
            ) else month
        }
        val model = MonthViewModel(1L, Fixture.fixedClock, repository)
        compose.setContent {
            val state = model.state.collectAsState().value!!
            NyxTheme { NyxShell(state, Locale.US, model.shell, model::step, model::refresh, signOut = {}) }
        }
        compose.runOnIdle { model.foreground() }
        awaitText("Recent")
        compose.onNodeWithText("Insights").performClick()
        awaitText("$1,100")
        val travel = compose.onNode(hasContentDescription("Travel") and hasClickAction())
        compose.onNodeWithTag("categoryRail").performScrollToNode(hasContentDescription("Travel"))
        travel.performClick()
        awaitText("$205")
        compose.onNodeWithText("Goals").performScrollTo().performClick()
        val list = compose.onNodeWithTag("goalList")
        fun checkGoals(period: String, amount: String, percent: String) {
            awaitText("60%")
            compose.onNode(hasText("Emergency fund") and hasText("$2,400") and hasText("To date"))
                .assertIsDisplayed()
            list.performScrollToNode(hasText("Travel cap"))
            compose.onNode(hasText("Travel cap") and hasText("Spent $amount of $500") and
                hasText("$period · $percent")).assertIsDisplayed()
            list.performScrollToNode(hasText("Loan"))
            compose.onNode(hasText("Loan") and hasText("Paid $750 of $2,000") and
                hasText("To date · 38%")).assertIsDisplayed()
            list.performScrollToNode(hasText("New equipment"))
            compose.onNode(hasText("New equipment") and hasText("Saved $0 · No target") and
                hasText("To date")).assertIsDisplayed()
            list.performScrollToIndex(0)
        }
        checkGoals("December 2026", "$205", "41%")
        compose.onNodeWithContentDescription("Previous month").performClick()
        awaitText("November 2026")
        checkGoals("November 2026", "$0", "0%")
        compose.onNodeWithTag("goalsBack").performClick()
        awaitText("No spending")
        travel.assertIsSelected()
        compose.onNodeWithText("November 2026").assertIsDisplayed()
        compose.onNodeWithText("Goals").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Previous month").performClick()
        awaitText("No goals")
        compose.onNodeWithText("60%").assertDoesNotExist()
        compose.onNodeWithText("Emergency fund").assertDoesNotExist()
    }
}
