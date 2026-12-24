package ca.scorptech.nyx

import android.content.Intent
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.access.PhoneAccess
import ca.scorptech.nyx.designsystem.DisplayFormat
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.designsystem.PrivacyCover
import ca.scorptech.nyx.month.*
import java.io.IOException
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// The emulator exercises the real screen and lifecycle. Only this test APK supplies the clock and outcomes.
@RunWith(AndroidJUnit4::class)
class EmulatorSessionTest {
    @get:Rule val compose = createEmptyComposeRule()

    private val today = LocalDate.of(2026, 12, 1)
    private var elapsed = 0L
    private var allowUnlock = false
    private var prompts = 0
    private var canceledReturns = 0
    private var website: Intent? = null
    private lateinit var format: DisplayFormat
    private val reads = mutableListOf<Long?>()
    private enum class Outcome { Loaded, Offline, Denied, Empty }
    private var outcome = Outcome.Loaded
    private var expenses = 23000L
    private var disconnectConfirmed = false
    private val tabs = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    private val account = object : PhoneAccess {
        override var hasGrant = true
        override fun signIn(launch: (Intent) -> Unit) = launch(Intent())
        override suspend fun complete(data: Intent?): Boolean {
            assertNull(data)
            canceledReturns++
            return false
        }
        override suspend fun signOut(): Boolean {
            hasGrant = false
            return disconnectConfirmed
        }
        override fun close() = Unit
    }

