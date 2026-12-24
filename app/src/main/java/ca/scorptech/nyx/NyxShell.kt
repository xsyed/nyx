package ca.scorptech.nyx

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.*
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.feature.activity.ActivityScreen
import ca.scorptech.nyx.feature.balance.BalanceScreen
import ca.scorptech.nyx.feature.insights.InsightsScreen
import ca.scorptech.nyx.month.MonthState
import ca.scorptech.nyx.month.LoadStatus
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NyxShell(
    state: MonthState, locale: Locale, shell: ShellState, step: (Int) -> Unit, refresh: () -> Unit,
) {
    val nav = rememberNavController()
    val tab by shell.tab.collectAsStateWithLifecycle()
    val format by rememberUpdatedState(remember(locale) { DisplayFormat(locale) })
    Box(Modifier.fillMaxSize().starField()) {
        Column(Modifier.safeDrawingPadding()) {
            val month = state.snapshot
            val period: @Composable () -> Unit = {
                Period(
                    format.month(state.period.toString()),
                    state.period > state.earliest, state.period < state.latest, step,
                )
            }
            // Keep the navigation graph stable while its destinations observe new reads.
            val snapshot by rememberUpdatedState(month)
            val controls by rememberUpdatedState(period)
            if (state.status == LoadStatus.Stale || state.status == LoadStatus.Retrying ||
                state.status == LoadStatus.Failed
            ) {
                Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (month == null) "Month unavailable" else "Offline · Out of date")
                    TextButton(onClick = refresh, enabled = state.status != LoadStatus.Retrying) { Text("Retry") }
                }
            }
            PullToRefreshBox(
                isRefreshing = (state.status == LoadStatus.Loading && month != null) ||
                    state.status == LoadStatus.Retrying,
                onRefresh = refresh, modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                if (month == null) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        period()
                        Text(if (state.status == LoadStatus.Loading) "Loading…" else "—")
                    }
                }
                NavHost(
                    nav, startDestination = Tab.Balance.name, modifier = Modifier.fillMaxSize(),
                    enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
                ) {
                    composable(Tab.Balance.name) {
                        snapshot?.let { BalanceScreen(it, format, controls) { shell.select(Tab.Activity) } }
                    }
                    composable(Tab.Activity.name) {
                        snapshot?.let { ActivityScreen(it, format, controls) }
                    }
                    composable(Tab.Insights.name) {
                        snapshot?.let { InsightsScreen(it, format, controls) }
                    }
                }
            }
            Dock(tab.name, shell::select)
        }
    }
    BackHandler(enabled = tab != Tab.Balance) { shell.select(Tab.Balance) }
    LaunchedEffect(tab) {
        if (nav.currentDestination?.route != tab.name) {
            nav.navigate(tab.name) {
                popUpTo(Tab.Balance.name) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }
    }
}

@Composable
private fun Dock(active: String, onSelect: (Tab) -> Unit) {
    val backing = Brush.horizontalGradient(listOf(Color(0xFF171E29), Color(0xFF0A0F19), Color(0xFF202443)))
    Row(
        Modifier.padding(horizontal = 26.dp, vertical = 6.dp)
            .fillMaxWidth().background(backing, CircleShape).glass().padding(5.dp).selectableGroup(),
    ) {
        Tab.entries.forEach { tab ->
            val selected = tab.name == active
            Box(
                Modifier.weight(1f).heightIn(min = 50.dp).clip(CircleShape)
                    .selectable(selected, role = Role.Tab) { onSelect(tab) }
                    .then(if (selected) Modifier.background(Ice.copy(.09f)).glass(true) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    tab.name, color = if (selected) Snow else Color(0xFFC4CDDA),
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 14.sp,
                )
                if (selected) AccentLine(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}
