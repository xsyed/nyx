package ca.scorptech.nyx

import androidx.compose.runtime.*
import ca.scorptech.nyx.feature.insights.InsightsState
import ca.scorptech.nyx.feature.editor.EditorState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class Tab { Balance, Activity, Insights }

/** Account UI state survives replacement of the loaded month. */
internal class ShellState(
    start: Tab,
    val save: () -> Unit = {},
    val delete: () -> Unit = {},
    val editorOpened: () -> Unit = {},
) {
    private val selected = MutableStateFlow(start)
    val tab = selected.asStateFlow()
    val insights = InsightsState()
    val editor = EditorState()

    var budgetsOpen by mutableStateOf(false)
        private set
    var budgetCategory by mutableStateOf<Long?>(null)

    fun showBudgets() {
        budgetsOpen = true
    }

    fun select(tab: Tab) {
        budgetsOpen = false
        budgetCategory = null
        selected.value = tab
    }

    fun back() {
        if (budgetCategory != null) budgetCategory = null
        else if (budgetsOpen) budgetsOpen = false
        else if (tab.value == Tab.Insights && (insights.detail != null || insights.split || insights.goalsOpen)) {
            insights.back()
        } else select(Tab.Balance)
    }

    fun clear() {
        insights.clear()
        editor.clear()
        select(Tab.Balance)
    }
}
