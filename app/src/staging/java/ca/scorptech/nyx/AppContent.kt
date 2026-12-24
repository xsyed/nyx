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
import ca.scorptech.nyx.access.unlock
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.feature.balance.BalanceAmount
import ca.scorptech.nyx.feature.balance.Trace
import ca.scorptech.nyx.month.Month

@Composable
internal fun MainActivity.AppContent() {
    val model = viewModel<PhoneModel> { PhoneModel(PhoneSession(applicationContext)) }
    val browser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        model.complete(it.data.takeIf { _ -> it.resultCode == android.app.Activity.RESULT_OK })
    }
    SessionScreen(
        model,
        launchBrowser = { browser.launch(it) },
        requestUnlock = { unlock(this@AppContent, it) },
        openWebsite = { intent -> runCatching { startActivity(intent) } },
    )
}

@Composable
internal fun MainActivity.SessionScreen(
    model: PhoneModel,
    launchBrowser: (Intent) -> Unit,
    requestUnlock: ((Boolean) -> Unit) -> Unit,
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
    if (covered || !checked) return
    val open = model.phase == Phase.Open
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
        Text("Read-only test  ·  Synthetic data", color = Ice)
        if (open) model.month?.let { FirstBalance(it) }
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
            Phase.Locked -> Button(onClick = { requestUnlock(model::unlocked) }) { Text("Unlock Nyx") }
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

@Composable
private fun FirstBalance(month: Month) {
    val format = DisplayFormat(LocalConfiguration.current.locales[0])
    var index by remember(month) { mutableStateOf<Int?>(null) }
    val day = index?.let { month.summary.daily[it] }
    val amount = format.formattedMoney(day?.closing ?: month.summary.net, true)
    val label = if (day == null) "Monthly balance, ${format.month(month.period)}" else "Daily balance, ${format.day(day.date)}"
    Spacer(Modifier.height(8.dp))
    BalanceAmount(amount, "$label, ${amount.text}", roll = day == null)
    Trace(month, format, index) { index = it }
    Text(format.month(month.period))
    AccentLine(Modifier)
    Text("Income   " + format.money(month.summary.income, true), color = Mint)
    Text("Expenses   " + format.money(month.summary.expenses, true), color = Coral)
}
