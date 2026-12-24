package ca.scorptech.nyx

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import ca.scorptech.nyx.month.Day
import ca.scorptech.nyx.month.Month
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
internal class EmulatorPrivacyTest : EmulatorSessionHarness() {
    private fun noStreamData() {
        compose.onNodeWithText("Metro pass").assertDoesNotExist()
        compose.onNodeWithText("Paycheck").assertDoesNotExist()
        compose.onNodeWithText(format.money(110000L)).assertDoesNotExist()
        compose.onNodeWithContentDescription("Housing").assertDoesNotExist()
        compose.onNodeWithContentDescription(format.money(166000L, true), substring = true).assertDoesNotExist()
    }

    @Test fun readOnlyPrivacyAndRecovery() {
        val stream = snapshot("stream")
        val day = LocalDate.parse(stream.today)
        val example = read(today)
        val other = example.copy(
            today = stream.today,
            summary = example.summary.copy(daily = stream.summary.daily.map { Day(it.date, example.summary.net) }),
        )
        assertNotEquals(stream.ownerId, other.ownerId)
        val last = hasText("Paycheck") and hasText("+" + format.money(210000L, true))
        val stale = compose.onNodeWithText("Out of date. Check your connection.")
        var reply: suspend () -> Month = { stream }
        lateinit var late: Continuation<Month>
        lateinit var fresh: Continuation<Month>
        disconnectConfirmed = true
        session(date = day, respond = { _, period, date ->
            assertEquals(YearMonth.from(day), period)
            assertEquals(day, date)
            reply()
        }) { scenario ->
            hidden()
            unlock()
            balance(166000L)
            tab("Activity").performClick()
            readOnlyTab("Activity")
            compose.onNodeWithText("Thursday · Dec 24").assertIsDisplayed()
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(last)
            val before = compose.onNode(last).assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue(before.bottom <= tab("Activity").getUnclippedBoundsInRoot().top)

            // Hold a refresh across the lock and a later change of grant, even after cancellation.
            compose.runOnIdle { reply = { suspendCoroutine { late = it } } }
            background(scenario, 299_000L)
            readOnlyTab("Activity")
            compose.onNode(last).assertIsDisplayed()
            background(scenario, 300_000L)
            visible("Unlock Nyx")
            hidden()
            noStreamData()
            assertEquals(listOf(null, stream.ownerId), reads)
            compose.runOnIdle { reply = { stream } }
            unlock()
            readOnlyTab("Activity")
            assertEquals(before, compose.onNode(last).assertIsDisplayed().getUnclippedBoundsInRoot())

            tab("Insights").performClick()
            readOnlyTab("Insights")
            visible(format.money(110000L))
            compose.runOnIdle { reply = { throw IOException() } }
            background(scenario, 1_000L)
            readOnlyTab("Insights")
            stale.assertIsDisplayed()
            visible("Spending split").assert(hasText(format.money(254000L)))
            compose.runOnIdle { reply = { stream } }
            compose.onNodeWithText("Retry").assertIsDisplayed().performClick()
            stale.assertDoesNotExist()
            readOnlyTab("Insights")
            visible(format.money(110000L))
            assertEquals(5, reads.size)

            compose.runOnIdle { reply = { throw BalanceDenied() } }
            background(scenario, 1_000L)
            visible("Access to Balance was denied.")
            hidden()
            noStreamData()
            stale.assertDoesNotExist()
            assertTrue(account.hasGrant)
            compose.runOnIdle { reply = { stream } }
            visible("Retry").performClick()
            readOnlyTab("Insights")
            visible(format.money(110000L))

            compose.runOnIdle { reply = { throw SignInRequired() } }
            background(scenario, 1_000L)
            visible("Access ended. Sign in again.")
            hidden()
            noStreamData()
            assertFalse(account.hasGrant)
            compose.runOnIdle {
                browserReturn = Intent()
                reply = { suspendCoroutine { fresh = it } }
            }
            visible("Sign in with browser").performClick()
            hidden()
            noStreamData()
            assertEquals(listOf<Long?>(null) + List(7) { stream.ownerId } + listOf(null), reads)
            compose.runOnIdle { fresh.resume(other) }
            readOnlyTab("Balance")
            balance(77000L)
            noStreamData()
            compose.runOnIdle { late.resume(stream) }
            balance(77000L)
            tab("Activity").performClick()
            readOnlyTab("Activity")
            compose.onNodeWithText("Example expense").assertIsDisplayed()
            noStreamData()
            assertNull(website)
        }
    }
}
