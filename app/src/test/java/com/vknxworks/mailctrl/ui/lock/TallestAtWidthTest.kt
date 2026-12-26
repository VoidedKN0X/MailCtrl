package com.vknxworks.mailctrl.ui.lock

import org.junit.Assert.assertEquals
import org.junit.Test

class TallestAtWidthTest {
    @Test fun aLongMessageThatGoesLeavesItsRoom() {
        val room = TallestAtWidth()
        assertEquals(40, room.with(300, 40))
        assertEquals(100, room.with(300, 100))
        assertEquals(100, room.with(300, 40))
        assertEquals("the phone turned: other lines", 20, room.with(600, 20))
        assertEquals(20, room.with(600, 20))
    }
}
