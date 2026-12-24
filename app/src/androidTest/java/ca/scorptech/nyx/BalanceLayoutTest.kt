package ca.scorptech.nyx

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.month.LoadStatus
import ca.scorptech.nyx.month.MonthState
import java.time.YearMonth
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BalanceLayoutTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun largeNegativeBalanceLeavesAccountReachable() {
        val source = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .targetContext.assets.open(Fixture.ASSET).bufferedReader().use { it.readText() }
        val base = Fixture.load("balance", source).month
        val state = MonthState(
            base.ownerId, YearMonth.parse(base.period),
            snapshot = base.copy(summary = base.summary.copy(net = -9_999_999_999L)),
            status = LoadStatus.Ready,
        )
        val shell = ShellState(Tab.Balance)
        compose.setContent {
            NyxTheme { NyxShell(state, Locale.US, shell, step = {}, refresh = {}, signOut = {}) }
        }
        val amount = compose.onNodeWithContentDescription("Monthly balance, December 2026, -$99,999,999.99")
            .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val profile = compose.onNodeWithContentDescription("Account")
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
        assertTrue(amount.right <= profile.fetchSemanticsNode().boundsInRoot.left)
        profile.performClick()
        compose.onNodeWithText("Sign out").assertIsDisplayed()
    }
}
