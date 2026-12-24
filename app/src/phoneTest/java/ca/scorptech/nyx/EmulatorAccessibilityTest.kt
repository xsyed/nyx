package ca.scorptech.nyx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.scorptech.nyx.designsystem.NyxTheme
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
internal class EmulatorAccessibilityTest : EmulatorSessionHarness(
    createEmptyComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    }),
) {
    @Composable
    override fun SessionTheme(content: @Composable () -> Unit) {
        val density = Density(LocalDensity.current.density, fontScale = 1.6f)
        CompositionLocalProvider(LocalDensity provides density) {
            NyxTheme(contrast = 1f, content = content)
        }
    }

    private fun checkDock(selected: String) {
        readOnlyTab(selected)
        compose.onAllNodes(tabs and isSelected()).assertCountEquals(1)
        for (name in listOf("Balance", "Activity", "Insights")) {
            tab(name).assertIsDisplayed().assertHasClickAction()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        }
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    // Inspect the actual text layout, even when the row groups its children for TalkBack.
    private fun legible(label: String, inActivity: Boolean = false): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        // Recent is still present in the unmerged tree when Activity is on screen.
        val matcher = if (inActivity) hasText(label) and hasAnyAncestor(hasScrollToIndexAction()) else hasText(label)
        compose.onNode(matcher, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        val layout = results.single()
        assertFalse(
            "Overflow in $label at ${layout.layoutInput.style.fontSize} in ${layout.size}, " +
                "width=${layout.didOverflowWidth}, height=${layout.didOverflowHeight}",
            layout.hasVisualOverflow,
        )
        assertEquals(1, layout.lineCount)
        assertFalse(layout.isLineEllipsized(0))
        assertEquals(label.length, layout.getLineEnd(0, visibleEnd = true))
        return layout
    }

    @Test fun readOnlyAccessibility() {
        val stream = snapshot("stream")
        session(date = LocalDate.parse(stream.today), respond = { _, _, _ -> stream }) {
            unlock()
            checkDock("Balance")
            val monthly = compose.onNodeWithContentDescription("Monthly balance, December 2026, $1,660")
            val bounds = monthly.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val profile = compose.onNodeWithContentDescription("Account").assertIsDisplayed()
                .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            assertTrue(bounds.width > 0 && bounds.right <= profile.fetchSemanticsNode().boundsInRoot.left)

            val trace = compose.onNodeWithContentDescription("Daily balances, December 2026")
            trace.performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithContentDescription("Daily balance, Dec 24, $1,660").assertIsDisplayed()
            val actions = trace.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            compose.runOnIdle { assertTrue(actions.single { it.label == "Previous day" }.action()) }
            compose.onNodeWithContentDescription("Daily balance, Dec 23, $1,708").assertIsDisplayed()
            trace.performSemanticsAction(SemanticsActions.OnClick)
            monthly.assertIsDisplayed()
            val expenses = legible("Expenses")
            assertEquals(1.6f, expenses.layoutInput.density.fontScale, 0.01f)
            assertEquals(Color.White, expenses.layoutInput.style.color)
            legible("+$4,200")
            legible("−$2,540")
            visible("Metro pass").assertHasNoClickAction()

            tab("Activity").performClick()
            checkDock("Activity")
            compose.onNodeWithText("Thursday · Dec 24").assertIsDisplayed()
                .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            compose.onNode(hasText("Metro pass") and hasText("Transport") and hasText("−$28"))
                .assertIsDisplayed().assertHasNoClickAction()
            legible("−$28", inActivity = true)
            legible("+$25", inActivity = true)

            tab("Insights").performClick()
            checkDock("Insights")
            compose.onNode(hasContentDescription("Housing") and isSelected()).assertIsDisplayed()
            compose.onNodeWithText("%", substring = true).assertDoesNotExist()
            legible("$1,100")
            compose.onNodeWithTag("categoryRail").performScrollToNode(hasContentDescription("Food"))
            compose.mainClock.autoAdvance = false
            try {
                compose.onNode(hasContentDescription("Food") and hasClickAction())
                    .performSemanticsAction(SemanticsActions.OnClick)
                // Disabled motion skips the 330 ms planet exit.
                compose.mainClock.advanceTimeBy(96)
                compose.onNodeWithTag("sphere-Housing").assertDoesNotExist()
                compose.onNodeWithTag("sphere-Food").assertIsDisplayed()
                compose.onNodeWithText("$520").assertIsDisplayed()
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.onNode(hasContentDescription("Food") and isSelected()).assertIsDisplayed()
            assertEquals(listOf<Long?>(null), reads)
        }
    }
}
