package ca.scorptech.nyx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.scorptech.nyx.designsystem.PrivacyCover
import ca.scorptech.nyx.month.MonthViewModel
import ca.scorptech.nyx.feature.insights.Panel
import java.util.Locale

private class SyntheticSession(val repository: FixtureRepository) : ViewModel() {
    var browserUrl by mutableStateOf<String?>(null)
}

@Composable
internal fun MainActivity.AppContent() {
    val fixture = intent.getStringExtra("fixture")
    val start = Fixture.startTab(fixture)
    if (start == null) {
        PrivacyCover()
        return
    }
    val assets = applicationContext.assets
    val session = viewModel<SyntheticSession> { SyntheticSession(FixtureRepository(assets, fixture)) }
    val model = viewModel<MonthViewModel> {
        MonthViewModel(1L, Fixture.fixedClock, session.repository, start = start).apply {
            if (fixture == "travel" || fixture == "all") shell.insights.choose(25L)
            if (fixture == "split" || fixture == "detail") shell.insights.split = true
            if (fixture == "goals") shell.insights.goalsOpen = true
            if (fixture == "budgets") shell.showBudgets()
            if (fixture == "detail") shell.insights.detail = 25L
            if (fixture == "all") shell.insights.panel = Panel.Categories
        }
    }
    LifecycleResumeEffect(model) {
        model.foreground()
        onPauseOrDispose { }
    }
    val state by model.state.collectAsStateWithLifecycle()
    val active = state
    if (active == null) PrivacyCover() else {
        NyxShell(active, Locale.getDefault(Locale.Category.FORMAT), model.shell, model::step, model::refresh,
            review = { session.browserUrl = it }) {
            session.browserUrl = null
            model.changeOwner(null)
        }
        session.browserUrl?.let { url ->
            fun returnToApp() {
                session.browserUrl = null
                model.refresh()
            }
            AlertDialog(
                onDismissRequest = ::returnToApp,
                title = { Text("Simulated browser") },
                text = { Text(url) },
                confirmButton = {
                    TextButton(onClick = {
                        session.repository.reviewed = true
                        returnToApp()
                    }) { Text("Complete review") }
                },
                dismissButton = { TextButton(onClick = ::returnToApp) { Text("Return") } },
            )
        }
    }
}
