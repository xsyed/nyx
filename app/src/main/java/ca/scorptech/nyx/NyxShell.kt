package ca.scorptech.nyx

import androidx.activity.compose.BackHandler
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.compose.*
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.feature.activity.ActivityScreen
import ca.scorptech.nyx.feature.editor.EntrySheet
import ca.scorptech.nyx.feature.balance.BalanceScreen
import ca.scorptech.nyx.feature.insights.InsightsScreen
import ca.scorptech.nyx.feature.insights.BudgetPages
import ca.scorptech.nyx.month.ConfirmedChange
import ca.scorptech.nyx.month.MonthState
import ca.scorptech.nyx.month.LoadStatus
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NyxShell(
    state: MonthState, locale: Locale, shell: ShellState, step: (Int) -> Unit, refresh: () -> Unit,
    review: ((Long) -> Unit)? = null, readOnly: Boolean = false, showReadOnlyNotice: Boolean = false,
    signOut: () -> Unit,
) {
    var accountOpen by remember(shell) { mutableStateOf(false) }
    val profile: @Composable () -> Unit = {
        IconButton(onClick = { accountOpen = true }, modifier = Modifier.size(48.dp)) {
            Box(Modifier.size(34.dp).glass(), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Person, "Account", Modifier.size(20.dp), tint = Ice)
            }
        }
    }
    val activeDraft = if (readOnly) null else
        shell.editor.draft.collectAsStateWithLifecycle().value?.takeIf { it.ownerId == state.ownerId }
    // Month changes reset the destination content, without recreating the navigation host and dock.
    key(state.ownerId, readOnly) {
        Box(if (activeDraft != null) Modifier.blur(7.dp) else Modifier) {
            MonthTabs(state, locale, shell, step, refresh, profile, readOnly, showReadOnlyNotice,
                if (readOnly) null else review)
        }
    }
    activeDraft?.let {
        LaunchedEffect(locale, it.amountLocale, it.rawAmount.isEmpty(), it.amount != null) {
            if (it.amountLocale != locale) shell.editor.localize(locale)
        }
        EntrySheet(it, shell.editor, state.status, shell.save, shell.delete, refresh)
    }
    if (accountOpen) {
        ModalBottomSheet(
            onDismissRequest = { accountOpen = false },
            containerColor = Color(0xFF10111E), contentColor = Snow,
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = Edge).padding(bottom = 20.dp)) {
                Text("Account", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(12.dp))
                TextButton(
                    onClick = {
                        accountOpen = false
                        refresh()
                    },
                    enabled = state.status != LoadStatus.Loading && state.status != LoadStatus.Retrying,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Refresh", color = Ice, fontSize = 16.sp)
                }
                TextButton(
                    onClick = {
                        accountOpen = false
                        signOut()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) {
                    Text("Sign out", color = Coral, fontSize = 16.sp)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthTabs(
    state: MonthState, locale: Locale, shell: ShellState, step: (Int) -> Unit, refresh: () -> Unit,
    profile: @Composable () -> Unit, readOnly: Boolean, showReadOnlyNotice: Boolean, review: ((Long) -> Unit)?,
) {
    val nav = rememberNavController()
    val tab by shell.tab.collectAsStateWithLifecycle()
    // A new host must draw the selected tab immediately, including after a month change or unlock.
    val startRoute = remember(nav) { tab.name }
    val format by rememberUpdatedState(remember(locale) { DisplayFormat(locale) })
    Box(Modifier.fillMaxSize().starField()) {
        Column(Modifier.safeDrawingPadding()) {
            val month = state.snapshot
            val preview = state.direction != 0 && month != null && state.status == LoadStatus.Loading
            val period: @Composable () -> Unit = {
                Period(
                    format.month(state.period.toString()),
                    state.period > state.earliest, state.period < state.latest, step, preview,
                )
            }
            // Keep the navigation graph stable while its destinations observe new reads.
            val snapshot by rememberUpdatedState(month)
            val current by rememberUpdatedState(state)
            val open by rememberUpdatedState<((Long?) -> Unit)?>(if (readOnly) null else { id ->
                if (month != null && !state.savedAwaitingRead && shell.editor.draft.value == null) {
                    if (id == null) shell.editor.add(month, locale) else shell.editor.open(month, id, locale)
                    shell.editorOpened()
                }
            })
            val controls by rememberUpdatedState(period)
            if (readOnly && showReadOnlyNotice) {
                Text("Read only · Changes unavailable", Modifier.align(Alignment.CenterHorizontally), color = Ice)
            }
            if (!readOnly && state.savedAwaitingRead && state.status != LoadStatus.Loading) {
                Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (state.awaitingRead == ConfirmedChange.Deleted)
                        "Deleted · Totals out of date" else "Saved · Totals out of date")
                    TextButton(onClick = refresh, enabled = state.status != LoadStatus.Retrying) {
                        Text("Reload totals")
                    }
                }
            } else if (state.status == LoadStatus.Stale || state.status == LoadStatus.Retrying ||
                (state.status == LoadStatus.Failed && tab != Tab.Activity)
            ) {
                Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    val notice = when {
                        month == null -> "Month unavailable"
                        readOnly -> "Out of date. Check your connection."
                        else -> "Offline · Out of date"
                    }
                    Text(notice, Modifier.weight(1f, fill = false))
                    TextButton(onClick = refresh, enabled = state.status != LoadStatus.Retrying) { Text("Retry") }
                }
            }
            PullToRefreshBox(
                isRefreshing = (state.status == LoadStatus.Loading && month != null && !preview) ||
                    state.status == LoadStatus.Retrying,
                onRefresh = refresh, modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                if (month == null && tab != Tab.Activity) {
                    Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                        period()
                        Text(if (state.status == LoadStatus.Loading) "Loading…" else "—")
                    }
                }
                NavHost(
                    nav, startDestination = startRoute, modifier = Modifier.fillMaxSize(),
                    enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
                ) {
                    composable(Tab.Balance.name) {
                        val loaded = snapshot
                        if (loaded == null) {
                            Box(Modifier.fillMaxWidth().padding(end = 10.dp), contentAlignment = Alignment.TopEnd) {
                                profile()
                            }
                        } else {
                            key(loaded.period) {
                                BudgetPages(loaded, format, controls, shell, Tab.Balance, open) {
                                    BalanceScreen(loaded, format, controls, profile, open, shell::showBudgets) {
                                        shell.select(Tab.Activity)
                                    }
                                }
                            }
                        }
                    }
                    composable(Tab.Activity.name) {
                        key(current.period) { ActivityScreen(current, format, controls, refresh, review, open) }
                    }
                    composable(Tab.Insights.name) {
                        snapshot?.let { loaded ->
                            BudgetPages(loaded, format, controls, shell, Tab.Insights, open) {
                                InsightsScreen(loaded, format, controls, shell.insights, current.direction,
                                    shell::showBudgets, open)
                            }
                        }
                    }
                }
            }
            Dock(tab.name, shell::select)
        }
    }
    BackHandler(enabled = shell.budgetsOpen || tab != Tab.Balance, onBack = shell::back)
    LaunchedEffect(tab) {
        if (nav.currentDestination?.route != tab.name) {
            nav.navigate(tab.name) {
                // ShellState owns Back. Keep the graph and save each outgoing tab's scroll state.
                popUpTo(nav.graph.id) { saveState = true }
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
                    fontSize = 13.sp,
                )
                if (selected) AccentLine(Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}
