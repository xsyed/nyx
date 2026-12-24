package ca.scorptech.nyx

import android.graphics.Color
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.designsystem.PrivacyCover

class MainActivity : FragmentActivity() {
    internal var covered by mutableStateOf(true)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setRecentsScreenshotEnabled(false)
        val authenticated = BuildConfig.BUILD_TYPE != "debug"
        if (authenticated) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            NyxTheme {
                // Keep the browser result launcher registered while the financial UI is covered.
                if (authenticated) AppContent() else InMemoryShell(visible = !covered) { AppContent() }
                if (covered) PrivacyCover()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        covered = false
    }

    override fun onPause() {
        covered = true
        super.onPause()
    }
}

@Composable
internal fun InMemoryShell(visible: Boolean, content: @Composable () -> Unit) {
    // Remove the shell and its dialog windows under the cover. Only this composition
    // retains the tabs' scroll positions, never the Activity's saved instance state.
    CompositionLocalProvider(LocalSaveableStateRegistry provides null) {
        val holder = rememberSaveableStateHolder()
        if (visible) holder.SaveableStateProvider("shell", content)
    }
}
