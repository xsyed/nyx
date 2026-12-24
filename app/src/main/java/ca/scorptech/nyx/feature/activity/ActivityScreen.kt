package ca.scorptech.nyx.feature.activity

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.Month

@Composable
internal fun ActivityScreen(month: Month, format: DisplayFormat, period: @Composable () -> Unit) {
    val dates = remember(month) { month.entries.groupBy { it.date } }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().height(119.dp)) {
            Planet(Modifier.fillMaxSize(), closeUp = false)
            Row(
                Modifier.fillMaxSize().padding(horizontal = Edge),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Activity", fontFamily = Figures, fontSize = 31.sp, letterSpacing = (-1.2).sp)
                Orb(Icons.Outlined.Add, Snow, 38.dp)
            }
        }
        period()
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = Edge, vertical = 10.dp)) {
            dates.forEach { (date, entries) ->
                item(key = date) {
                    val space = if (date == month.entries.first().date) 5.dp else 21.dp
                    Text(format.heading(date), Modifier.padding(top = space, bottom = 5.dp), color = Mist, fontSize = 13.sp)
                }
                items(entries, key = { it.id }) { EntryRow(it, format) }
            }
        }
    }
}
