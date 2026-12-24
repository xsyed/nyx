package ca.scorptech.nyx

import androidx.compose.runtime.collectAsState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.feature.insights.PlanetTextures
import ca.scorptech.nyx.feature.insights.studies
import ca.scorptech.nyx.month.*
import kotlinx.coroutines.runBlocking
import java.util.Locale
import java.time.YearMonth
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
    fun balanceWarmsOnlySelectedPlanetAndInsightsStartsInPlace() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val month = Fixture.load("housing", context.assets.open(Fixture.ASSET).bufferedReader().use { it.readText() }).month
        val shell = ShellState(Tab.Balance)
        shell.insights.accept(month.spending)
        val ready = MonthState(month.ownerId, YearMonth.parse(month.period), snapshot = month,
            direction = 1, status = LoadStatus.Ready)
        val housing = studies.single { it.name == "Housing" }
        val food = studies.single { it.name == "Food" }
        // Evict prior tests' textures from the three-slot cache.
        runBlocking {
            for (name in listOf("Travel", "Transport", "Other")) {
                PlanetTextures.load(context.resources, studies.single { it.name == name })
            }
        }
        assertNull(PlanetTextures.peek(housing))
        compose.setContent {
            NyxTheme { NyxShell(ready, Locale.US, shell, step = {}, refresh = {}, signOut = {}) }
        }
        awaitText("Recent")
        compose.waitUntil(10_000) { PlanetTextures.peek(housing) != null }
        val prepared = checkNotNull(PlanetTextures.peek(housing))
        assertNull(PlanetTextures.peek(food))
        compose.onNodeWithTag("planetScene").assertDoesNotExist()
        compose.mainClock.autoAdvance = false
        try {
            compose.onNodeWithText("Insights").performSemanticsAction(SemanticsActions.OnClick)
            compose.mainClock.advanceTimeBy(240)
            val scene = compose.onNodeWithTag("planetScene").fetchSemanticsNode().boundsInRoot
            val art = compose.onNodeWithTag("sphere-Housing").fetchSemanticsNode().boundsInRoot
            assertTrue(art.width > 0f && kotlin.math.abs(scene.left - art.left) < 1f)
            assertSame(prepared, PlanetTextures.peek(housing))
        } finally {
            compose.mainClock.autoAdvance = true
        }
        planet("Housing").assertIsSelected()
    }

    @Test
    fun rankedCustomPlanetsStayVisibleWhilePreviewRefreshes() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val base = Fixture.load("housing", assets.open(Fixture.ASSET).bufferedReader().use { it.readText() }).month
        val custom = Category(101, "Art supplies")
        val food = Category(102, "Food")
        val spending = Spending(15000, listOf(Bucket(food, 2000), Bucket(null, 3000), Bucket(custom, 10000)))
        val snapshot = base.copy(spending = spending)
        val shell = ShellState(Tab.Insights)
        shell.insights.registerArtwork(spending)
        val preview = MonthState(snapshot.ownerId, YearMonth.parse(snapshot.period), snapshot = snapshot,
            direction = -1, status = LoadStatus.Loading)
        compose.setContent {
            NyxTheme { NyxShell(preview, Locale.US, shell, step = {}, refresh = {}, signOut = {}) }
        }
        compose.onNodeWithContentDescription("Refreshing month").assertExists()
        compose.onNodeWithText("Loading…").assertDoesNotExist()
        planet("Art supplies").assertIsDisplayed().assertIsSelected()
        val left = planet("Art supplies").fetchSemanticsNode().boundsInRoot.left
        val middle = planet("Uncategorized").fetchSemanticsNode().boundsInRoot.left
        assertTrue(left < middle && middle < planet("Food").fetchSemanticsNode().boundsInRoot.left)
        planet("Uncategorized").performClick()
        awaitText("$30")
        compose.onNodeWithText("All").performClick()
        awaitText("Search 3 categories")
        fun top(name: String, amount: String) = compose.onNode(hasText(name) and hasText(amount))
            .fetchSemanticsNode().boundsInRoot.top
        val uncategorized = top("Uncategorized", "$30")
        assertTrue(top("Art supplies", "$100") < uncategorized && uncategorized < top("Food", "$20"))
    }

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
        awaitText("$1,100")
        compose.onNodeWithText("%", substring = true).assertDoesNotExist()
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
        awaitText("$205")
        compose.onNodeWithText("$520").assertDoesNotExist()
        compose.onNodeWithText("%", substring = true).assertDoesNotExist()
        compose.onNodeWithContentDescription("Previous month").performClick()
        awaitText("$0")
        planet("Travel").assertIsSelected()
        compose.onNodeWithText("November 2026").assertIsDisplayed()
        compose.onNodeWithText("%", substring = true).assertDoesNotExist()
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
            awaitText("Flight to Lisbon")
            compose.onNodeWithText("%", substring = true).assertDoesNotExist()
            compose.onNodeWithTag("spendingBack").assertTextEquals(origin)
            compose.onNodeWithText("$205").assertIsDisplayed()
            compose.onNodeWithText("Flight to Lisbon").assertIsDisplayed().assert(hasText("−$205"))
            compose.onNodeWithText("Metro pass").assertDoesNotExist()
            compose.onNodeWithText("Cashback").assertDoesNotExist()
        }
        awaitText("$1,100")
        planet("Travel").performClick()
        awaitText("$205")
        compose.onNodeWithText("View entries").performClick()
        travel("Insights")
        compose.onNodeWithText("Flight to Lisbon").performClick()
        awaitText("Edit entry")
        compose.onNodeWithText("Close").performScrollTo().performClick()
        travel("Insights")
        compose.onNodeWithTag("spendingBack").performClick()
        awaitText("View entries")
        compose.onNodeWithText("$205").assertIsDisplayed()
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
        awaitText("No spending")
        compose.onNodeWithText("$0").assertIsDisplayed()
        compose.onNodeWithText("%", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Flight to Lisbon").assertDoesNotExist()
        compose.onNodeWithText("Cash purchase").assertDoesNotExist()
        compose.onNodeWithTag("spendingBack").performClick()
        compose.onNodeWithText("Uncategorized").performClick()
        awaitText("Cash purchase")
        compose.onNodeWithText("$9").assertIsDisplayed()
        compose.onNodeWithText("%", substring = true).assertDoesNotExist()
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
