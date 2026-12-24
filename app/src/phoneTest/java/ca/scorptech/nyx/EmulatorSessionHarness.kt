package ca.scorptech.nyx

import android.content.Intent
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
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

// The emulator exercises the real screen and lifecycle. Only this test APK supplies the clock and outcomes.
internal abstract class EmulatorSessionHarness(
    @get:Rule val compose: ComposeTestRule = createEmptyComposeRule(),
) {
    @Composable
    protected open fun SessionTheme(content: @Composable () -> Unit) = NyxTheme(content = content)

    protected val today = LocalDate.of(2026, 12, 1)
    protected var elapsed = 0L
    protected var allowUnlock = false
    protected var prompts = 0
    protected var canceledReturns = 0
    protected var browserReturn: Intent? = null
    protected var website: Intent? = null
    protected lateinit var format: DisplayFormat
    protected val reads = mutableListOf<Long?>()
    protected enum class Outcome { Loaded, Offline, Denied, Empty }
    protected var outcome = Outcome.Loaded
    protected var expenses = 23000L
    protected var disconnectConfirmed = false
    protected val tabs = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    protected val account: PhoneAccess = object : PhoneAccess {
        override var hasGrant = true
        override fun signIn(launch: (Intent) -> Unit) = launch(Intent())
        override suspend fun complete(data: Intent?): Boolean {
            if (data != null) {
                assertSame(browserReturn, data)
                browserReturn = null
                hasGrant = true
                return true
            }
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

    protected fun snapshot(example: String): Month {
        val json = Json { ignoreUnknownKeys = true }
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val wire = assets.open("mobile-v1.json").bufferedReader().use { it.readText() }
        val examples = json.parseToJsonElement(wire).jsonObject.getValue("examples").jsonObject
        val response = examples.getValue(example).jsonObject.getValue("response").jsonObject
        return json.decodeFromJsonElement<Month>(response.getValue("body"))
    }

    protected fun missingJanuary(): Month {
        val next = YearMonth.from(today).plusMonths(1)
        val absent = snapshot("absent_month")
        return absent.copy(
            today = today.toString(),
            summary = absent.summary.copy(daily = (1..next.lengthOfMonth()).map { Day(next.atDay(it).toString(), 0L) }),
        )
    }

    protected fun read(date: LocalDate): Month {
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

    protected fun session(
        date: LocalDate = today,
        automaticSuccess: Boolean = false,
        respond: suspend (Long?, YearMonth, LocalDate) -> Month = { _, period, day ->
            assertEquals(YearMonth.from(today), period)
            read(day)
        },
        test: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        allowUnlock = automaticSuccess
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
                val model = PhoneModel(account, { owner, period, day ->
                    reads += owner
                    respond(owner, period, day)
                }, { elapsed }, { date })
                activity.setContent {
                    SessionTheme {
                        activity.SessionScreen(
                            model,
                            launchBrowser = { model.complete(browserReturn) },
                            launchUnlock = { prompts++; model.unlocked(allowUnlock) },
                            openWebsite = { website = it },
                        )
                        if (activity.covered) PrivacyCover()
                    }
                }
            }
            if (!automaticSuccess) visible("Unlock Nyx").assertIsEnabled()
            test(scenario)
        }
    }

    protected fun visible(label: String) =
        compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()

    protected fun hidden() {
        compose.onAllNodes(tabs).assertCountEquals(0)
        compose.onNodeWithContentDescription("Monthly balance", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("balanceTrace").assertDoesNotExist()
        compose.onNodeWithText("Income", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Expenses", substring = true).assertDoesNotExist()
    }

    protected fun openAccount() {
        compose.onNodeWithContentDescription("Account").performScrollTo()
            .assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Refresh").assertIsDisplayed()
        compose.onNodeWithText("Sign out").assertIsDisplayed()
    }

    protected fun tab(name: String) = compose.onNode(tabs and hasText(name))

    protected fun readOnlyTab(name: String, period: String = "2026-12") {
        compose.onAllNodes(tabs).assertCountEquals(3)
        tab(name).assertIsSelected()
        compose.onNodeWithText(format.month(period)).assertIsDisplayed()
        compose.onNodeWithContentDescription("Add entry").assertDoesNotExist()
        compose.onNodeWithText("Add entry").assertDoesNotExist()
        compose.onNodeWithText("Edit entry").assertDoesNotExist()
        compose.onNodeWithText("Sign out").assertDoesNotExist()
    }

    protected fun back() {
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    protected fun balance(net: Long, period: String = "2026-12") {
        val label = "Monthly balance, ${format.month(period)}, ${format.money(net)}"
        compose.onNodeWithContentDescription(label).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("balanceTrace").assertExists()
        compose.onNodeWithText("Unlock Nyx").assertDoesNotExist()
    }

    protected fun unlock() {
        compose.runOnIdle { allowUnlock = true }
        visible("Unlock Nyx").performClick()
    }

    protected fun background(scenario: ActivityScenario<MainActivity>, duration: Long) {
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
}
