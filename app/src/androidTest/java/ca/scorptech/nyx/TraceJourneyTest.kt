package ca.scorptech.nyx

import android.content.Intent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.month.*
import java.time.YearMonth
import java.util.Locale
import kotlinx.serialization.json.*
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TraceLaunchTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun balanceFixtureKeepsFocusDuringInspection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("fixture", "balance")
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            val monthly = "Monthly balance, December 2026, $1,660.00"
            compose.waitUntil(10_000) {
                compose.onAllNodesWithContentDescription(monthly).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithContentDescription(monthly).assertIsDisplayed()
            compose.waitUntil(5_000) {
                var focused = false
                scenario.onActivity { focused = it.hasWindowFocus() }
                focused
            }
            val trace = compose.onNodeWithTag("balanceTrace")
            trace.performTouchInput { click(Offset(1f, center.y)) }
            compose.onNodeWithContentDescription("Daily balance, Dec 1, $2,100.00").assertIsDisplayed()
            compose.onNodeWithContentDescription(monthly).assertDoesNotExist()
            scenario.onActivity { assertTrue("Pinned trace lost focus", it.hasWindowFocus()) }
            trace.performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithContentDescription(monthly).assertIsDisplayed()
        }
    }
}

@RunWith(AndroidJUnit4::class)
class TraceJourneyTest {
    @get:Rule val compose = createComposeRule()

    private fun trace() = compose.onNodeWithTag("balanceTrace")

    private fun monthly(expected: String) {
        val label = "Monthly balance, $expected"
        compose.waitUntil(10_000) {
            compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(label).assertIsDisplayed()
        compose.onNodeWithContentDescription("Daily balance,", substring = true).assertDoesNotExist()
        trace().assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Monthly balance"))
    }

    private fun daily(expected: String, vararg notes: String) {
        compose.onNodeWithContentDescription("Daily balance, $expected").assertIsDisplayed()
        trace().assert(SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription, (listOf(expected) + notes).joinToString(", "),
        ))
        notes.forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    private fun navigate(label: String) {
        val actions = trace().fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { assertTrue(actions.single { it.label == label }.action()) }
    }

    @Test
    fun scrubPinAndResetBalance() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val model = MonthViewModel(1L, Fixture.fixedClock, FixtureRepository(assets))
        val example = mutableStateOf<MonthState?>(null)
        compose.setContent {
            val state = example.value ?: model.state.collectAsState().value!!
            NyxTheme {
                NyxShell(state, Locale.US, model.shell, model::step, model::refresh, signOut = {})
            }
        }
        compose.runOnIdle { model.foreground() }
        val december = "December 2026, $1,660.00"
        monthly(december)
        trace().performTouchInput {
            down(center)
            moveTo(Offset(1f, center.y))
        }
        daily("Dec 1, $2,100.00")
        trace().performTouchInput { moveTo(Offset(width - 1f, center.y)) }
        daily("Dec 24, $1,660.00")
        trace().performTouchInput { up() }
        monthly(december)
        trace().performTouchInput { click(Offset(1f, center.y)) }
        daily("Dec 1, $2,100.00")
        trace().performTouchInput { click(Offset(1f, center.y)) }
        monthly(december)
        navigate("Previous day")
        daily("Dec 24, $1,660.00")
        navigate("Previous day")
        daily("Dec 23, $1,708.20")
        compose.onNodeWithContentDescription("Previous month").performClick()
        monthly("November 2026, $1,827.59")
        compose.onNodeWithContentDescription("Next month").performClick()
        monthly(december)

        val json = Json { ignoreUnknownKeys = true }
        val examples = assets.open(Fixture.ASSET).bufferedReader().use {
            json.parseToJsonElement(it.readText()).jsonObject.getValue("examples").jsonObject
        }
        fun show(name: String) {
            val body = examples.getValue(name).jsonObject.getValue("response").jsonObject.getValue("body")
            val month = json.decodeFromJsonElement<Month>(body)
            compose.runOnIdle {
                example.value = MonthState(
                    month.ownerId, YearMonth.parse(month.period), snapshot = month, status = LoadStatus.Ready,
                )
            }
            monthly("December 2026, $455.00")
            compose.onNodeWithText("Includes", substring = true).assertDoesNotExist()
        }
        val early = "Includes +$500 from Nov 30"
        val late = "Includes −$45 from Jan 1"
        show("cross_month")
        navigate("Next day")
        daily("Dec 1, $500.00", early)
        compose.onNodeWithText(late).assertDoesNotExist()
        navigate("Next day")
        daily("Dec 2, $455.00", late)
        compose.onNodeWithText(early).assertDoesNotExist()
        navigate("Previous day")
        daily("Dec 1, $500.00", early)
        trace().performSemanticsAction(SemanticsActions.OnClick)
        monthly("December 2026, $455.00")
        show("one_point")
        trace().performSemanticsAction(SemanticsActions.OnClick)
        daily("Dec 1, $455.00", late, early)
        trace().performSemanticsAction(SemanticsActions.OnClick)
        monthly("December 2026, $455.00")
        compose.onNodeWithText("Includes", substring = true).assertDoesNotExist()
    }
}
