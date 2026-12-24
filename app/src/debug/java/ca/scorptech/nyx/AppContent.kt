package ca.scorptech.nyx

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import ca.scorptech.nyx.designsystem.PrivacyCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun MainActivity.AppContent() {
    val name = intent.getStringExtra("fixture")
    val fixture by produceState<Fixture?>(null, name) {
        value = withContext(Dispatchers.IO) {
            assets.open(Fixture.ASSET).bufferedReader().use { Fixture.load(name, it.readText()) }
        }
    }
    val state = fixture
    if (state?.start == null) {
        PrivacyCover()
    } else {
        NyxShell(state.month, state.locale, state.start)
    }
}
