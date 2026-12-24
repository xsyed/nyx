package ca.scorptech.nyx.feature.insights

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.designsystem.*
import ca.scorptech.nyx.month.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Prepare the selected planet while another tab is open. Neighbors wait until
// the scene is actually shown. Neither ranking nor rendering blocks that tab.
@Composable
internal fun WarmInsights(spending: Spending, state: InsightsState) {
    val resources = LocalResources.current
    val choice = state.choice
    LaunchedEffect(state, spending, choice) {
        val picker = state.pickerFor(spending)
        val key = withContext(Dispatchers.Default) {
            val rows = picker.options(choice == 0L)
            rows.getOrNull(rows.focusIndex(choice))?.key
        } ?: return@LaunchedEffect
        PlanetTextures.load(resources, state.world(key).study)
    }
}

@Composable
internal fun InsightsScreen(
    month: Month, format: DisplayFormat, period: @Composable () -> Unit, state: InsightsState, direction: Int,
    showBudgets: () -> Unit, open: ((Long) -> Unit)?,
) {
    val pages = rememberSaveableStateHolder()
    val detail = state.detail
    when {
        state.goalsOpen -> pages.SaveableStateProvider("goals") {
            key(month.period) { GoalsScreen(month, format, period, state::back) }
        }
        detail != null -> key(month.period) {
            SpendingDetail(month, detail, state.split, format, period, state::back, open)
        }
        state.split -> pages.SaveableStateProvider("split") {
            key(month.period) { SpendingSplit(month.spending, format, period, state) }
        }
        else -> pages.SaveableStateProvider("planets") { Planets(month, format, period, state, direction, showBudgets) }
    }
}

@Composable
private fun Planets(
    month: Month, format: DisplayFormat, period: @Composable () -> Unit, state: InsightsState, direction: Int,
    showBudgets: () -> Unit,
) {
    val spending = month.spending
    val choice = state.choice
    val options = remember(spending, choice == 0L) { state.pickerFor(spending).options(choice == 0L) }
    val index = options.focusIndex(choice)
    val selected = options.getOrNull(index)
    val panel = state.panel
    val scroll = key(month.period) { rememberScrollState() }
    BoxWithConstraints(Modifier.fillMaxSize().then(if (panel != null) Modifier.alpha(.45f) else Modifier)) {
        val width = maxWidth
        Column(
            Modifier.verticalScroll(scroll).heightIn(min = maxHeight),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(Modifier.fillMaxWidth().heightIn(min = width * .93f)) {
                if (selected != null) Scene(state.world(selected.key), month.period, direction,
                    Modifier.matchParentSize().testTag("planetScene")
                        .alpha(if (LocalHighContrast.current || largeText) .32f else 1f),
                    previous = options.getOrNull(index - 1)?.let { state.world(it.key) },
                    next = options.getOrNull(index + 1)?.let { state.world(it.key) },
                    ambient = panel == null,
                )
                Column(
                    Modifier.padding(start = Edge, top = width * .2f, end = Edge).widthIn(max = width * .68f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (selected != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            InsightIcon(selected.label, selected.category?.id)
                            Text(selected.label, Modifier.padding(start = 8.dp), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        }
                        // Keep the headline clear of the illuminated edge of the planet.
                        BasicText(
                            format.money(selected.amount),
                            Modifier.widthIn(max = width * (if (largeText) .68f else .34f)),
                            style = TextStyle(color = Snow, fontFamily = Figures, letterSpacing = (-.05).em),
                            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 54.sp),
                            maxLines = 1,
                        )
                    }
                    if (selected == null || spending.total == 0L) {
                        Text("No spending", fontFamily = Figures, fontSize = if (selected == null) 28.sp else 16.sp)
                    }
                    if (selected != null) {
                        LabelWithIcon("View entries", Icons.Outlined.ChevronRight,
                            Modifier.clickable(role = Role.Button) { state.detail = selected.key }, trailing = true)
                    }
                }
            }
            Column(Modifier.padding(top = 30.dp)) {
                period()
                CategoryRail(options, index, state, month.period)
            }
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { state.split = true }
                .padding(horizontal = Edge), verticalAlignment = Alignment.CenterVertically) {
                LabelWithIcon("Spending split", Icons.Outlined.PieChartOutline)
                Spacer(Modifier.weight(1f))
                Text(format.money(spending.total), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Icon(Icons.Outlined.ChevronRight, null, Modifier.size(18.dp), tint = Mist)
            }
            Row(
                Modifier.fillMaxWidth().padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally),
            ) {
                LabelWithIcon("Budgets", Icons.Outlined.AccountBalanceWallet, Modifier.clickable {
                    if (month.budgets.allocated > 0) showBudgets() else state.panel = Panel.Budgets
                })
                LabelWithIcon("Goals", Icons.Outlined.TrackChanges, Modifier.clickable { state.goalsOpen = true })
            }
        }
    }
    if (panel != null) InsightsPanel(panel, month, format, options, state)
}

