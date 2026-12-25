package com.vknxworks.mailctrl.mail

import org.junit.Assert.assertEquals
import org.junit.Test

class RefusedTest {
    @Test
    fun backInTheListWithoutHoles() {
        // Far down a long list, in the middle of it.
        assertEquals(listOf(12L), Refused.toPutBack(listOf(12), oldest = 1, between = emptyList(), most = 300))
        // It was the oldest: with what is between it and the end of the list now.
        assertEquals(listOf(3L, 5L, 6L, 40L), Refused.toPutBack(listOf(3, 40), oldest = 9, between = listOf(3, 5, 6), most = 300))
        // The list started over meanwhile, far above it: scrolling down brings it.
        assertEquals(listOf(4000L), Refused.toPutBack(listOf(3, 4000), oldest = 3950, between = (3L..3949L).toList(), most = 300))
    }
}
