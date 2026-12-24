package ca.scorptech.nyx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.scorptech.nyx.designsystem.PrivacyCover
import ca.scorptech.nyx.month.MonthViewModel
import java.util.Locale

@Composable
internal fun MainActivity.AppContent() {
    val start = Fixture.startTab(intent.getStringExtra("fixture"))
    if (start == null) {
        PrivacyCover()
        return
    }
    val assets = applicationContext.assets
    val model = viewModel<MonthViewModel> {
        MonthViewModel(1L, Fixture.fixedClock, FixtureRepository(assets), start = start)
    }
    LifecycleResumeEffect(model) {
        model.foreground()
        onPauseOrDispose { }
    }
    val state by model.state.collectAsStateWithLifecycle()
    val active = state
    if (active == null) PrivacyCover() else {
        NyxShell(active, Locale.getDefault(Locale.Category.FORMAT), model.shell, model::step, model::refresh) {
            model.changeOwner(null)
        }
    }
}
