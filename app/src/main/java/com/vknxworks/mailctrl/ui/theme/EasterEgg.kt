package com.vknxworks.mailctrl.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

// Ctrl easter eggs: small hidden surprises. The same file in every Ctrl app; each app decides what
// sets one off. An egg plays over the whole screen for a moment (confetti, a short line of text, a
// burst of colour or falling green code) and then goes away by itself. It never changes any data.

/** How an egg looks. */
enum class EggKind { Confetti, Note, Matrix, Disco, Gold, Creeper }

/** A handle to fire an egg; get one with [rememberEgg]. */
class Egg internal constructor() {
    internal var shot by mutableStateOf<EggShot?>(null)

    /** Plays the egg: [kind] over the whole screen, with [text] in a small bubble at the top if given. */
    fun fire(text: String? = null, kind: EggKind = EggKind.Confetti) {
        shot = EggShot(text, kind, System.nanoTime())
    }
}

internal data class EggShot(val text: String?, val kind: EggKind, val id: Long)

/** Puts the egg overlay in place (it shows only while an egg plays) and returns the handle to fire it. */
@Composable
fun rememberEgg(): Egg {
    val egg = remember { Egg() }
    val shot = egg.shot
    if (shot != null) {
        val haptics = LocalHapticFeedback.current
        LaunchedEffect(shot.id) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            kotlinx.coroutines.delay(if (shot.kind == EggKind.Matrix) 3400 else 2800)
            if (egg.shot?.id == shot.id) egg.shot = null
        }
        Popup(popupPositionProvider = FullWindow, properties = PopupProperties(focusable = false, clippingEnabled = false)) {
            EggOverlay(shot)
        }
    }
    return egg
}

private object FullWindow : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

@Composable
private fun EggOverlay(shot: EggShot) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val fade = remember(shot.id) { Animatable(1f) }
    LaunchedEffect(shot.id) {
        kotlinx.coroutines.delay(if (shot.kind == EggKind.Matrix) 2800 else 2200)
        fade.animateTo(0f, tween(500))
    }
    Box(Modifier.fillMaxSize().alpha(fade.value)) {
        when (shot.kind) {
            EggKind.Confetti -> Confetti(shot.id, listOf(primary, tertiary, Color(0xFFFFD54F), Color.White, Color(0xFFFF8A80)))
            EggKind.Matrix -> MatrixRain(shot.id)
            EggKind.Disco -> Disco(shot.id)
            EggKind.Gold -> Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0x66FFD54F), Color.Transparent))))
            EggKind.Creeper -> CreeperFace()
            EggKind.Note -> Unit
        }
        if (shot.text != null) {
            val pop = remember(shot.id) { Animatable(0.6f) }
            LaunchedEffect(shot.id) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
            Text(
                shot.text,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 18.dp, start = 24.dp, end = 24.dp)
                    .scale(pop.value)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            )
        }
    }
}

/** A frame clock in seconds since the egg started. */
@Composable
private fun eggTime(id: Long): Float {
    var t by remember(id) { mutableStateOf(0f) }
    LaunchedEffect(id) {
        val start = withFrameNanos { it }
        while (true) withFrameNanos { t = (it - start) / 1e9f }
    }
    return t
}

