package ca.scorptech.nyx

import ca.scorptech.nyx.feature.insights.InsightsState
import ca.scorptech.nyx.feature.editor.EditorState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class Tab { Balance, Activity, Insights }

/** Account UI state survives replacement of the loaded month. */
internal class ShellState(start: Tab) {
    private val selected = MutableStateFlow(start)
    val tab = selected.asStateFlow()
    val insights = InsightsState()
    val editor = EditorState()

    fun select(tab: Tab) {
        selected.value = tab
    }

    fun back() {
        if (tab.value == Tab.Insights && (insights.detail != null || insights.split)) {
            insights.back()
        } else select(Tab.Balance)
    }

    fun clear() {
        insights.clear()
        editor.clear()
        select(Tab.Balance)
    }
}
