package ca.scorptech.nyx.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ca.scorptech.nyx.R

internal val Night = Color(0xFF010205)
internal val Snow = Color(0xFFF9F8FF)
internal val Mist = Color(0xFFAFAEC7)
internal val Ice = Color(0xFFBBA5FF)
internal val Mint = Color(0xFF64EFBC)
internal val Coral = Color(0xFFFF947B)
internal val Figures = FontFamily(Font(R.font.instrument_sans, FontWeight.Medium))
private val Copy = FontFamily(
    Font(R.font.dm_sans),
    Font(R.font.dm_sans, FontWeight.Medium),
    Font(R.font.dm_sans, FontWeight.SemiBold),
    Font(R.font.dm_sans, FontWeight.Bold),
)
private val Scheme = darkColorScheme(background = Night, onBackground = Snow, primary = Ice)

@Composable
internal fun NyxTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme) {
        Surface(modifier = Modifier.fillMaxSize(), color = Night, contentColor = Snow) {
            ProvideTextStyle(TextStyle(fontFamily = Copy, fontSize = 15.sp), content)
        }
    }
}

@Composable
internal fun PrivacyCover() {
    Box(Modifier.fillMaxSize().background(Night).safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(R.drawable.nyx_mark), null, Modifier.size(98.dp), tint = Color.Unspecified)
            Text(stringResource(R.string.app_name), fontFamily = Figures, fontSize = 34.sp)
        }
    }
}

internal fun Modifier.glass(selected: Boolean = false): Modifier {
    val sheen = if (selected) 0.32f else 0.16f
    return background(
        Brush.verticalGradient(
            0f to Snow.copy(alpha = sheen),
            .52f to Snow.copy(alpha = .025f),
            1f to Ice.copy(alpha = if (selected) .16f else .04f),
        ),
        CircleShape,
    ).border(
        1.dp,
        Brush.verticalGradient(
            listOf(Snow.copy(alpha = sheen), Snow.copy(alpha = .055f), Ice.copy(alpha = sheen)),
        ),
        CircleShape,
    )
}
