package com.vknxworks.mailctrl.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Ctrl / Pulse additions to the shared palette: the strong pill used for main buttons, selected chips and
 * the selected tab (white in dark mode, near-black in light), and the soft indigo glow behind each screen.
 */
object PulseColors {
    val Strong: Color @Composable @ReadOnlyComposable get() = if (LocalCtrlColors.current.isDark) Color(0xFFF4F5F7) else Color(0xFF111216)
    val OnStrong: Color @Composable @ReadOnlyComposable get() = if (LocalCtrlColors.current.isDark) Color(0xFF000000) else Color(0xFFFFFFFF)
    /** The app's accent, used for the glow. */
    val Glow = Color(0xFF818CF8)
}

/** The soft accent glow behind the top of a screen. */
fun Modifier.pulseGlow(dark: Boolean): Modifier = drawBehind {
    val r = size.width * 0.95f
    val c = Offset(size.width * 0.25f, 40.dp.toPx())
    drawCircle(
        Brush.radialGradient(0f to PulseColors.Glow.copy(alpha = if (dark) 0.20f else 0.16f), 1f to Color.Transparent, center = c, radius = r),
        radius = r,
        center = c,
    )
}
