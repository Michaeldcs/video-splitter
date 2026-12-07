package com.videosplitter.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Palette taken from the mockups: graphite background, glass white, iOS yellow accent. */
object VsColors {
    val Background = Color(0xFF1C1F25)
    val BackgroundTop = Color(0xFF2A2E36)
    val BackgroundBottom = Color(0xFF15171B)
    val Yellow = Color(0xFFFFD60A)
    val YellowDeep = Color(0xFFF5C400)
    val OnYellow = Color(0xFF1A1A1A)
    val Text = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xFFF5F5F7).copy(alpha = 0.62f)
    val TextTertiary = Color(0xFFF5F5F7).copy(alpha = 0.40f)
    val Glass = Color.White.copy(alpha = 0.075f)
    val GlassStrong = Color.White.copy(alpha = 0.13f)
    val GlassBorder = Color.White.copy(alpha = 0.16f)
    val GlassHighlight = Color.White.copy(alpha = 0.22f)
    val Success = Color(0xFF34C759)
    val Danger = Color(0xFFFF453A)
    val GlowTeal = Color(0xFF2E7C8A)
    val GlowAmber = Color(0xFFB0832B)
}

private val colors = darkColorScheme(
    primary = VsColors.Yellow,
    onPrimary = VsColors.OnYellow,
    secondary = VsColors.Yellow,
    background = VsColors.Background,
    onBackground = VsColors.Text,
    surface = Color(0xFF24272E),
    onSurface = VsColors.Text,
    surfaceVariant = Color(0xFF2C3038),
    onSurfaceVariant = VsColors.TextSecondary,
    error = VsColors.Danger,
)

/** SF-like system type ramp (the platform sans serif, iOS sizes). */
private val typography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 17.sp),
    bodyMedium = TextStyle(fontSize = 15.sp),
    bodySmall = TextStyle(fontSize = 13.sp),
    labelLarge = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium),
)

@Composable
fun VideoSplitterTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = colors, typography = typography, content = content)
}
