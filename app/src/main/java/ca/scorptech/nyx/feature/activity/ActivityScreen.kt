package ca.scorptech.nyx.feature.activity

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.stopScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toIntSize
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.*

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ActivityScreen(
    state: MonthState, format: DisplayFormat, period: @Composable () -> Unit,
    refresh: () -> Unit, review: ((Long) -> Unit)?, onOpen: ((Long?) -> Unit)?,
    planet: State<ImageBitmap?>,
) {
    val month = state.snapshot
    Column(Modifier.fillMaxSize()) {
        val opacity = if (LocalHighContrast.current) .32f else 1f
        Box(Modifier.fillMaxWidth().height(PlanetHeight).drawBehind {
            planet.value?.let { drawImage(it, dstSize = size.toIntSize(), alpha = opacity) }
        }) {
            Row(
                Modifier.fillMaxSize().padding(start = Edge, end = Edge - 5.dp, top = 18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Activity", fontFamily = Figures, fontSize = 28.sp, letterSpacing = (-1).sp)
                if (onOpen != null && !month?.entries.isNullOrEmpty()) {
                    IconButton(onClick = { onOpen(null) }, modifier = Modifier.semantics { contentDescription = "Add entry" }) {
                        Orb(Icons.Outlined.Add, Snow, 38.dp)
                    }
                }
            }
        }
        period()
        if (month == null || month.entries.isEmpty()) {
            val label = format.monthName(state.period.toString())
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 72.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                when {
                    state.status == LoadStatus.Ready ||
                        (state.status == LoadStatus.Loading && month != null && !state.savedAwaitingRead) -> {
                        Box(Modifier.size(66.dp).glass(), contentAlignment = Alignment.Center) {
                            Text("◒", color = Ice, fontSize = 25.sp)
                        }
                        if (onOpen == null) {
                            Text("No entries in $label", Modifier.padding(top = 20.dp), fontFamily = Figures, fontSize = 22.sp)
                        } else {
                            Notice("No entries in $label", "Add your first income or expense.", "Add entry") { onOpen(null) }
                        }
                    }
                    state.status == LoadStatus.Failed -> {
                        Spacer(Modifier.width(34.dp).height(5.dp).background(Snow))
                        Notice("Couldn’t load $label", "Check your connection and try again.", "Try again", refresh)
                    }
                    state.status == LoadStatus.Stale -> Text("Month unavailable", color = Mist)
                    else -> Text("Loading…", color = Mist)
                }
            }
            return@Column
        }
        val count = month.possibleDuplicateCount
        val id = month.monthId
        if (count > 0 && id != null && id > 0) {
            val noun = if (count == 1) "duplicate" else "duplicates"
            val banner = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            val label = "$count possible $noun"
            Box(
                if (review == null) banner else banner.clickable(role = Role.Button) { review(id) },
                contentAlignment = Alignment.Center,
            ) {
                Text(if (review == null) label else "$label · Review on web", color = Ice, fontSize = 13.sp)
            }
        }
        val dates = month.activityGroups()
        // Prefetch and measure ahead of a fling, keeping a smaller buffer for quick reversals.
        val window = remember { LazyLayoutCacheWindow(aheadFraction = .75f, behindFraction = .35f) }
        val list = rememberLazyListState(cacheWindow = window)
        StopHiddenFling(list)
        LazyColumn(Modifier.fillMaxSize().preferredFrameRate(120f), state = list,
            contentPadding = PaddingValues(horizontal = Edge, vertical = 10.dp)) {
            dates.forEach { (date, entries) ->
                item(key = date, contentType = "date") {
                    val space = if (date == dates.keys.first()) 5.dp else 16.dp
                    val label = remember(format, date, month.period) {
                        val year = if (date.take(4) == month.period.take(4)) "" else ", ${date.take(4)}"
                        format.heading(date) + year
                    }
                    Text(label, Modifier.padding(top = space, bottom = 5.dp).semantics { heading() },
                        color = Subtle, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                items(entries, key = { it.id }, contentType = { "entry" }) { entry ->
                    LedgerEntryRow(entry, format, month.period, onOpen = onOpen)
                }
            }
        }
    }
}

@Composable
private fun StopHiddenFling(list: LazyListState) {
    if (!LocalTabVisible.current) LaunchedEffect(list) { list.stopScroll() }
}

@Composable
private fun Notice(title: String, detail: String, action: String, onClick: () -> Unit) {
    Spacer(Modifier.height(20.dp))
    Text(title, fontFamily = Figures, fontSize = 22.sp)
    Spacer(Modifier.height(6.dp))
    Text(detail, color = Mist, fontSize = 14.sp)
    Spacer(Modifier.height(22.dp))
    Text(action, Modifier.clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFFDFD5FF), Ice)))
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 28.dp, vertical = 17.dp),
        color = Night, fontWeight = FontWeight.Bold)
}
