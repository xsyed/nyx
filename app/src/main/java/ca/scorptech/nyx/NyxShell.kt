package ca.scorptech.nyx

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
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
import ca.scorptech.nyx.month.Month
import java.util.Locale

internal enum class Tab { Balance, Activity, Insights }

@Composable
internal fun NyxShell(month: Month, locale: Locale, start: Tab) {
    val nav = rememberNavController()
    val current by nav.currentBackStackEntryAsState()
    val format = remember(locale) { DisplayFormat(locale) }
    fun select(tab: Tab) {
        if (current?.destination?.route == tab.name) return
        nav.navigate(tab.name) {
            popUpTo(Tab.Balance.name) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(Modifier.fillMaxSize().starField()) {
        Column(Modifier.safeDrawingPadding()) {
            NavHost(
                nav, startDestination = Tab.Balance.name, modifier = Modifier.weight(1f),
                enterTransition = { EnterTransition.None }, exitTransition = { ExitTransition.None },
            ) {
                composable(Tab.Balance.name) {
                    BalanceScreen(month, format) { select(Tab.Activity) }
                }
                composable(Tab.Activity.name) { ActivityScreen(month, format) }
                composable(Tab.Insights.name) { InsightsScreen(month, format) }
            }
            Dock(current?.destination?.route ?: Tab.Balance.name, ::select)
        }
    }
    LaunchedEffect(start) {
        if (start != Tab.Balance) select(start)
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
