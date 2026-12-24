package ca.scorptech.nyx

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.designsystem.SkyMotion
import ca.scorptech.nyx.month.*
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class RegressionAccessibilityTest {
    private val motion = object : MotionDurationScale {
        override var scaleFactor by mutableFloatStateOf(0f)
    }
    @get:Rule val compose = createComposeRule(effectContext = motion)

    private fun layout(label: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    @Test
    fun housingStartsWithoutBalanceUnderneath() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val fixture = Fixture.load("housing", assets.open(Fixture.ASSET).bufferedReader().use { it.readText() })
        val month = fixture.month
        val state = MonthState(month.ownerId, YearMonth.parse(month.period),
            snapshot = month, status = LoadStatus.Ready)
        val shell = ShellState(requireNotNull(fixture.start))
        // Register the category artwork as MonthViewModel does before publishing a ready month.
        shell.insights.accept(month.spending)
        // Supply an already loaded month so a loading screen cannot mask the first destination.
        compose.mainClock.autoAdvance = false
        try {
            compose.setContent {
                NyxTheme { NyxShell(state, Locale.US, shell, step = {}, refresh = {}, signOut = {}) }
            }
            repeat(3) {
                compose.onNodeWithTag("balanceTrace").assertDoesNotExist()
                compose.onNodeWithText("Recent").assertDoesNotExist()
                compose.mainClock.advanceTimeByFrame()
            }
        } finally {
            compose.mainClock.autoAdvance = true
        }
        compose.onNodeWithTag("sphere-Housing").assertIsDisplayed()
        compose.onNodeWithText("December 2026").assertIsDisplayed()
        compose.onNodeWithText("Spending split").performScrollTo().performClick()
        compose.onNodeWithTag("spendingDonut").assertIsDisplayed()
        compose.onNodeWithTag("spendingBack").performClick()
        compose.onNodeWithText("Budgets").performScrollTo().performClick()
        compose.onNodeWithTag("budgetBack").assertTextEquals("Insights")
    }

    @Test
    fun enlargedHighContrastBalanceProtectsOwnerData() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val base = Fixture.load(null, assets.open(Fixture.ASSET).bufferedReader().use { it.readText() }).month
        val extra = Entry(13000, "synthetic", "2026-12-01", "Large purchase", "expense",
            9_999_999_999L - base.summary.expenses, null, base.period)
        val first = base.recalculate(base.entries + extra)
        val second = base.copy(ownerId = 2L).recalculate(emptyList())
        val repository = MonthRepository { owner, _, _ -> if (owner == 1L) first else second }
        val model = MonthViewModel(1L, Fixture.fixedClock, repository)
        compose.setContent {
            val state = model.state.collectAsState().value!!
            val density = Density(LocalDensity.current.density, fontScale = 1.6f)
            CompositionLocalProvider(LocalDensity provides density) {
                NyxTheme(contrast = 1f) {
                    NyxShell(state, Locale.US, model.shell, model::step, model::refresh, signOut = {})
                }
            }
        }
        compose.runOnIdle { model.foreground() }
        val balance = compose.onNodeWithContentDescription("Monthly balance, December 2026, -$99,995,799.99")
        val bounds = balance.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val profile = compose.onNodeWithContentDescription("Account")
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        assertTrue(bounds.width > 0 && bounds.right <= profile.fetchSemanticsNode().boundsInRoot.left)
        compose.onNodeWithTag("balanceTrace").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithContentDescription("Daily balance, Dec 24, -$99,995,799.99").assertIsDisplayed()
        val label = layout("Expenses")
        assertEquals(1.6f, label.layoutInput.density.fontScale, 0.01f)
        assertEquals(Color.White, label.layoutInput.style.color)
        val total = "−$99,999,999.99"
        val amount = layout(total)
        assertFalse(
            "Expenses overflow at ${amount.layoutInput.style.fontSize} in ${amount.size}, " +
                "width=${amount.didOverflowWidth}, height=${amount.didOverflowHeight}",
            amount.hasVisualOverflow,
        )
        assertEquals(1, amount.lineCount)
        assertFalse(amount.isLineEllipsized(0))
        assertEquals(total.length, amount.getLineEnd(0, visibleEnd = true))
        compose.onNodeWithText("Recent").performScrollTo().performClick()
        compose.onNodeWithText("Metro pass").performClick()
        compose.onNodeWithContentDescription("Description").performTextReplacement("First owner draft")
        compose.onNodeWithContentDescription("Description").assert(hasText("First owner draft"))
        compose.runOnIdle { model.changeOwner(2L) }
        compose.onNodeWithContentDescription("Monthly balance, December 2026, $0.00").assertIsDisplayed()
        compose.onNodeWithText("First owner draft").assertDoesNotExist()
        compose.onNodeWithText("Edit entry").assertDoesNotExist()
        compose.onNodeWithText("Metro pass").assertDoesNotExist()
        compose.onNodeWithText(total).assertDoesNotExist()
    }

    @Test
    fun disabledMotionSwitchesPlanetsAndSkipsPendingMonth() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val fixtures = FixtureRepository(assets)
        val november = CompletableDeferred<Unit>()
        val model = MonthViewModel(1L, Fixture.fixedClock, MonthRepository { owner, period, today ->
            if (period.monthValue == 11) november.await()
            fixtures.read(owner, period, today)
        })
        compose.setContent {
            val state = model.state.collectAsState().value!!
            NyxTheme { NyxShell(state, Locale.US, model.shell, model::step, model::refresh, signOut = {}) }
        }
        compose.runOnIdle { model.foreground() }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Recent").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Insights").performClick()
        compose.onNodeWithTag("sphere-Housing").assertIsDisplayed()
        compose.onNodeWithTag("categoryRail").performScrollToNode(hasContentDescription("Food"))
        compose.mainClock.autoAdvance = false
        try {
            compose.onNode(hasContentDescription("Food") and hasClickAction())
                .performSemanticsAction(SemanticsActions.OnClick)
            // Well inside the normal 330 ms exit, only the final world should remain.
            compose.mainClock.advanceTimeBy(96)
            compose.onNodeWithTag("sphere-Housing").assertDoesNotExist()
            compose.onNodeWithTag("sphere-Food").assertIsDisplayed()
            compose.onNodeWithText("$520").assertIsDisplayed()
        } finally {
            compose.mainClock.autoAdvance = true
        }
        val previous = compose.onNodeWithContentDescription("Previous month")
        try {
            previous.performClick()
            compose.onNodeWithText("November 2026").assertIsDisplayed()
            compose.onNodeWithText("Loading…").assertIsDisplayed()
            compose.onNodeWithText("$520").assertDoesNotExist()
            previous.performClick()
        } finally {
            november.complete(Unit)
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("$613.60").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("October 2026").assertIsDisplayed()
        compose.onNodeWithText("$613.60").assertIsDisplayed()
        compose.onNode(hasContentDescription("Food") and isSelected()).assertIsDisplayed()
        compose.onNodeWithText("$598.01").assertDoesNotExist()
        previous.assertIsNotEnabled()
    }

    @Test
    fun ambientClockStopsWhenClippedPausedOrDisabled() {
        val owner = object : LifecycleOwner {
            override val lifecycle = LifecycleRegistry(this)
        }
        compose.runOnUiThread {
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
            motion.scaleFactor = 1f
        }
        var clock: State<Float>? = null
        compose.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                val sky = remember { SkyMotion() }
                val phase = sky.phase(34_000)
                SideEffect { clock = phase }
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.height(160.dp).verticalScroll(rememberScrollState())) {
                        Spacer(Modifier.size(120.dp).then(sky.trackVisibility).testTag("sky"))
                        Spacer(Modifier.height(240.dp))
                        Spacer(Modifier.size(120.dp).testTag("bottom"))
                    }
                }
            }
        }
        compose.runOnIdle { assertNotNull(clock) }
        compose.onNodeWithTag("bottom").performScrollTo()
        compose.runOnIdle { assertNull(clock) }
        compose.onNodeWithTag("sky").performScrollTo()
        compose.runOnIdle {
            assertNotNull(clock)
            owner.lifecycle.currentState = Lifecycle.State.STARTED
        }
        compose.runOnIdle {
            assertNull(clock)
            owner.lifecycle.currentState = Lifecycle.State.RESUMED
        }
        compose.runOnIdle {
            assertNotNull(clock)
            motion.scaleFactor = 0f
        }
        compose.runOnIdle { assertNull(clock) }
    }
}
