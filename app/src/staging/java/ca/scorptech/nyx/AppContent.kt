package ca.scorptech.nyx

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.Color
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import ca.scorptech.nyx.access.PhoneSession
import ca.scorptech.nyx.access.unlockPrompt
import ca.scorptech.nyx.designsystem.*

@Composable
internal fun MainActivity.AppContent() {
    val model = viewModel<PhoneModel> { PhoneModel(PhoneSession(applicationContext)) }
    val browser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.complete(it.data.takeIf { _ -> it.resultCode == android.app.Activity.RESULT_OK })
    }
    // Reattach the callback to any running system prompt on activity recreation.
    val launchUnlock = remember(this, model) { unlockPrompt(this, model::unlocked) }
    SessionScreen(
        model,
        launchBrowser = { browser.launch(it) },
        launchUnlock = launchUnlock,
        openWebsite = { intent -> runCatching { startActivity(intent) } },
    )
}

@Composable
internal fun MainActivity.SessionScreen(
    model: PhoneModel,
    launchBrowser: (Intent) -> Unit,
    launchUnlock: () -> Unit,
    openWebsite: (Intent) -> Unit,
) {
    var checked by remember { mutableStateOf(false) }
    LifecycleResumeEffect(model) {
        model.resume()
        checked = true
        onPauseOrDispose {
            checked = false
            if (!isChangingConfigurations) model.pause()
        }
    }
    val visible = !covered && checked
    val open = model.phase == Phase.Open
    val active = model.state
    if (active != null && model.shellAllowed) {
        // Keep the holder across a warm lock. A denial can arrive and clear while stopped.
        val shell = model.shell
        key(shell, active.ownerId, model.denials) {
            InMemoryShell(visible = visible && open) {
                NyxShell(
                    active, LocalConfiguration.current.locales[0], shell, model::step, model::refresh,
                    readOnly = !model.writable,
                    showReadOnlyNotice = BuildConfig.BUILD_TYPE == "release" && active.snapshot != null,
                    signOut = { model.signOut() },
                )
            }
        }
        if (open) return
    }
    if (!visible) return
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (!open) {
            Spacer(Modifier.height(52.dp))
            Icon(painterResource(R.drawable.nyx_mark), null, Modifier.size(98.dp), tint = Color.Unspecified)
            Text("Nyx", fontFamily = Figures, fontSize = 34.sp)
        }
        if (BuildConfig.BUILD_TYPE == "staging") Text("Read-only test  ·  Synthetic data", color = Ice)
        if (open && active != null) {
            Text(DisplayFormat(LocalConfiguration.current.locales[0]).month(active.period.toString()))
        }
        if (!open) Spacer(Modifier.height(24.dp))
        model.notice?.let { Text(it, color = Coral) }
        when (model.phase) {
            Phase.SignedOut -> {
                Button(onClick = { model.begin(launchBrowser) }) { Text("Sign in with browser") }
                if (model.unconfirmed) {
                    Text("Signed out on this phone. Server disconnect unconfirmed.")
                    TextButton(onClick = {
                        val uri = (BuildConfig.NYX_ORIGIN + "/expense-tracker/o/disconnect/").toUri()
                        openWebsite(Intent(Intent.ACTION_VIEW, uri))
                    }) { Text("Disconnect on the website") }
                }
            }
            Phase.Locked -> {
                LaunchedEffect(model) {
                    if (!covered && checked && !supportFragmentManager.isStateSaved) {
                        model.requestUnlock(automatic = true, launchUnlock)
                    }
                }
                Button(
                    enabled = !model.unlocking,
                    onClick = { model.requestUnlock(automatic = false, launchUnlock) },
                ) { Text("Unlock Nyx") }
            }
            Phase.Open -> if (model.busy) CircularProgressIndicator() else {
                Button(onClick = model::refresh) { Text(if (model.notice == null) "Refresh" else "Retry") }
            }
            else -> CircularProgressIndicator()
        }
        if (open || model.phase == Phase.Locked) {
            TextButton(onClick = { model.signOut() }) { Text("Sign out") }
        }
    }
}