@Composable
private fun CategoryRail(rows: List<Bucket>, index: Int, state: InsightsState, period: String) {
    val selected = rows.getOrNull(index)?.key
    val list = rememberLazyListState()
    val version = state.selectionVersion
    var centeredVersion by rememberSaveable(period) { mutableIntStateOf(-1) }
    var centeredIndex by rememberSaveable(period) { mutableIntStateOf(-1) }
    LaunchedEffect(index, version, period) {
        if (centeredVersion == version && centeredIndex == index) return@LaunchedEffect
        if (index < 0) {
            if (list.canScrollBackward) list.scrollToItem(0)
            return@LaunchedEffect
        }
        centeredVersion = version
        centeredIndex = index
        // Jump directly to distant search results. Measure the expanded chip before centering it.
        withFrameNanos { }
        if (list.layoutInfo.visibleItemsInfo.none { it.key == selected }) list.scrollToItem(index)
        val layout = list.layoutInfo
        val item = layout.visibleItemsInfo.find { it.key == selected } ?: return@LaunchedEffect
        val offset = (item.size - layout.viewportSize.width) / 2
        if (item.offset + offset != 0 && (index > 0 || list.canScrollBackward)) {
            list.animateScrollToItem(index, offset)
        }
    }
    Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(Modifier.weight(1f).graphicsLayer().testTag("categoryRail"), state = list, verticalAlignment = Alignment.CenterVertically) {
            items(rows, key = { it.key }) { row ->
                val active = row.key == selected
                CategoryChip(row, active, state)
            }
        }
        LabelWithIcon("All", Icons.Outlined.GridView,
            Modifier.padding(start = 10.dp).widthIn(min = 48.dp).clickable { state.panel = Panel.Categories })
    }
}

