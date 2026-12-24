package ca.scorptech.nyx

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
    var openedFixture = false
    var pausedAt by mutableStateOf<Long?>(null)
}

@Composable
internal fun MainActivity.AppContent() {
    val fixture = intent.getStringExtra("fixture")
    val readOnly = intent.getBooleanExtra("readOnly", false)
    val start = Fixture.startTab(fixture)
    val editorFixture = fixture == "add" || fixture == "edit" ||
        fixture?.startsWith("delete") == true || fixture?.startsWith("save-") == true
    if (start == null || (readOnly && editorFixture)) {
        PrivacyCover()
        return
    }
    val assets = applicationContext.assets
    val session = viewModel<SyntheticSession> { SyntheticSession(FixtureRepository(assets, fixture)) }
    val model = viewModel<MonthViewModel> {
        MonthViewModel(1L, Fixture.fixedClock, session.repository, start = start, preloadNeighbors = true).apply {
            if (fixture == "travel" || fixture == "all") shell.insights.choose(25L)
            if (fixture == "split" || fixture == "detail") shell.insights.split = true
            if (fixture == "goals") shell.insights.goalsOpen = true
            if (fixture == "budgets") shell.showBudgets()
            if (fixture == "detail") shell.insights.detail = 25L
            if (fixture == "all") shell.insights.panel = Panel.Categories
        }
    }
    // Debug only. The idle fixture simulates five minutes away without a device clock change.
    val locked = session.pausedAt?.let { fixture == "idle" || SystemClock.elapsedRealtime() - it >= 300_000 } == true
    LifecycleResumeEffect(model, locked) {
        if (!locked) {
            session.pausedAt = null
            model.foreground()
        }
        onPauseOrDispose {
            model.background()
            if (!locked && !isChangingConfigurations) session.pausedAt = SystemClock.elapsedRealtime()
        }
    }
    val state by model.state.collectAsStateWithLifecycle()
    val active = state
    if (active == null) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            PrivacyCover()
            if (model.needsAuthorization) {
                TextButton(onClick = { model.changeOwner(1L) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp)) {
                    Text("Simulate sign in")
                }
            }
        }
    } else if (locked) {
        Box(Modifier.fillMaxSize().safeDrawingPadding()) {
            PrivacyCover()
            TextButton(onClick = { session.pausedAt = null },
                modifier = Modifier.align(Alignment.BottomCenter).padding(32.dp)) {
                Text("Simulate unlock")
            }
        }
    } else {
        val locale = Locale.getDefault(Locale.Category.FORMAT)
        LaunchedEffect(active.snapshot) {
            val month = active.snapshot ?: return@LaunchedEffect
            if (!readOnly && !session.openedFixture) {
                session.openedFixture = true
                when (fixture) {
                    "add" -> model.shell.editor.add(month, locale)
                    "edit" -> model.shell.editor.open(month, 12001L, locale)
                    "delete" -> {
                        model.shell.editor.open(month, 12001L, locale)
                        model.shell.editor.askDelete()
                    }
                    "save-error" -> {
                        model.shell.editor.open(month, 12003L, locale)
                        model.shell.editor.edit("Metro pass", 3300L)
                        model.save()
                    }
                }
            }
        }
        NyxShell(active, locale, model.shell, model::step, model::refresh,
            review = { session.browserUrl = "https://scorptech.ca/expense-tracker/months/$it/" },
            readOnly = readOnly) {
            session.browserUrl = null
            model.changeOwner(null)
        }
        if (!readOnly) session.browserUrl?.let { url ->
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
