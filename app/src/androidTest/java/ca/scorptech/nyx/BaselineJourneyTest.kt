package ca.scorptech.nyx

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BaselineJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun tab(name: String) = compose.onNode(hasText(name) and hasClickAction())

    @Test
    fun pixelShellOpensBalance() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("ca.scorptech.nyx.debug", context.packageName)
        assertEquals("Nyx", context.applicationInfo.loadLabel(context.packageManager).toString())
        val balance = "Monthly balance, December 2026, $1,660"
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.waitUntil(timeoutMillis = 10_000) {
                compose.onAllNodesWithContentDescription(balance).fetchSemanticsNodes().isNotEmpty()
            }
            tab("Balance").assertIsSelected()
            val net = compose.onNodeWithContentDescription(balance).assertIsDisplayed().getUnclippedBoundsInRoot()
            val chart = compose.onNodeWithTag("balanceTrace").assertIsDisplayed().getUnclippedBoundsInRoot()
            for ((label, amount) in listOf("Income" to "+$4,200", "Expenses" to "−$2,540")) {
                val heading = compose.onNode(hasTextExactly(label)).assertIsDisplayed().getUnclippedBoundsInRoot()
                val figure = compose.onNodeWithText(amount).assertIsDisplayed().getUnclippedBoundsInRoot()
                assertTrue(net.bottom <= heading.top && heading.bottom <= figure.top && figure.bottom <= chart.top)
            }
            compose.onNodeWithText("$1,011 left").assertIsDisplayed()
            compose.onNodeWithText("Groceries").assertDoesNotExist()

            tab("Activity").performClick().assertIsSelected()
            compose.onNodeWithContentDescription(balance).assertDoesNotExist()
            compose.onNodeWithText("Thursday · Dec 24").assertIsDisplayed()
            compose.onNodeWithText("Groceries").assertIsDisplayed()
            compose.onNodeWithText("−$45").assertIsDisplayed()

            tab("Insights").performClick().assertIsSelected()
            compose.onNodeWithText("Groceries").assertDoesNotExist()
            compose.onNodeWithText("%", substring = true).assertDoesNotExist()
            compose.onNodeWithText("$1,100").assertIsDisplayed()
            compose.onNodeWithText("Spending split").assertIsDisplayed()

            tab("Balance").performClick().assertIsSelected()
            compose.onNodeWithContentDescription(balance).assertIsDisplayed()
            compose.onNodeWithText("Spending split").assertDoesNotExist()
        }
        val privacy = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra("fixture", "privacy")
        ActivityScenario.launch<MainActivity>(privacy).use {
            compose.onNodeWithText("Nyx").assertIsDisplayed()
            compose.onNodeWithContentDescription(balance).assertDoesNotExist()
            compose.onNodeWithText("Metro pass").assertDoesNotExist()
            tab("Balance").assertDoesNotExist()
        }
    }
}
