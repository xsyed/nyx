package ca.scorptech.nyx

import android.graphics.Color
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import ca.scorptech.nyx.designsystem.NyxTheme
import ca.scorptech.nyx.designsystem.PrivacyCover

class MainActivity : FragmentActivity() {
    internal var covered by mutableStateOf(true)
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setRecentsScreenshotEnabled(false)
        val staging = BuildConfig.BUILD_TYPE == "staging"
        if (staging) window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        val bars = SystemBarStyle.dark(Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        setContent {
            NyxTheme {
                val shell = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                // Keep the browser result launcher registered while the financial UI is covered.
                if (staging) {
                    AppContent()
                    if (covered) PrivacyCover()
                } else if (covered) PrivacyCover() else shell.SaveableStateProvider("shell") { AppContent() }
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
