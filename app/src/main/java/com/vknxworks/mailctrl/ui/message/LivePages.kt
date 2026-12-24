package com.vknxworks.mailctrl.ui.message

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.max

/**
 * Which pages of a message have a web view right now. Every page of a message is a web view of its own, and a message
 * can have any number of pages: only the [MAX] nearest to the screen have one. A page that has none keeps the height it
 * had, so nothing moves while you scroll.
 *
 * Positions are in pixels from the top of the window. No Android code, so it's tested on the computer.
 */
class LivePages(val count: Int) {
    private class Place(val top: Float, val height: Int)

    private val places = arrayOfNulls<Place>(count)

    /** The pages with a web view: the first ones, until it's known where they are. */
    var live: Set<Int> by mutableStateOf((0 until minOf(count, MAX)).toSet())
        private set

    /** Page [index] is at [top] and [height] high, in a window of [window] high. */
    fun placed(index: Int, top: Float, height: Int, window: Int) {
        if (count <= MAX || index !in places.indices) return
        places[index] = Place(top, height)
        // One of them is laid out after the other: only when they all are is there something to choose from.
        if (places.any { it == null }) return
        val next = places.indices.sortedBy { distance(places[it]!!, window) }.take(MAX).toSet()
        if (next != live) live = next
    }

    /** How far a page is out of the window; 0 when some of it is in there. */
    private fun distance(p: Place, window: Int): Float = max(0f, max(-(p.top + p.height), p.top - window))

    companion object {
        /** Web views at the same time, whatever a message is made of. */
        const val MAX = 8

        /** The least height of a page, in a window of [window]: never more than [MAX] of them are in it at once. */
        fun leastHeight(count: Int, window: Float, usual: Float): Float = if (count <= MAX) usual else max(usual, window / (MAX - 1))
    }
}
