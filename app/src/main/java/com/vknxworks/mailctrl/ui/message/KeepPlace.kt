package com.vknxworks.mailctrl.ui.message

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/**
 * How far a message is scrolled, found again when you come back from writing an answer (its page is built anew then, and
 * web views have no height until they have loaded: an ordinary scroll state ends up at the top) and when the phone is
 * turned. The place is kept as a part of the whole: turned, the same text is higher or lower.
 */
@Composable
fun rememberPlace(): ScrollState {
    val scroll = remember { ScrollState(0) }
    var place by rememberSaveable { mutableFloatStateOf(0f) }
    LaunchedEffect(LocalWindowInfo.current.containerSize.width) {
        val wanted = place
        if (wanted > 0f) withTimeoutOrNull(FIND_MS) {
            val finding = launch {
                snapshotFlow { scroll.maxValue }.collect { max ->
                    if (max == Int.MAX_VALUE) return@collect // not laid out yet
                    try {
                        scroll.scrollTo((wanted * max).roundToInt())
                    } catch (e: CancellationException) {
                        coroutineContext.ensureActive() // only the scrolling was cut off
                    }
                }
            }
            // Your own finger goes first.
            scroll.interactionSource.interactions.first { it is DragInteraction.Start }
            finding.cancel()
        }
        snapshotFlow { scroll.value to scroll.maxValue }.collect { (now, max) -> if (max in 1 until Int.MAX_VALUE) place = now.toFloat() / max }
    }
    return scroll
}

private const val FIND_MS = 3_000L