@Composable
private fun Confetti(id: Long, colors: List<Color>) {
    val t = eggTime(id)
    val bits = remember(id) {
        val r = Random(id)
        List(90) {
            val a = (-PI / 2 + (r.nextFloat() - 0.5f) * 2.2f).toFloat()
            val v = 900f + r.nextFloat() * 900f
            Bit(cos(a) * v, sin(a) * v, colors[r.nextInt(colors.size)], r.nextFloat() * 360f, (r.nextFloat() - 0.5f) * 720f, 6f + r.nextFloat() * 8f)
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        val origin = Offset(size.width / 2f, size.height * 0.38f)
        bits.forEach { b ->
            val x = origin.x + b.vx * t
            val y = origin.y + b.vy * t + 1500f * t * t
            rotate(b.spin + b.turn * t, Offset(x, y)) {
                drawRect(b.color, Offset(x - b.size / 2, y - b.size / 4), Size(b.size, b.size / 2))
            }
        }
    }
}

private data class Bit(val vx: Float, val vy: Float, val color: Color, val spin: Float, val turn: Float, val size: Float)

@Composable
private fun MatrixRain(id: Long) {
    val t = eggTime(id)
    val cols = remember(id) { val r = Random(id); List(28) { Triple(r.nextFloat(), 0.6f + r.nextFloat() * 1.2f, r.nextInt(1000)) } }
    Box(Modifier.fillMaxSize().background(Color(0xCC000000))) {
        cols.forEach { (x, speed, seed) ->
            val r = Random(seed)
            val glyphs = String(CharArray(14) { "ｱｲｳｴｵｶｷｸｹｺ01ﾊﾋﾌﾍﾎ".random(r) })
            Text(
                glyphs.toCharArray().joinToString("\n"),
                color = Color(0xFF3CFF7A),
                fontFamily = FontFamily.Monospace,
                fontSize = 14.sp,
                lineHeight = 16.sp,
                modifier = Modifier.offsetFraction(x, -0.4f + t * speed * 0.45f),
            )
        }
    }
}

/** Places this element at a fraction of the screen's width and height (used by the falling code). */
private fun Modifier.offsetFraction(fx: Float, fy: Float): Modifier = this.then(
    Modifier.layout { measurable, constraints ->
        val p = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(constraints.maxWidth, constraints.maxHeight) {
            p.place((constraints.maxWidth * fx).toInt(), (constraints.maxHeight * fy).toInt())
        }
    },
)

/** A blocky green face, 8 by 8 squares, in the middle of the screen. */
@Composable
private fun CreeperFace() {
    val rows = listOf("........", ".XX..XX.", ".XX..XX.", "...XX...", "..XXXX..", "..XXXX..", "..X..X..", "........")
    Box(Modifier.fillMaxSize().background(Color(0x99000000)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.padding(64.dp).fillMaxSize()) {
            val cell = minOf(size.width, size.height) / 8f
            val left = (size.width - cell * 8) / 2
            val top = (size.height - cell * 8) / 2
            for (y in 0 until 8) for (x in 0 until 8) {
                val dark = rows[y][x] == 'X'
                val shade = if (dark) Color(0xFF0B0F0B) else if ((x * 7 + y * 3) % 5 == 0) Color(0xFF4CAF50) else Color(0xFF66BB6A)
                drawRect(shade, Offset(left + x * cell, top + y * cell), Size(cell + 1, cell + 1))
            }
        }
    }
}

@Composable
private fun Disco(id: Long) {
    val t = eggTime(id)
    val hue = (t * 360f * 1.5f) % 360f
    Box(Modifier.fillMaxSize().background(Color.hsv(hue, 0.8f, 1f).copy(alpha = 0.28f)))
}

/**
 * Counts quick taps on this element without taking them from its normal click: after [count] taps,
 * each within [windowMs] of the previous one, [onSecret] runs.
 */
fun Modifier.secretTaps(count: Int = 7, windowMs: Long = 600, onSecret: () -> Unit): Modifier = composed {
    var taps by remember { mutableStateOf(0) }
    var last by remember { mutableLongStateOf(0L) }
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            if (waitForUpOrCancellation() != null) {
                val now = System.currentTimeMillis()
                taps = if (now - last <= windowMs) taps + 1 else 1
                last = now
                if (taps >= count) {
                    taps = 0
                    onSecret()
                }
            }
        }
    }
}

/** Runs [onSecret] when this element is held down for [ms] milliseconds, without taking its normal clicks. */
fun Modifier.secretHold(ms: Long = 800, onSecret: () -> Unit): Modifier = composed {
    pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            val up = kotlinx.coroutines.withTimeoutOrNull(ms) { waitForUpOrCancellation() }
            if (up == null) onSecret()
        }
    }
}

/**
 * Remembers the last few steps of something the user does (buttons pressed, keys) and runs [onMatch]
 * when they end with [sequence].
 */
class SecretSequence<T>(private val sequence: List<T>, private val onMatch: () -> Unit) {
    private val recent = ArrayDeque<T>()

    fun step(value: T) {
        recent.addLast(value)
        while (recent.size > sequence.size) recent.removeFirst()
        if (recent.toList() == sequence) {
            recent.clear()
            onMatch()
        }
    }
}
