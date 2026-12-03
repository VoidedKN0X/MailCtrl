package com.vknxworks.mailctrl.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource

// Ctrl Island, the series' look: true black (or light) with soft glows in the app's two hues behind
// everything, content in glass islands, and a floating tab bar that blurs what scrolls under it.
// The same file in every Ctrl app; with "Reduce transparency" on, glass becomes solid panels.

object IslandShapes {
    /** Cards and grouped lists. */
    val Island = RoundedCornerShape(28.dp)
    /** Small tiles and chips inside islands. */
    val Tile = RoundedCornerShape(12.dp)
}

/** The blur of the floating tab bar: the screen content registers as its source. */
object IslandHaze {
    val state = HazeState()
    internal var sources by mutableIntStateOf(0)
}

/** Marks the screen content as what the floating tab bar blurs. */
fun Modifier.islandSource(): Modifier = composed {
    DisposableEffect(Unit) {
        IslandHaze.sources++
        onDispose { IslandHaze.sources-- }
    }
    hazeSource(IslandHaze.state)
}

private val islandDark: Boolean
    @Composable @ReadOnlyComposable get() = LocalCtrlColors.current.isDark

/** The fill of a glass island (or the solid panel that replaces it with "Reduce transparency"). */
val glassFill: Color
    @Composable @ReadOnlyComposable get() {
        val dark = islandDark
        return when {
            PulseAccent.reduceTransparency -> if (dark) Color(0xFF141519) else Color.White
            dark -> Color.White.copy(alpha = 0.055f)
            else -> Color.White.copy(alpha = 0.66f)
        }
    }

/** The fill of floating bars: a little more solid than islands, so icons stay readable over anything. */
val glassBarFill: Color
    @Composable @ReadOnlyComposable get() {
        val dark = islandDark
        return when {
            PulseAccent.reduceTransparency -> if (dark) Color(0xFF1A1B20) else Color.White
            dark -> Color(0xFF1C1D22).copy(alpha = 0.62f)
            else -> Color.White.copy(alpha = 0.78f)
        }
    }

/** The hairline around glass. */
val glassEdge: Color
    @Composable @ReadOnlyComposable get() = if (islandDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)

/** A glass island: [glassFill], a 1dp hairline and a soft shine along the top, clipped to [shape]. Put it before padding. */
fun Modifier.glass(shape: Shape = IslandShapes.Island, fill: Color? = null): Modifier = composed {
    val dark = islandDark
    val f = fill ?: glassFill
    val edge = glassEdge
    val shine = if (dark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.8f)
    val solid = PulseAccent.reduceTransparency
    this
        .clip(shape)
        .background(f, shape)
        .drawBehind {
            if (!solid) {
                val h = 28.dp.toPx().coerceAtMost(size.height)
                drawRect(Brush.verticalGradient(0f to shine, 1f to Color.Transparent, endY = h), size = Size(size.width, h))
            }
        }
        .border(1.dp, edge, shape)
}

/**
 * Room inside a glass island: content laid out with only top and bottom padding (as on the open Pulse
 * look) gets 16dp at the sides too, so nothing touches the island's edge.
 */
fun Modifier.islandInset(padding: PaddingValues): Modifier =
    if (padding.calculateLeftPadding(LayoutDirection.Ltr) < 8.dp && padding.calculateTopPadding() > 0.dp) padding(horizontal = 16.dp) else this

fun Modifier.islandInset(@Suppress("UNUSED_PARAMETER") padding: Dp): Modifier = this

/** The floating tab bar's glass: a real blur of what scrolls under it, or a solid fill with "Reduce transparency". */
fun Modifier.islandBar(shape: Shape = RoundedCornerShape(percent = 50)): Modifier = composed {
    val fill = glassBarFill
    val bg = MaterialTheme.colorScheme.background
    val look = if (IslandHaze.sources > 0 && !PulseAccent.reduceTransparency) {
        Modifier.hazeEffect(IslandHaze.state, style = HazeStyle(backgroundColor = bg, tints = listOf(HazeTint(fill)), blurRadius = 24.dp, noiseFactor = 0f))
    } else {
        Modifier.background(fill)
    }
    this.then(look).border(1.dp, glassEdge, shape)
}

/** A switch track that runs from [track] into the second hue when on. */
fun Modifier.islandTrack(checked: Boolean, track: Color, alpha: Float = 1f): Modifier = composed {
    val end by animateColorAsState(if (checked) PulseColors.Glow2 else track, label = "island-track")
    background(Brush.linearGradient(listOf(track.copy(alpha = track.alpha * alpha), end.copy(alpha = end.alpha * alpha))))
}

/** Wraps a switch's change so it ticks (on) or clicks (off) like the system switches. */
@Composable
fun islandToggle(onChange: (Boolean) -> Unit): (Boolean) -> Unit {
    val haptics = LocalHapticFeedback.current
    return {
        haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
        onChange(it)
    }
}

// ---------- Backdrop ----------

private fun DrawScope.glowBlob(color: Color, alpha: Float, center: Offset, radius: Float) {
    if (radius <= 0f) return
    drawCircle(Brush.radialGradient(0f to color.copy(alpha = alpha), 1f to Color.Transparent, center = center, radius = radius), radius = radius, center = center)
}

/**
 * The Island backdrop: [bg], then three glows in the two hues placed against the window (top left in
 * [a], right in [b], a faint one at the bottom in [a]). [origin] is where this element sits in the window and
 * [window] the window's size, so pieces drawn by different elements line up without seams.
 */
fun DrawScope.islandBackdrop(bg: Color, a: Color, b: Color, dark: Boolean, origin: Offset, window: Size) {
    drawRect(bg)
    val w = if (window.width > 0f) window.width else size.width
    val h = if (window.height > 0f) window.height else size.height
    val k = if (dark) 1f else 0.5f
    clipRect {
        glowBlob(a, 0.40f * k, Offset(w * 0.30f, h * 0.10f) - origin, w * 0.66f)
        glowBlob(b, 0.22f * k, Offset(w * 0.88f, h * 0.38f) - origin, w * 0.52f)
        glowBlob(a, 0.12f * k, Offset(w * 0.60f, h * 1.00f) - origin, w * 0.62f)
    }
}

/** Paints the Island backdrop behind this element, lined up with the rest of the window. */
fun Modifier.islandBackground(): Modifier = composed {
    val bg = MaterialTheme.colorScheme.background
    val a = PulseColors.Glow
    val b = PulseColors.Glow2
    val dark = islandDark
    var origin by remember { mutableStateOf(Offset.Zero) }
    var window by remember { mutableStateOf(Size.Zero) }
    this
        .onGloballyPositioned {
            origin = it.positionInWindow()
            val s = it.findRootCoordinates().size
            window = Size(s.width.toFloat(), s.height.toFloat())
        }
        .drawBehind { islandBackdrop(bg, a, b, dark, origin, window) }
}
