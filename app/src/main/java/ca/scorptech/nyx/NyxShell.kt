package ca.scorptech.nyx

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.feature.activity.ActivityScreen
import ca.scorptech.nyx.feature.balance.BalanceScreen
import ca.scorptech.nyx.feature.editor.EntrySheet
import ca.scorptech.nyx.feature.insights.BudgetPages
import ca.scorptech.nyx.feature.insights.InsightsScreen
import ca.scorptech.nyx.feature.insights.WarmInsights
import ca.scorptech.nyx.month.ConfirmedChange
import ca.scorptech.nyx.month.LoadStatus
import ca.scorptech.nyx.month.MonthState
import java.time.YearMonth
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
    val tab by shell.tab.collectAsStateWithLifecycle()
    val format = remember(locale) { DisplayFormat(locale) }
    val planet = rememberActivityPlanet()
    val month = state.snapshot
    if (month != null) WarmInsights(month.spending, shell.insights)
    Box(Modifier.fillMaxSize().starField()) {
        Column(Modifier.safeDrawingPadding()) {
            val preview = state.direction != 0 && month != null && state.status == LoadStatus.Loading
            val period: @Composable () -> Unit = {
                Period(
                    format.month(state.period.toString()),
                    state.period > state.earliest, state.period < state.latest, step, preview,
                )
            }
            val open: ((Long?) -> Unit)? = if (readOnly) null else { id ->
                if (month != null && !state.savedAwaitingRead && shell.editor.draft.value == null) {
                    if (id == null) shell.editor.add(month, locale) else shell.editor.open(month, id, locale)
                    shell.editorOpened()
                }
            }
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
                TabContent(tab, state.period) { page ->
                    if (month == null && page != Tab.Activity) {
                        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                            period()
                            Text(if (state.status == LoadStatus.Loading) "Loading…" else "—")
                        }
                        if (page == Tab.Balance) Box(Modifier.align(Alignment.TopEnd).padding(end = 10.dp)) {
                            profile()
                        }
                    } else when (page) {
                        Tab.Balance -> if (month != null) key(month.period) {
                            BudgetPages(month, format, period, shell, page, open) {
                                BalanceScreen(month, format, period, profile, open, shell::showBudgets) {
                                    shell.select(Tab.Activity)
                                }
                            }
                        }
                        Tab.Activity -> key(state.period) {
                            ActivityScreen(state, format, period, refresh, review, open, planet)
                        }
                        Tab.Insights -> if (month != null) {
                            BudgetPages(month, format, period, shell, page, open) {
                                InsightsScreen(month, format, period, shell.insights, state.direction,
                                    shell::showBudgets, open)
                            }
                        }
                    }
                }
            }
            Dock(tab, shell::select)
        }
    }
    BackHandler(enabled = shell.budgetsOpen || tab != Tab.Balance, onBack = shell::back)
}

// Keep visited destinations for this month. Only the selected child participates
// in layout, drawing, input and accessibility. A new month releases inactive lists.
@Composable
private fun TabContent(tab: Tab, period: YearMonth, content: @Composable BoxScope.(Tab) -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val pages = rememberSaveableStateHolder()
    var previous by remember { mutableStateOf(tab) }
    val direction = remember(tab) { tab.ordinal.compareTo(previous.ordinal) }
    val visited = remember(period) { mutableSetOf<Tab>() }
    SideEffect {
        previous = tab
        visited.add(tab)
    }
    val entry = remember(tab) { Animatable(if (direction == 0) 1f else 0f) }
    LaunchedEffect(tab) {
        if (direction != 0) entry.animateTo(1f, tween(160, easing = LinearOutSlowInEasing))
    }
    Layout(
        modifier = Modifier.fillMaxSize().preferredFrameRate(120f).graphicsLayer {
            val remaining = 1f - entry.value
            val sign = if (rtl) -direction else direction
            translationX = 12.dp.toPx() * sign * remaining
            alpha = 1f - .36f * remaining
        },
        content = {
            Tab.entries.forEach { page ->
                val visible = page == tab
                if (visible || page in visited) key(page) {
                    pages.SaveableStateProvider(page.name) {
                        CompositionLocalProvider(LocalTabVisible provides visible) {
                            val modifier = Modifier.layoutId(page).graphicsLayer()
                            Box(if (visible) modifier else modifier.clearAndSetSemantics { }) { content(page) }
                        }
                    }
                }
            }
        },
    ) { children, constraints ->
        val selected = children.single { it.layoutId == tab }.measure(constraints)
        layout(selected.width, selected.height) { selected.place(0, 0) }
    }
}

@Composable
private fun Dock(active: Tab, onSelect: (Tab) -> Unit) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val backing = remember {
        Brush.horizontalGradient(listOf(Color(0xFF171E29), Color(0xFF0A0F19), Color(0xFF202443)))
    }
    val position = animateFloatAsState(active.ordinal.toFloat(), tween(160, easing = LinearOutSlowInEasing), label = "Selected tab")
    Box(
        Modifier.padding(horizontal = 26.dp, vertical = 6.dp)
            .fillMaxWidth().background(backing, CircleShape).glass().padding(5.dp),
    ) {
        Box(Modifier.matchParentSize()) {
            Box(Modifier.fillMaxHeight().fillMaxWidth(1f / Tab.entries.size).graphicsLayer {
                val sign = if (rtl) -1 else 1
                translationX = sign * size.width * position.value
            }.background(Ice.copy(.09f), CircleShape).glass(true)) {
                AccentLine(Modifier.align(Alignment.BottomCenter))
            }
        }
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            Tab.entries.forEach { tab ->
                val selected = tab == active
                Box(
                    Modifier.weight(1f).heightIn(min = 50.dp).clip(CircleShape)
                        .selectable(selected, role = Role.Tab) { onSelect(tab) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        tab.name, color = if (selected) Snow else Mist,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp,
                    )
                }
            }
        }
    }
}