    @Before fun onlyIsolatedEmulator() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        assumeTrue(target.packageName == "ca.scorptech.nyx.staging.emulator")
        assertEquals("https://nyx-emulator.invalid", BuildConfig.NYX_ORIGIN)
        format = DisplayFormat(target.resources.configuration.locales[0])
    }

    private fun snapshot(example: String): Month {
        val json = Json { ignoreUnknownKeys = true }
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val wire = assets.open("mobile-v1.json").bufferedReader().use { it.readText() }
        val examples = json.parseToJsonElement(wire).jsonObject.getValue("examples").jsonObject
        val response = examples.getValue(example).jsonObject.getValue("response").jsonObject
        return json.decodeFromJsonElement<Month>(response.getValue("body"))
    }

    private fun read(date: LocalDate): Month {
        assertEquals(today, date)
        when (outcome) {
            Outcome.Offline -> throw IOException()
            Outcome.Denied -> throw BalanceDenied()
            else -> Unit
        }
        val empty = outcome == Outcome.Empty
        val income = if (empty) 0L else 100000L
        val spent = if (empty) 0L else expenses
        val net = income - spent
        val period = "2026-12"
        val rows = if (empty) emptyList() else listOf(
            Entry(1, "v1", date.toString(), "Example pay", "income", income, null, period),
            Entry(2, "v1", date.toString(), "Example expense", "expense", spent, null, period),
        )
        return Month(
            7L, period, date.toString(), period, period,
            Summary(income, spent, net, listOf(Day(date.toString(), net))),
            rows, Spending(spent, emptyList()), Budgets(0, 0, 0),
        )
    }

    private fun session(
        date: LocalDate = today,
        respond: suspend (Long?, YearMonth, LocalDate) -> Month = { _, period, day ->
            assertEquals(YearMonth.from(today), period)
            read(day)
        },
        test: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
                val model = PhoneModel(account, { owner, period, day ->
                    reads += owner
                    respond(owner, period, day)
                }, { elapsed }, { date })
                activity.setContent {
                    NyxTheme {
                        activity.SessionScreen(
                            model,
                            launchBrowser = { model.complete(null) },
                            requestUnlock = { result -> prompts++; result(allowUnlock) },
                            openWebsite = { website = it },
                        )
                        if (activity.covered) PrivacyCover()
                    }
                }
            }
            visible("Unlock Nyx")
            test(scenario)
        }
    }

    private fun visible(label: String) =
        compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()

    private fun hidden() {
        compose.onAllNodes(tabs).assertCountEquals(0)
        compose.onNodeWithContentDescription("Monthly balance", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("balanceTrace").assertDoesNotExist()
        compose.onNodeWithText("Income", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Expenses", substring = true).assertDoesNotExist()
    }

    private fun openAccount() {
        compose.onNodeWithContentDescription("Account").performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Refresh").assertIsDisplayed()
        compose.onNodeWithText("Sign out").assertIsDisplayed()
    }

    private fun tab(name: String) = compose.onNode(tabs and hasText(name))

    private fun readOnlyTab(name: String, period: String = "2026-12") {
        compose.onAllNodes(tabs).assertCountEquals(3)
        tab(name).assertIsSelected()
        compose.onNodeWithText(format.month(period)).assertIsDisplayed()
        compose.onNodeWithContentDescription("Add entry").assertDoesNotExist()
        compose.onNodeWithText("Add entry").assertDoesNotExist()
        compose.onNodeWithText("Edit entry").assertDoesNotExist()
        compose.onNodeWithText("Sign out").assertDoesNotExist()
    }

    private fun back() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    private fun balance(net: Long, period: String = "2026-12") {
        val label = "Monthly balance, ${format.month(period)}, ${format.money(net, true)}"
        compose.onNodeWithContentDescription(label).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("balanceTrace").assertExists()
        compose.onNodeWithText("Unlock Nyx").assertDoesNotExist()
    }

    private fun unlock() {
        compose.runOnIdle { allowUnlock = true }
        visible("Unlock Nyx").performClick()
    }

    private fun background(scenario: ActivityScenario<MainActivity>, duration: Long) {
        lateinit var initial: MainActivity
        scenario.onActivity { initial = it }
        scenario.moveToState(Lifecycle.State.CREATED)
        scenario.onActivity {
            assertTrue(it.covered)
            elapsed += duration
        }
        scenario.moveToState(Lifecycle.State.RESUMED)
        scenario.onActivity { assertSame(initial, it) }
    }

    @Test fun unlockToReadOnlyTabs() {
        val stream = snapshot("stream")
        val day = LocalDate.of(2026, 12, 24)
        disconnectConfirmed = true
        session(date = day, respond = { owner, period, today ->
            assertNull(owner)
            assertEquals(YearMonth.from(day), period)
            assertEquals(day, today)
            stream
        }) {
            hidden()
            assertTrue(reads.isEmpty())
            unlock()
            balance(166000L)
            readOnlyTab("Balance")
            visible("Metro pass").assertHasNoClickAction().performTouchInput { click() }
            compose.onNodeWithText("Edit entry").assertDoesNotExist()
            openAccount()
            back()
            compose.onNodeWithText("Sign out").assertDoesNotExist()

            tab("Activity").performClick()
            readOnlyTab("Activity")
            compose.onNode(hasText("Metro pass") and hasText("−" + format.money(2800L, true)))
                .assertIsDisplayed().assertHasNoClickAction()
            compose.onNode(hasText("Groceries") and hasText("−" + format.money(4520L, true)))
                .assertIsDisplayed().assertHasNoClickAction().performTouchInput { click() }
            compose.onNodeWithText("Edit entry").assertDoesNotExist()

            tab("Insights").performClick()
            readOnlyTab("Insights")
            visible(format.money(110000L))
            visible("Spending split").assert(hasText(format.money(254000L)))
            back()
            balance(166000L)
            readOnlyTab("Balance")
            assertEquals(listOf<Long?>(null), reads)

            openAccount()
            compose.onNodeWithText("Sign out").performClick()
            visible("Sign in with browser")
            hidden()
            compose.onNodeWithText("Metro pass").assertDoesNotExist()
            compose.onNodeWithContentDescription("Account").assertDoesNotExist()
            compose.onNodeWithText("Disconnect on the website").assertDoesNotExist()
            assertFalse(account.hasGrant)
            assertNull(website)
            assertEquals(1, reads.size)
        }
    }

    @Test fun browseReadOnlyActivity() {
        val point = snapshot("one_point")
        // Three matching unassigned imports leave the daily and monthly totals unchanged.
        val imports = (300L downTo 298L).map { id ->
            point.entries.first().copy(
                id = id, date = "2026-11-30", description = "Pending import",
                direction = "unassigned", category = null, amount = 1250L,
            )
        }
        val closing = point.summary.daily.single()
        val adjusted = closing.copy(adjustedEntryIds = closing.adjustedEntryIds + imports.map { it.id })
        val december = point.copy(
            summary = point.summary.copy(daily = listOf(adjusted)),
            entries = point.entries + imports, possibleDuplicateCount = 2,
        )
        val next = YearMonth.from(today).plusMonths(1)
        val absent = snapshot("absent_month")
        val january = absent.copy(
            today = today.toString(),
            summary = absent.summary.copy(daily = (1..next.lengthOfMonth()).map { Day(next.atDay(it).toString(), 0L) }),
        )
        val requested = mutableListOf<String>()
        val market = hasText("Market") and hasText("−" + format.money(4500L, true)) and
            hasText("Jan 1, 2027 · Assigned to December 2026", substring = true)
        val pay = hasText("Early pay") and hasText("+" + format.money(50000L, true)) and
            hasText("Nov 30, 2026 · Assigned to December 2026", substring = true)
        session(respond = { _, period, day ->
            assertEquals(today, day)
            requested += period.toString()
            when (period.toString()) {
                december.period -> december
                january.period -> if (outcome == Outcome.Offline) throw IOException() else january
                else -> error("Unexpected period")
            }
        }) {
            unlock()
            balance(45500L)
            readOnlyTab("Balance")
            compose.onNodeWithContentDescription("Previous month").assertIsNotEnabled()
            compose.onNodeWithTag("balanceTrace").performTouchInput { click() }
            val early = "Includes +${format.money(50000L)} from Nov 30"
            val late = "Includes −${format.money(4500L)} from Jan 1"
            val daily = "Dec 1, ${format.money(45500L, true)}"
            compose.onNodeWithContentDescription("Daily balance, $daily").assertIsDisplayed()
            compose.onNodeWithTag("balanceTrace").assert(
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "$daily, $late, $early"),
            )
            visible(early)
            visible(late)
            compose.onNode(market).performScrollTo().assertIsDisplayed().assertHasNoClickAction()
            compose.onNode(pay).performScrollTo().assertIsDisplayed().assertHasNoClickAction()
            compose.onNodeWithText("Pending import").assertDoesNotExist()
            visible("Recent").performClick()
            readOnlyTab("Activity")
            compose.onNodeWithText("2 possible duplicates").assertIsDisplayed().assertHasNoClickAction()
                .performTouchInput { click() }
            compose.onNodeWithText("Review on web", substring = true).assertDoesNotExist()
            assertNull(website)
            val first = compose.onNodeWithText("Friday · Jan 1, 2027").assertIsDisplayed()
            val purchase = compose.onNode(market).assertIsDisplayed().assertHasNoClickAction()
            val second = compose.onNodeWithText("Monday · Nov 30").assertIsDisplayed()
            val income = compose.onNode(pay).assertIsDisplayed().assertHasNoClickAction()
            assertTrue(first.getUnclippedBoundsInRoot().bottom <= purchase.getUnclippedBoundsInRoot().top)
            assertTrue(purchase.getUnclippedBoundsInRoot().bottom <= second.getUnclippedBoundsInRoot().top)
            assertTrue(second.getUnclippedBoundsInRoot().bottom <= income.getUnclippedBoundsInRoot().top)
            val neutral = hasText("Pending import") and hasText("Unassigned", substring = true) and
                hasText(format.money(1250L, true))
            val firstImport = compose.onAllNodes(neutral).onFirst().assertIsDisplayed().assertHasNoClickAction()
            assertTrue(income.getUnclippedBoundsInRoot().bottom <= firstImport.getUnclippedBoundsInRoot().top)
            purchase.performTouchInput { click() }
            compose.onNodeWithText("Edit entry").assertDoesNotExist()
            assertEquals(listOf(december.period), requested)

            compose.runOnIdle { outcome = Outcome.Offline }
            compose.onNodeWithContentDescription("Next month").assertIsEnabled().performClick()
            readOnlyTab("Activity", january.period)
            visible("Couldn’t load January")
            compose.onNodeWithText("No entries in January").assertDoesNotExist()
            compose.onNodeWithText("Market").assertDoesNotExist()
            compose.onNodeWithText("possible duplicate", substring = true).assertDoesNotExist()

            compose.runOnIdle { outcome = Outcome.Loaded }
            visible("Try again").performClick()
            readOnlyTab("Activity", january.period)
            visible("No entries in January")
            compose.onNodeWithText("Try again").assertDoesNotExist()
            compose.onNodeWithText("Add your first income or expense.").assertDoesNotExist()
            compose.onNodeWithText("possible duplicate", substring = true).assertDoesNotExist()
            compose.onNodeWithText("Market").assertDoesNotExist()
            compose.onNodeWithContentDescription("Next month").assertIsNotEnabled()
            tab("Balance").performClick()
            readOnlyTab("Balance", january.period)
            balance(0L, january.period)
            compose.onNodeWithText("Market").assertDoesNotExist()
            compose.onNodeWithContentDescription("Previous month").assertIsEnabled().performClick()
            balance(45500L)
            readOnlyTab("Balance")
            compose.onNodeWithText("Includes", substring = true).assertDoesNotExist()
            assertEquals(listOf("2026-12", "2027-01", "2027-01", "2026-12"), requested)
            assertEquals(listOf(null, 3L, 3L, 3L), reads)
            assertNull(website)
        }
    }

    @Test fun cancelAndLockAtFiveMinutesWithInjectedClock() = session { scenario ->
        hidden()
        visible("Unlock Nyx").performClick()
        visible("Unlock Nyx")
        hidden()
        assertEquals(1, prompts)
        assertTrue(reads.isEmpty())
        unlock()
        balance(77000L)
        background(scenario, 299_000L)
        balance(77000L)
        assertEquals(listOf(null, 7L), reads)
        background(scenario, 300_000L)
        visible("Unlock Nyx")
        hidden()
        assertEquals(2, reads.size)
        compose.runOnIdle { allowUnlock = false }
        visible("Unlock Nyx").performClick()
        visible("Unlock Nyx")
        hidden()
        assertEquals(3, prompts)
        assertEquals(2, reads.size)
        unlock()
        balance(77000L)
        assertEquals(listOf(null, 7L, 7L), reads)
    }

    @Test fun offlineRefreshRetryAndUnconfirmedDisconnect() = session {
        unlock()
        balance(77000L)
        compose.runOnIdle { outcome = Outcome.Offline }
        openAccount()
        compose.onNodeWithText("Refresh").performClick()
        compose.onNodeWithText("Out of date. Check your connection.").assertIsDisplayed()
        balance(77000L)
        compose.runOnIdle {
            outcome = Outcome.Loaded
            expenses = 21000L
        }
        compose.onNodeWithText("Retry").assertIsDisplayed().performClick()
        balance(79000L)
        compose.onNodeWithText("Out of date. Check your connection.").assertDoesNotExist()
        openAccount()
        compose.onNodeWithText("Sign out").performClick()
        visible("Signed out on this phone. Server disconnect unconfirmed.")
        hidden()
        assertFalse(account.hasGrant)
        visible("Disconnect on the website").performClick()
        compose.runOnIdle {
            assertEquals(Intent.ACTION_VIEW, website?.action)
            assertEquals("https://nyx-emulator.invalid/expense-tracker/o/disconnect/", website?.dataString)
        }
        visible("Sign in with browser").performClick()
        visible("Sign-in didn’t finish. Try again.")
        visible("Sign in with browser")
        hidden()
        assertEquals(1, canceledReturns)
        assertEquals(listOf(null, 7L, 7L), reads)
    }

    @Test fun unavailableThenLoadedThenDeniedAndEmpty() = session {
        compose.runOnIdle { outcome = Outcome.Offline }
        unlock()
        visible("Balance unavailable.")
        hidden()
        compose.runOnIdle { outcome = Outcome.Loaded }
        visible("Retry").performClick()
        balance(77000L)
        compose.runOnIdle { outcome = Outcome.Denied }
        openAccount()
        compose.onNodeWithText("Refresh").performClick()
        visible("Access to Balance was denied.")
        hidden()
        assertTrue(account.hasGrant)
        compose.runOnIdle { outcome = Outcome.Empty }
        visible("Retry").performClick()
        balance(0L)
        visible("Income")
        visible("+" + format.money(0))
        visible("Expenses")
        visible("−" + format.money(0))
        compose.onNodeWithText("Access to Balance was denied.").assertDoesNotExist()
        assertEquals(listOf(null, null, 7L, 7L), reads)
    }
}
