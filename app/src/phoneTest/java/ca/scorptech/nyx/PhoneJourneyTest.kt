package ca.scorptech.nyx

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.designsystem.DisplayFormat
import java.time.YearMonth
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// Run each method in a separate instrumentation process, sign-in first, under supervision, on the synthetic staging identity only.
// The browser challenge and system unlock are completed by the device owner.
@RunWith(AndroidJUnit4::class)
class PhoneJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun awaitControl(label: String) {
        compose.waitUntil(15_000) { compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
    }

    private fun awaitBalance() {
        val locale = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration.locales[0]
        val format = DisplayFormat(locale)
        val label = "Monthly balance, ${format.month(YearMonth.now().toString())}, ${format.money(77000, true)}"
        compose.waitUntil(240_000) {
            compose.onAllNodesWithContentDescription(label).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(label).assertIsDisplayed()
    }

    @Test fun verifiedReturnDisplaysMonthNet() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitControl("Sign in with browser")
            compose.onNodeWithText("Sign in with browser").performClick()
            awaitBalance()
            compose.onNodeWithText("Refresh").performScrollTo().performClick()
            awaitControl("Refresh")
        }
    }

    @Test fun privacyCoverPrecedesFinancialContent() {
        ActivityScenario.launch(MainActivity::class.java).use {
            awaitControl("Unlock Nyx")
            compose.onNodeWithContentDescription("Monthly balance", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Unlock Nyx").performClick()
            awaitBalance()
        }
    }
}
