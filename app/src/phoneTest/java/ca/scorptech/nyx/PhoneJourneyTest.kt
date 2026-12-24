package ca.scorptech.nyx

import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.designsystem.DisplayFormat
import java.time.YearMonth
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Supervised staging only. Run cancellation, sign-in and cold unlock in separate instrumentation processes.
// The browser challenge and system unlock are completed by the device owner.
@RunWith(AndroidJUnit4::class)
class PhoneJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Before fun onlySupervisedStaging() {
        assumeTrue(InstrumentationRegistry.getInstrumentation().targetContext.packageName == "ca.scorptech.nyx.staging")
    }

    private fun awaitControl(label: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes(false).isNotEmpty() }
        compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
    }

    private fun awaitRefresh(refresh: Boolean = false) {
        compose.onNodeWithContentDescription("Account").performScrollTo().performClick()
        val ready = hasText("Refresh") and isEnabled()
        compose.waitUntil(15_000) { compose.onAllNodes(ready).fetchSemanticsNodes(false).isNotEmpty() }
        val action = compose.onNode(ready).assertIsDisplayed()
        if (refresh) action.performClick()
        else InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.onNodeWithText("Refresh").assertDoesNotExist()
        if (!refresh) compose.onNodeWithText("Out of date. Check your connection.").assertDoesNotExist()
    }

    private fun awaitBalance(timeout: Long = 240_000) {
        val locale = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]
        val format = DisplayFormat(locale)
        val label = "Monthly balance, ${format.month(YearMonth.now().toString())}, ${format.money(77000)}"
        // The external browser can temporarily leave the app without a Compose root.
        compose.waitUntil(timeout) {
            compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes(false).isNotEmpty()
        }
        compose.onNodeWithContentDescription(label).assertIsDisplayed()
    }

    @Test fun verifiedReturnDisplaysMonthNet() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitControl("Sign in with browser")
            compose.onNodeWithText("Sign in with browser").performClick()
            awaitBalance()
            awaitRefresh(refresh = true)
            awaitRefresh()
            awaitBalance(15_000)
        }
    }

    @Test fun privacyCoverPrecedesFinancialContent() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitControl("Unlock Nyx")
            compose.onNodeWithText("Unlock Nyx").assertIsNotEnabled()
            compose.onNodeWithContentDescription("Monthly balance", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Income", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Expenses", substring = true).assertDoesNotExist()
            it.recreate()
            awaitControl("Unlock Nyx")
            compose.onNodeWithContentDescription("Monthly balance", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Unlock Nyx").assertIsNotEnabled()
            awaitBalance()
        }
    }

    @Test fun browserCancellationReturnsSignedOut() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitControl("Sign in with browser")
            compose.onNodeWithText("Sign in with browser").performClick()
            val notice = "Sign-in didn’t finish. Try again."
            compose.waitUntil(120_000) { compose.onAllNodesWithText(notice).fetchSemanticsNodes(false).isNotEmpty() }
            awaitControl("Sign in with browser")
            compose.onNodeWithText("Unlock Nyx").assertDoesNotExist()
            compose.onNodeWithContentDescription("Monthly balance", substring = true).assertDoesNotExist()
            it.recreate()
            awaitControl("Sign in with browser")
        }
    }

    @Test fun realTimeLockBoundaryAfterFreshSignIn() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            awaitControl("Sign in with browser")
            compose.onNodeWithText("Sign in with browser").performClick()
            awaitBalance()
            awaitRefresh()
            scenario.recreate()
            awaitBalance(15_000)
            awaitRefresh()

            returnAfter(scenario, 299_000)
            awaitBalance(15_000)
            awaitRefresh()
            returnAfter(scenario, 300_000)
            awaitControl("Unlock Nyx")
            compose.onNodeWithContentDescription("Monthly balance", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Income", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Expenses", substring = true).assertDoesNotExist()
        }
    }

    private fun returnAfter(scenario: ActivityScenario<MainActivity>, duration: Long) {
        val transitions = CopyOnWriteArrayList<Pair<Lifecycle.Event, Long>>()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_RESUME) {
                transitions.add(event to SystemClock.elapsedRealtime())
            }
        }
        lateinit var original: MainActivity
        scenario.onActivity {
            original = it
            it.lifecycle.addObserver(observer)
            transitions.clear() // Ignore the initial synchronization to RESUMED.
        }
        scenario.moveToState(Lifecycle.State.CREATED)
        val pause = transitions.single()
        check(pause.first == Lifecycle.Event.ON_PAUSE)
        // Allow for observer ordering while staying within the requested second.
        val end = pause.second + duration + 200L
        while (true) {
            val left = end - SystemClock.elapsedRealtime()
            if (left <= 0) break
            Thread.sleep(minOf(1_000L, left))
        }
        scenario.moveToState(Lifecycle.State.RESUMED)
        scenario.onActivity {
            check(it === original) { "Activity changed during the timed interval" }
            it.lifecycle.removeObserver(observer)
        }
        check(transitions.map { it.first } == listOf(Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_RESUME))
        val away = transitions.last().second - pause.second
        check(away in duration until (duration + 1_000L)) { "Inconclusive pause duration: $away ms" }
    }
}
