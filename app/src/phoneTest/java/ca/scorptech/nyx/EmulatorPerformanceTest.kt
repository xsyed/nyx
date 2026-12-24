package ca.scorptech.nyx

import android.os.Bundle
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.Window
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import ca.scorptech.nyx.month.*
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
internal class EmulatorPerformanceTest : EmulatorSessionHarness(
    createEmptyComposeRule(effectContext = object : MotionDurationScale {
        override val scaleFactor = 0f
    }),
) {
    @Test fun largeReadOnlyJourney() {
        val stream = snapshot("stream")
        measure("ordinary", stream, "Housing")
        measure("heavy", heavyMonth(stream), "Category 100")
    }

    // Same workload as the JVM transport test. Build before timing the UI.
    private fun heavyMonth(stream: Month): Month {
        val categories = (1L..100L).map { Category(it, "Category $it") }
        val entries = (1200 downTo 1).map { id ->
            val category = categories[(id - 1) % categories.size]
            stream.entries.first().copy(
                id = id.toLong(), description = "Expense $id", category = category, account = null,
                date = today.plusDays((id - 1L) / 50).toString(),
                amount = if (category.id == 100L) 9_999_999_999L else 101L,
            )
        }
        val byCategory = entries.groupBy { it.category }
        val buckets = categories.map { category ->
            Bucket(category, byCategory.getValue(category).sumOf { it.amount })
        }
        val expenses = entries.sumOf { it.amount }
        var closing = 0L
        val daily = entries.groupBy { it.date }.toSortedMap().map { (date, purchases) ->
            closing -= purchases.sumOf { it.amount }
            Day(date, closing)
        }
        val covered = byCategory.getValue(categories.first())
        val line = BudgetLine(categories.first(), 1500, 1212, 288, covered.map { it.id })
        return stream.copy(
            summary = Summary(0, expenses, -expenses, daily), entries = entries,
            spending = Spending(expenses, buckets, categories),
            budgets = Budgets(1500, 1212, 288, listOf(line)), goals = emptyList(),
            extraBudgetEntries = emptyList(),
        )
    }

    private fun measure(workload: String, month: Month, selection: String) {
        val day = LocalDate.parse(month.today)
        val initialReads = reads.size
        val initialPrompts = prompts
        session(date = day, respond = { owner, period, date ->
            assertNull(owner)
            assertEquals(YearMonth.from(day), period)
            assertEquals(day, date)
            month
        }) { scenario ->
            hidden()
            assertEquals(initialReads, reads.size)
            compose.runOnIdle { allowUnlock = true }
            val unlock = visible("Unlock Nyx")
            val label = "Monthly balance, ${format.month(month.period)}, ${format.money(month.summary.net)}"
            val start = SystemClock.elapsedRealtime()
            unlock.performClick()
            compose.onNodeWithContentDescription(label).assertIsDisplayed()
            tab("Activity").assertIsDisplayed().assertIsEnabled()
            val balanceMs = SystemClock.elapsedRealtime() - start
            readOnlyTab("Balance")
            compose.onNodeWithTag("balanceTrace").assertIsDisplayed()
            // The harness cancels the initial automatic prompt before timing the manual retry.
            assertEquals(initialPrompts + 2, prompts)
            assertEquals(initialReads + 1, reads.size)

            tab("Activity").performClick()
            readOnlyTab("Activity")
            val first = month.entries.first()
            compose.onNode(hasText(first.description) and hasText("−" + format.money(first.amount)))
                .assertIsDisplayed().assertHasNoClickAction()
            val last = month.entries.last()
            val sign = if (last.direction == "income") "+" else "−"
            val end = compose.onNode(hasText(last.description) and hasText(sign + format.money(last.amount)))
            val list = compose.onNode(hasScrollToIndexAction())
            val scrollStart = SystemClock.elapsedRealtime()
            list.performTouchInput { swipeUp() }
            list.performScrollToKey(last.id)
            end.assertIsDisplayed().assertHasNoClickAction()
            val scrollMs = SystemClock.elapsedRealtime() - scrollStart
            assertTrue(end.getUnclippedBoundsInRoot().bottom <= tab("Activity").getUnclippedBoundsInRoot().top)

            val frameReport = activityFrames(scenario, list)
            tab("Insights").performClick()
            readOnlyTab("Insights")
            compose.onNode(hasContentDescription(selection) and isSelected()).assertIsDisplayed()
            visible("Spending split").assert(hasText(format.money(month.spending.total)))
            assertEquals(initialReads + 1, reads.size)
            val report = "workload=$workload rows=${month.entries.size} categories=${month.spending.categories.size} " +
                "reads=${reads.size - initialReads} unlock_to_balance_ms=$balanceMs swipe_and_jump_ms=$scrollMs " +
                "$frameReport process_pss_kb=${Debug.getPss()}"
            InstrumentationRegistry.getInstrumentation().sendStatus(2, Bundle().apply {
                putString("nyx_benchmark", report)
            })
        }
    }

    private fun activityFrames(
        scenario: ActivityScenario<MainActivity>,
        list: SemanticsNodeInteraction,
    ): String {
        // Warm the same three positions before measuring either zero-motion workload.
        val steps = intArrayOf(8, 16, 8, 0)
        val cycles = 34
        list.performScrollToIndex(0)
        steps.forEach { list.performScrollToIndex(it) }
        compose.waitForIdle()
        val frames = mutableListOf<Long>()
        var dropped = 0
        val listener = Window.OnFrameMetricsAvailableListener { _, metrics, lost ->
            dropped += lost
            val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
            val deadline = metrics.getMetric(FrameMetrics.DEADLINE)
            if (duration > 0 && deadline > 0) frames += duration - deadline
        }
        val collector = HandlerThread("Nyx frame metrics").apply { start() }
        try {
            scenario.onActivity {
                it.window.addOnFrameMetricsAvailableListener(listener, Handler(collector.looper))
            }
            repeat(cycles) { steps.forEach { list.performScrollToIndex(it) } }
            compose.waitForIdle()
        } finally {
            scenario.onActivity { it.window.removeOnFrameMetricsAvailableListener(listener) }
            collector.quitSafely()
            collector.join()
        }
        assertTrue("Only ${frames.size} valid Activity frames", frames.size >= 100)
        frames.sort()
        val p95 = frames[(frames.size * 95 - 1) / 100]
        return "scene=activity motion_scale=0 baseline=ordinary scroll_steps=${cycles * steps.size} " +
            "frames=${frames.size} dropped_reports=$dropped " +
            "p95_overrun_ns=$p95 max_overrun_ns=${frames.last()}"
    }
}
