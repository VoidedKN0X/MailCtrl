package com.vknxworks.mailctrl.ui.message

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LivePagesTest {
    /** Lays out pages of these heights under each other, scrolled by [scroll], as the message page does. */
    private fun LivePages.layOut(heights: List<Int>, scroll: Int, window: Int) {
        var y = 300 - scroll
        heights.forEachIndexed { i, h -> placed(i, y.toFloat(), h, window); y += h + 8 }
    }

    private fun visible(heights: List<Int>, scroll: Int, window: Int): Set<Int> {
        var y = 300 - scroll
        return heights.indices.filter { i -> (y + heights[i] > 0 && y < window).also { y += heights[i] + 8 } }.toSet()
    }

    @Test
    fun aFewPagesAllStay() {
        val p = LivePages(LivePages.MAX)
        p.layOut(List(LivePages.MAX) { 50_000 }, 390_000, 2000)
        assertEquals((0 until LivePages.MAX).toSet(), p.live)
    }

    /** However many, however high and wherever you are: never more than the limit, and all of what you see. */
    @Test
    fun whatIsOnScreenHasAWebViewAndNeverTooMany() {
        val window = 2000
        val least = LivePages.leastHeight(200, window.toFloat(), 210f).toInt() + 1
        for (count in listOf(9, 26, 200)) for (heights in listOf(List(count) { least }, List(count) { if (it % 3 == 0) 40_000 else least }, List(count) { least + it * 7 })) {
            val p = LivePages(count)
            assertEquals(LivePages.MAX, p.live.size)
            val end = heights.sum() + 8 * count
            for (scroll in (0..end step 517) + (end downTo 0 step 3301) + listOf(end, 0, end / 2)) {
                p.layOut(heights, scroll, window)
                assertEquals(LivePages.MAX, p.live.size)
                val seen = visible(heights, scroll, window)
                assertTrue("$count at $scroll: $seen not in ${p.live}", p.live.containsAll(seen))
            }
        }
    }

    @Test
    fun theLeastHeightOnlyGrowsWithManyPages() {
        assertEquals(80f, LivePages.leastHeight(3, 1200f, 80f))
        assertTrue(LivePages.leastHeight(26, 1200f, 80f) > 170f)
    }
}
