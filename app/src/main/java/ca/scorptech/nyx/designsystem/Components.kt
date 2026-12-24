package ca.scorptech.nyx.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.month.Entry

internal val Edge = 26.dp

internal val largeText: Boolean
    @Composable get() = LocalDensity.current.fontScale >= 1.5f

@Composable
internal fun AccentLine(modifier: Modifier) {
    Spacer(
        modifier.width(48.dp).height(1.dp)
            .background(Brush.horizontalGradient(listOf(Color.Transparent, Ice, Color.Transparent))),
    )
}

@Composable
internal fun Period(label: String, previous: Boolean, next: Boolean, step: (Int) -> Unit, refreshing: Boolean) {
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { step(-1) }, enabled = previous) {
                Icon(Icons.Outlined.ChevronLeft, "Previous month", Modifier.size(18.dp))
            }
            Text(label, Modifier.weight(1f, fill = false).padding(horizontal = 14.dp),
                fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { step(1) }, enabled = next) {
                Icon(Icons.Outlined.ChevronRight, "Next month", Modifier.size(18.dp))
            }
        }
        val accent = Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp)
        if (refreshing) {
            LinearProgressIndicator(
                accent.width(48.dp).height(2.dp).semantics { contentDescription = "Refreshing month" },
                color = Ice, trackColor = Ice.copy(.2f),
            )
        } else AccentLine(accent)
    }
}

@Composable
internal fun Orb(icon: ImageVector, color: Color, diameter: Dp) {
    Box(
        Modifier.size(diameter).background(Color(0xFF0B0B13), CircleShape)
            .background(
                Brush.linearGradient(listOf(color.copy(.18f), color.copy(.018f))),
                CircleShape,
            ).glass(),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, Modifier.size(19.dp), tint = color)
    }
}

@Composable
internal fun CategoryIcon(name: String, orb: Boolean = false, id: Long? = null) {
    val (icon, tint) = when (name) {
        "Transport" -> Icons.Outlined.Train to Color(0xFF66BBFF)
        "Income" -> Icons.Outlined.AccountBalanceWallet to Mint
        "Food" -> Icons.Outlined.Restaurant to Color(0xFFFFC788)
        "Gifts" -> Icons.Outlined.CardGiftcard to Color(0xFFFF9888)
        "Housing" -> Icons.Outlined.Home to Ice
        "Travel" -> Icons.Outlined.Flight to Color(0xFF51F9DE)
        "Books" -> Icons.Outlined.MenuBook to Color(0xFF859CFC)
        "Childcare" -> Icons.Outlined.ChildCare to Color(0xFF9AA8FF)
        "Clothes" -> Icons.Outlined.Checkroom to Color(0xFF88E6EC)
        "Coffee" -> Icons.Outlined.LocalCafe to Color(0xFFFFDFA3)
        "Concerts" -> Icons.Outlined.ConfirmationNumber to Color(0xFFF8D580)
        "Dining out" -> Icons.Outlined.DinnerDining to Color(0xFFFDAA80)
        "Donations" -> Icons.Outlined.FavoriteBorder to Color(0xFF74D8E2)
        "Education" -> Icons.Outlined.School to Color(0xFFA4B6FF)
        "Electricity" -> Icons.Outlined.Bolt to Coral
        "Fitness" -> Icons.Outlined.FitnessCenter to Mint
        "Health" -> Icons.Outlined.MonitorHeart to Mint
        "Hobbies" -> Icons.Outlined.Palette to Ice
        "Insurance" -> Icons.Outlined.Shield to Color(0xFFBFD6EB)
        "Internet" -> Icons.Outlined.Wifi to Color(0xFFA3F6FF)
        "Personal care" -> Icons.Outlined.Spa to Coral
        "Pets" -> Icons.Outlined.Pets to Color(0xFFFAB680)
        "Phone" -> Icons.Outlined.Smartphone to Color(0xFF55C6FE)
        "Subscriptions" -> Icons.Outlined.Subscriptions to Ice
        "Other" -> Icons.Outlined.MoreHoriz to Mist
        "Unassigned" -> Icons.Outlined.Remove to Mist
        else -> {
            if (id != null) {
                MiniPlanet(id, if (orb) null else name, orb)
                return
            }
            Icons.Outlined.RadioButtonUnchecked to Mist
        }
    }
    if (orb) Orb(icon, tint, 36.dp) else Icon(icon, name, Modifier.size(20.dp), tint)
}

@Composable
internal fun EntryRow(
    entry: Entry, format: DisplayFormat, period: String, recent: Boolean = false, onOpen: ((Long) -> Unit)?,
) {
    val (color, sign) = when (entry.direction) {
        "income" -> Mint to "+"
        "expense" -> Coral to "−"
        else -> Mist to ""
    }
    val name = when (entry.direction) {
        "income" -> entry.category?.name ?: "Income"
        "expense" -> entry.category?.name ?: "Uncategorized"
        else -> "Unassigned"
    }
    val stacked = largeText
    val outsideMonth = !entry.date.startsWith(period)
    val dateOnly = recent && !outsideMonth && (entry.category != null || entry.direction == "income")
    val detail = when {
        outsideMonth -> "$name · ${format.day(entry.date)}, ${entry.date.take(4)} · Assigned to ${format.month(period)}"
        dateOnly -> format.day(entry.date)
        recent -> "$name · ${format.day(entry.date)}"
        else -> name
    }
    val value = remember(format, entry.amount, sign) { sign + format.money(entry.amount, cents = true) }
    val amount: @Composable () -> Unit = {
        Text(value, color = color, fontFamily = Figures, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .then(if (onOpen == null) Modifier else Modifier.clickable { onOpen(entry.id) })
            .semantics(mergeDescendants = onOpen == null) {
                if (dateOnly) stateDescription = name
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(name, orb = true, id = entry.category?.id)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 5.dp),
            verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(entry.description, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 19.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = Mist, fontSize = 12.sp, lineHeight = 16.sp,
                maxLines = if (outsideMonth || stacked) Int.MAX_VALUE else 1, overflow = TextOverflow.Ellipsis)
            if (stacked) amount()
        }
        if (!stacked) amount()
    }
}

@Composable
internal fun BudgetBar(spent: Long, limit: Long, tint: Color = Ice) {
    val fraction = if (limit > 0) (spent.toFloat() / limit).coerceIn(0f, 1f) else 0f
    val color = if (spent > limit) Coral else tint
    Box(Modifier.fillMaxWidth().height(6.dp).background(Snow.copy(.11f), CircleShape)) {
        val fill = Brush.verticalGradient(listOf(Snow.copy(.85f), color, color.copy(.75f)))
        Spacer(Modifier.fillMaxHeight().fillMaxWidth(fraction).background(fill, CircleShape))
    }
}
