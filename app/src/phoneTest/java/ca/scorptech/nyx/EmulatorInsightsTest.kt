package ca.scorptech.nyx

import androidx.compose.ui.test.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.scorptech.nyx.month.Category
import ca.scorptech.nyx.month.Goal
import ca.scorptech.nyx.month.Month
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class EmulatorInsightsTest : EmulatorSessionHarness() {
    private fun Month.withInsights(foodSpend: Long) = copy(
        spending = spending.copy(categories = spending.categories + Category(2, "Travel")),
        goals = listOf(
            Goal(1, "Reserve", "savings", 10000, 6000, "to_date", deadline = "2027-06-01"),
            Goal(2, "Food cap", "spending", 10000, foodSpend, "month", period),
            Goal(3, "Loan", "debt", 20000, 5000, "to_date"),
        ),
    )

    private fun planet(name: String) = compose.onNode(hasContentDescription(name) and hasClickAction())

    private fun inertPurchase() {
        compose.onNode(hasText("Market") and hasText("−$45") and
            hasText("Food · Jan 1, 2027 · Assigned to December 2026"))
            .assertIsDisplayed().assertHasNoClickAction().performTouchInput { click() }
        compose.onNodeWithText("Edit entry").assertDoesNotExist()
        compose.onNodeWithText("Early pay").assertDoesNotExist()
    }

    private fun goals(period: String, spent: String, percent: String) {
        val list = compose.onNodeWithTag("goalList")
        compose.onNode(hasText("Reserve") and hasText("$60") and hasText("To date")).assertIsDisplayed()
        list.performScrollToNode(hasText("Food cap"))
        compose.onNode(hasText("Food cap") and hasText("Spent $spent of $100") and
            hasText("${format.month(period)} · $percent")).assertIsDisplayed()
        list.performScrollToNode(hasText("Loan"))
        compose.onNode(hasText("Loan") and hasText("Paid $50 of $200") and hasText("To date · 25%"))
            .assertIsDisplayed()
        list.performScrollToIndex(0)
        readOnlyTab("Insights", period)
    }

    @Test fun browseReadOnlyInsights() {
        val december = snapshot("one_point").withInsights(4500)
        val january = missingJanuary().withInsights(0)
        val requests = mutableListOf<String>()
        session(respond = { _, period, day ->
            assertEquals(today, day)
            requests += period.toString()
            when (period.toString()) {
                december.period -> december
                january.period -> january
                else -> error("Unexpected period")
            }
        }) {
            hidden()
            unlock()
            balance(45500)
            visible("Budget").performClick()
            visible("Budget · $0 of $45")
            compose.onNodeWithTag("budgetBack").assertTextEquals("Balance").performClick()
            balance(45500)

            tab("Insights").performClick()
            readOnlyTab("Insights")
            planet("Food").assertIsSelected()
            planet("Travel").performClick()
            planet("Travel").assertIsSelected()
            visible("$0")
            compose.onNodeWithText("%", substring = true).assertDoesNotExist()
            visible("All").performClick()
            val search = compose.onNodeWithTag("categorySearch")
            search.performTextInput("missing")
            compose.onNodeWithText("No matching categories").assertIsDisplayed()
            search.performTextReplacement("foo")
            compose.onNode(hasText("Food") and hasText("$45")).performClick()
            search.assertDoesNotExist()
            planet("Food").assertIsSelected()
            compose.onNode(hasTextExactly("$45")).assertIsDisplayed()
            compose.onNodeWithText("%", substring = true).assertDoesNotExist()
            visible("View entries").performClick()
            compose.onNodeWithTag("spendingBack").assertTextEquals("Insights")
            inertPurchase()
            back()

            visible("Spending split").assert(hasText("$45")).performClick()
            compose.onNodeWithTag("spendingDonut").assertIsDisplayed()
            compose.onNode(hasText("Food") and hasText("$45")).performClick()
            compose.onNodeWithTag("spendingBack").assertTextEquals("Spending")
            inertPurchase()
            back()
            compose.onNodeWithTag("spendingDonut").assertIsDisplayed()
            back()
            planet("Food").assertIsSelected()

            // This assigned purchase only uses the budget in the month of its actual date.
            visible("Budgets").performClick()
            compose.onNode(hasText("Food") and hasText("$45 left")).performClick()
            visible("No spending")
            compose.onNodeWithText("Market").assertDoesNotExist()
            assertEquals(listOf<Long?>(null), reads)
            compose.onNodeWithContentDescription("Next month").performClick()
            readOnlyTab("Insights", january.period)
            visible("$0 left")
            inertPurchase()
            back()
            visible("Budget · $45 of $45")
            compose.onNodeWithTag("budgetBack").assertTextEquals("Insights").performClick()
            planet("Food").assertIsSelected()
            visible("No spending")
            compose.onNode(hasTextExactly("$0")).performScrollTo().assertIsDisplayed()
            visible("Spending split").assert(hasText("$0")).performClick()
            visible("No spending")
            compose.onNodeWithTag("spendingDonut").assertDoesNotExist()
            back()
            tab("Activity").performClick()
            readOnlyTab("Activity", january.period)
            visible("No entries in January")
            compose.onNodeWithText("Market").assertDoesNotExist()

            tab("Insights").performClick()
            visible("Goals").performClick()
            goals(january.period, "$0", "0%")
            compose.onNodeWithContentDescription("Previous month").performClick()
            goals(december.period, "$45", "45%")
            back()
            readOnlyTab("Insights")
            planet("Food").assertIsSelected()
            assertEquals(listOf(december.period, january.period, december.period), requests)
            assertEquals(listOf(null, december.ownerId, december.ownerId), reads)
            assertNull(website)
        }
    }
}
