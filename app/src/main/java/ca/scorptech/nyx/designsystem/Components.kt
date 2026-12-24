package ca.scorptech.nyx.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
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
internal fun Period(label: String, previous: Boolean, next: Boolean, step: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { step(-1) }, enabled = previous) {
                Icon(Icons.Outlined.ChevronLeft, "Previous month", Modifier.size(18.dp))
            }
            Text(label, Modifier.weight(1f, fill = false).padding(horizontal = 14.dp), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            IconButton(onClick = { step(1) }, enabled = next) {
                Icon(Icons.Outlined.ChevronRight, "Next month", Modifier.size(18.dp))
            }
        }
        AccentLine(Modifier.align(Alignment.BottomCenter).padding(bottom = 9.dp))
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
internal fun CategoryIcon(name: String, orb: Boolean = false) {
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
        else -> Icons.Outlined.GridView to Color(0xFFC5CDEB)
    }
    if (orb) Orb(icon, tint, 40.dp) else Icon(icon, name, Modifier.size(20.dp), tint)
}

@Composable
internal fun EntryRow(
    entry: Entry, format: DisplayFormat, period: String, recent: Boolean = false, onOpen: ((Long) -> Unit)?,
) {
    val (color, direction, sign) = when (entry.direction) {
        "income" -> Triple(Mint, Icons.Outlined.SouthWest, "+")
        "expense" -> Triple(Coral, Icons.Outlined.NorthEast, "−")
        else -> Triple(Mist, null, "")
    }
    val name = when (entry.direction) {
        "income" -> entry.category?.name ?: "Income"
        "expense" -> entry.category?.name ?: "Uncategorized"
        else -> "Unassigned"
    }
    val detail = when {
        !entry.date.startsWith(period) -> "$name · ${format.day(entry.date)}, ${entry.date.take(4)} · Assigned to ${format.month(period)}"
        recent -> "$name · ${format.day(entry.date)}"
        else -> name
    }
    val stacked = largeText
    val amount: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!recent && direction != null) Icon(direction, null, Modifier.size(16.dp).padding(end = 2.dp), color)
            Text(sign + format.money(entry.amount, cents = true),
                if (stacked) Modifier.fillMaxWidth() else Modifier,
                color = color, fontWeight = FontWeight.Medium)
        }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = if (recent) 60.dp else 65.dp)
            .then(if (onOpen == null) Modifier.semantics(mergeDescendants = true) {}
                else Modifier.clickable { onOpen(entry.id) }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (recent) Orb(direction ?: Icons.Outlined.Remove, color, 35.dp) else CategoryIcon(name, orb = true)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp, vertical = if (stacked) 6.dp else 0.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(entry.description, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, color = Mist, fontSize = 13.sp)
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
