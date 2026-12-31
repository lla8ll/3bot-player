package dev.bot3.player.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

/** 3bot brand palette (same identity as the 3bot apps family). */
object Bot3Colors {
    val Navy = Color(0xFF060733)
    val NavyCard = Color(0xFF0D0D45)
    val NavyCardFocused = Color(0xFF17176B)
    val Cyan = Color(0xFF04FBF7)
    val Sky = Color(0xFF05C1FB)
    val Blue = Color(0xFF0549B6)
    val Violet = Color(0xFF4011AC)
    val Magenta = Color(0xFFCB16FB)
    val Backdrop = Brush.linearGradient(listOf(NavyCardFocused, Navy, Navy, Violet.copy(alpha = 0.32f)))
    val TextPrimary = Color(0xFFF4F6FF)
    val TextSecondary = Color(0xFFB9C0E8)
}

private val Bot3ColorScheme = darkColorScheme(
    primary = Bot3Colors.Cyan,
    secondary = Bot3Colors.Sky,
    tertiary = Bot3Colors.Magenta,
    background = Bot3Colors.Navy,
    surface = Bot3Colors.NavyCard,
    surfaceVariant = Bot3Colors.NavyCardFocused,
    onBackground = Bot3Colors.TextPrimary,
    onSurface = Bot3Colors.TextPrimary,
    onPrimary = Bot3Colors.Navy
)

@Composable
fun ThreeBotPlayerTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(colorScheme = Bot3ColorScheme, content = content)
    }
}
