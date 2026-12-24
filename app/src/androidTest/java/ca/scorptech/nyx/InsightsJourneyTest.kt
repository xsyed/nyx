package ca.scorptech.nyx

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.month.*
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InsightsJourneyTest {
    @get:Rule val compose = createComposeRule()

    private fun awaitText(label: String) {
        compose.waitUntil(10_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(label).assertIsDisplayed()
    }

    private fun planet(name: String) = compose.onNode(hasContentDescription(name) and hasClickAction())

    @Test
    fun selectSearchAndRetainPlanet() {
        val fixtures = FixtureRepository(InstrumentationRegistry.getInstrumentation().targetContext.assets)
        var deleted = false
        val repository = MonthRepository { owner, period, today ->
            val month = fixtures.read(owner, period, today)
            val extra = (25..100).map { Category(1000L + it, "Option $it") }.dropLast(if (deleted) 1 else 0)
            val catalog = month.spending.categories + extra
            if (period.monthValue == 10) {
                month.copy(monthId = null, entries = emptyList(), summary = Summary(0, 0, 0, emptyList()),
                    spending = Spending(0, emptyList(), catalog), budgets = Budgets(0, 0, 0))
            } else month.copy(spending = month.spending.copy(categories = catalog))
        }
        val model = MonthViewModel(1L, Fixture.fixedClock, repository)
        compose.setContent {
            val state = model.state.collectAsState().value!!
            NyxTheme { NyxShell(state, Locale.US, model.shell, model::step, model::refresh, signOut = {}) }
        }
        compose.runOnIdle { model.foreground() }
        awaitText("Recent")
        compose.onNodeWithText("Insights").performClick()
        awaitText("43%")
        planet("Housing").assertIsSelected()
        val scene = compose.onNodeWithTag("planetScene").fetchSemanticsNode().boundsInRoot
        val arrow = compose.onNodeWithContentDescription("Previous month").fetchSemanticsNode().boundsInRoot
        assertTrue(scene.height > 0f && scene.bottom < arrow.top)
        val rail = compose.onNodeWithTag("categoryRail")
        rail.performTouchInput { swipeLeft() }
        compose.onNodeWithText("$1,100").assertIsDisplayed()
        compose.onNodeWithText("All").assertIsDisplayed()
        rail.performScrollToIndex(0)
        compose.mainClock.autoAdvance = false
        try {
            planet("Food").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeBy(96)
            compose.onNodeWithText("$520").assertIsDisplayed()
            compose.onNodeWithTag("sphere-Food").assertIsDisplayed()
            planet("Travel").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeBy(600)
            compose.onNodeWithTag("sphere-Food").assertDoesNotExist()
            compose.onNodeWithTag("sphere-Travel").assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        awaitText("8%")
        compose.onNodeWithText("$520").assertDoesNotExist()
        compose.onNodeWithText("$205").assertIsDisplayed()
        compose.onNodeWithContentDescription("Previous month").performClick()
        awaitText("0%")
        planet("Travel").assertIsSelected()
        compose.onNodeWithText("November 2026").assertIsDisplayed()
        compose.onNodeWithText("$0").assertIsDisplayed()
        compose.onNodeWithText("$205").assertDoesNotExist()

        compose.onNodeWithText("All").performClick()
        awaitText("Search 100 categories")
        val search = compose.onNodeWithTag("categorySearch")
        search.performTextInput("missing")
        compose.onNodeWithText("No matching categories").assertIsDisplayed()
        search.performTextReplacement("option 100")
        compose.onNodeWithText("Option 100").performClick()
        compose.onNodeWithTag("categorySearch").assertDoesNotExist()
        planet("Option 100").assertIsSelected()
        compose.runOnIdle {
            deleted = true
            model.refresh()
        }
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("Option 100").fetchSemanticsNodes().isEmpty()
        }
        planet("Housing").assertIsSelected()
        compose.onNodeWithContentDescription("Previous month").performClick()
        awaitText("No spending")
        compose.onNodeWithText("0%").assertDoesNotExist()
        for ((label, empty) in listOf("Budgets" to "No category budgets", "Goals" to "No goals")) {
            compose.onNodeWithText(label).performScrollTo().performClick()
            awaitText(empty)
            compose.onNodeWithContentDescription("Close").performClick()
        }
    }

    @Test
    fun splitAndPlanetOpenSameEntries() {
        val fixtures = FixtureRepository(InstrumentationRegistry.getInstrumentation().targetContext.assets)
        val repository = MonthRepository { owner, period, today ->
            val month = fixtures.read(owner, period, today)
            val catalog = month.spending.categories
            when (period.monthValue) {
                11 -> {
                    val cash = month.entries.first { it.direction == "expense" }
                        .copy(description = "Cash purchase", category = null, amount = 900)
                    month.copy(entries = listOf(cash), summary = Summary(0, 900, -900, emptyList()),
                        spending = Spending(900, listOf(Bucket(null, 900)), catalog))
                }
                10 -> month.copy(entries = emptyList(), summary = Summary(0, 0, 0, emptyList()),
                    spending = Spending(0, emptyList(), catalog))
                else -> month
            }
        }
        val model = MonthViewModel(1L, Fixture.fixedClock, repository, start = Tab.Insights)
        compose.setContent {
            val state = model.state.collectAsState().value!!
            NyxTheme { NyxShell(state, Locale.US, model.shell, model::step, model::refresh, signOut = {}) }
        }
        compose.runOnIdle { model.foreground() }
        fun travel(origin: String) {
            awaitText("8% of spending")
            compose.onNodeWithTag("spendingBack").assertTextEquals(origin)
            compose.onNodeWithText("$205").assertIsDisplayed()
            compose.onNodeWithText("Flight to Lisbon").assertIsDisplayed().assert(hasText("−$205.00"))
            compose.onNodeWithText("Metro pass").assertDoesNotExist()
            compose.onNodeWithText("Cashback").assertDoesNotExist()
        }
        awaitText("43%")
        planet("Travel").performClick()
        awaitText("8%")
        compose.onNodeWithText("View entries").performClick()
        travel("Insights")
        compose.onNodeWithText("Flight to Lisbon").performClick()
        awaitText("Edit entry")
        compose.onNodeWithText("Close").performScrollTo().performClick()
        travel("Insights")
        compose.onNodeWithTag("spendingBack").performClick()
        awaitText("8%")
        planet("Travel").assertIsSelected()
        compose.onNodeWithText("Spending split").performScrollTo().performClick()
        val chart = compose.onNodeWithTag("spendingDonut")
        chart.assertIsDisplayed().performTouchInput {
            // Travel is the fourth clockwise segment in the December snapshot.
            click(androidx.compose.ui.geometry.Offset(width * .10f, height * .335f))
        }
        travel("Spending")
        compose.onNodeWithTag("spendingBack").performClick()
        val list = compose.onNodeWithTag("spendingList")
        list.performScrollToNode(hasText("Coffee"))
        val bottom = compose.onNodeWithText("Coffee").assertIsDisplayed().getUnclippedBoundsInRoot().bottom
        assertTrue(bottom <= compose.onNode(hasText("Insights") and isSelected()).getUnclippedBoundsInRoot().top)
        list.performScrollToNode(hasText("Travel"))
        compose.onNodeWithText("Travel").performClick()
        travel("Spending")
        compose.onNodeWithContentDescription("Previous month").performClick()
        awaitText("0% of spending")
        compose.onNodeWithText("$0").assertIsDisplayed()
        compose.onNodeWithText("No spending").assertIsDisplayed()
        compose.onNodeWithText("Flight to Lisbon").assertDoesNotExist()
        compose.onNodeWithText("Cash purchase").assertDoesNotExist()
        compose.onNodeWithTag("spendingBack").performClick()
        compose.onNodeWithText("Uncategorized").performClick()
        awaitText("Cash purchase")
        compose.onNodeWithText("100% of spending").assertIsDisplayed()
        compose.onNodeWithTag("spendingBack").performClick()
        compose.onNodeWithContentDescription("Previous month").performClick()
        awaitText("No spending")
        chart.assertDoesNotExist()
        compose.onNodeWithText("Uncategorized").assertDoesNotExist()
        compose.onNodeWithTag("spendingBack").performClick()
        planet("Travel").assertIsSelected()
        compose.onNodeWithText("0%").assertDoesNotExist()
        compose.onNodeWithText("Budgets").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Goals").performScrollTo().assertIsDisplayed()
    }
}