@Composable
private fun CategoryChip(row: Bucket, active: Boolean, state: InsightsState) {
    val select = Modifier.selectable(active, role = Role.RadioButton) { state.choose(row.key) }
    if (active) {
        val color = state.world(row.key).study.tint
        Row(
            Modifier.widthIn(min = 48.dp, max = 164.dp).heightIn(min = 48.dp).clip(CircleShape)
                .background(color.copy(.19f)).glass(true).then(select).padding(horizontal = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InsightIcon(row.label, row.category?.id)
            Text(row.label, Modifier.padding(start = 10.dp), maxLines = 1,
                overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
        }
    } else {
        Box(Modifier.size(48.dp).then(select), contentAlignment = Alignment.Center) {
            InsightIcon(row.label, row.category?.id)
        }
    }
}

// Thin outlines on a 24-unit grid. Reserve the grid symbol for the fixed All button.
@Composable
internal fun InsightIcon(name: String, id: Long?) {
    val (outline, tint) = when (name) {
        "Housing" -> "M3 10 L12 3 L21 10 V21 H15 V14 H9 V21 H3 Z" to Ice
        "Travel" -> "M3 7 L5 6 L13 9 L18 4 Q22 1 21 6 L16 11 L19 19 L17 21 L12 14 L8 18 L8 21 L6 22 L5 19 L2 18 L3 16 H6 L10 12 Z" to Color(0xFF51F9DE)
        "Food" -> "M3 3 V10 Q3 13 6 13 Q9 13 9 10 V3 M6 3 V22 M20 22 V3 Q15 6 15 15 H20" to Color(0xFFFFC788)
        "Transport" -> "M5 18 V6 Q5 3 8 3 H16 Q19 3 19 6 V18 Z M5 12 H19 M8 15 H9 M15 15 H16 M8 18 L5 22 M16 18 L19 22" to Color(0xFF66BBFF)
        "Other" -> {
            Icon(Icons.Outlined.MoreHoriz, name, Modifier.size(18.dp), tint = Mist)
            return
        }
        else -> {
            CategoryIcon(name, id = id)
            return
        }
    }
    val path = remember(outline) { PathParser().parsePathString(outline).toPath() }
    Canvas(Modifier.size(18.dp).semantics { contentDescription = name }) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, tint, style = Stroke(1.55f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun LabelWithIcon(label: String, icon: ImageVector, modifier: Modifier = Modifier, trailing: Boolean = false) {
    Row(modifier.heightIn(min = 48.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (!trailing) Icon(icon, null, Modifier.size(18.dp), tint = Ice)
        Text(label, fontSize = 14.sp, color = Mist)
        if (trailing) Icon(icon, null, Modifier.size(16.dp), tint = Mist)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InsightsPanel(
    panel: Panel, month: Month, format: DisplayFormat, options: List<Bucket>, state: InsightsState,
) {
    val dismiss = { state.panel = null }
    ModalBottomSheet(
        onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF090914), contentColor = Snow, dragHandle = null,
    ) {
        val entrance = remember { Animatable(0f) }
        LaunchedEffect(Unit) { entrance.animateTo(1f, tween(270)) }
        Column(
            Modifier.fillMaxWidth().then(if (panel == Panel.Categories) Modifier.fillMaxHeight(.75f) else Modifier)
                .graphicsLayer { alpha = entrance.value }
                .background(Brush.linearGradient(listOf(Color(0xFF1D1C2D), Color.Transparent)))
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(panel.name, Modifier.weight(1f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                Text(format.monthName(month.period), color = Mist, fontSize = 14.sp)
                IconButton(onClick = dismiss) { Icon(Icons.Outlined.Close, "Close", Modifier.size(20.dp)) }
            }
            when (panel) {
                Panel.Budgets -> Text(if (month.budgets.allocated == 0L) "No category budgets"
                    else format.money(month.budgets.left) + " left")
                Panel.Categories -> Search(options, format, state)
            }
        }
    }
}

@Composable
private fun Search(options: List<Bucket>, format: DisplayFormat, state: InsightsState) {
    var query by remember { mutableStateOf("") }
    OutlinedTextField(
        query, { query = it }, Modifier.fillMaxWidth().testTag("categorySearch"),
        placeholder = { Text("Search ${options.size} categories", color = Mist) },
        leadingIcon = { Icon(Icons.Outlined.Search, "Search categories", Modifier.size(18.dp)) },
        singleLine = true, shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(unfocusedBorderColor = Ice, unfocusedContainerColor = Snow.copy(.04f)),
    )
    Spacer(Modifier.height(10.dp))
    val matches = remember(options, query) {
        val term = query.trim()
        if (term.isEmpty()) options else options.filter { it.label.contains(term, ignoreCase = true) }
    }
    if (matches.isEmpty()) Text("No matching categories")
    key(query) {
        LazyColumn {
            items(matches, key = { it.key }) { row ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { state.choose(row.key) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(32.dp).background(state.world(row.key).study.tint.copy(.12f), CircleShape),
                        contentAlignment = Alignment.Center) { InsightIcon(row.label, row.category?.id) }
                    Text(row.label, Modifier.weight(1f).padding(horizontal = 12.dp))
                    Text(format.money(row.amount), color = Snow.copy(.84f))
                }
            }
        }
    }
}
