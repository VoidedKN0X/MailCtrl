package com.vknxworks.mailctrl.data

import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeveralTimesTest {
    @Test
    fun `a moment in the way is waited for and a lasting one is said`() = runBlocking {
        var n = 0
        assertEquals("ok", severalTimes(5, 1) { if (++n < 3) throw IOException("busy") else "ok" })
        assertEquals(3, n)
        n = 0
        assertTrue(runCatching { severalTimes(5, 1) { n++; throw IOException("busy") } }.exceptionOrNull() is IOException)
        assertEquals(5, n)
        n = 0
        assertTrue(runCatching { severalTimes(5, 1) { n++; throw CancellationException() } }.exceptionOrNull() is CancellationException)
        assertEquals(1, n)
    }
}
