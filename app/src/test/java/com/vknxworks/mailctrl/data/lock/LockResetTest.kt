package com.vknxworks.mailctrl.data.lock

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LockResetTest {
    /** What is on disk, and in which order things happened. */
    private class Disk : ResetNote {
        override var unfinishedReset: String? = null
        var locked = true
        var data = true
        val steps = mutableListOf<String>()
        override fun startReset(what: String) { unfinishedReset = what; steps += "note" }
        override fun cancelReset() { unfinishedReset = null; steps += "cancel" }
        override fun disable() { unfinishedReset = null; locked = false; steps += "unlock" }
    }

    private class Killed : Error()

    @Test fun `the note comes first and the lock goes last`() = runBlocking {
        val d = Disk()
        assertTrue(LockReset.run(d, LockReset.KEEP, { error("not asked") }) { d.data = false; d.steps += "clear" })
        assertEquals(listOf("note", "clear", "unlock"), d.steps)
        assertFalse(d.locked)
        assertNull(d.unfinishedReset)
    }

    @Test fun `killed halfway, the next start finishes it`() = runBlocking {
        val d = Disk()
        try {
            LockReset.run(d, LockReset.KEEP, { false }) { throw Killed() }
        } catch (_: Killed) {
        }
        assertTrue(d.locked)
        assertEquals(LockReset.KEEP, d.unfinishedReset)
        assertTrue(LockReset.run(d, d.unfinishedReset!!, { false }) { d.data = false })
        assertFalse(d.data)
        assertFalse(d.locked)
        assertNull(d.unfinishedReset)
    }

    @Test fun `when clearing fails the lock stays on`() = runBlocking {
        val d = Disk()
        assertFalse(LockReset.run(d, LockReset.KEEP, { false }) { throw java.io.IOException("disk") })
        assertTrue(d.locked)
        assertNull(d.unfinishedReset)
    }

    @Test fun `the screen going away doesn't stop it`() = runBlocking {
        val d = Disk()
        val started = CompletableDeferred<Unit>()
        val go = CompletableDeferred<Unit>()
        val screen = launch(Dispatchers.Default) { LockReset.run(d, LockReset.KEEP, { false }) { started.complete(Unit); go.await(); d.data = false } }
        started.await()
        screen.cancel(CancellationException("closed"))
        go.complete(Unit)
        screen.join()
        assertFalse(d.data)
        assertFalse(d.locked)
    }

    @Test fun `erasing everything leaves the note and the lock to Android`() = runBlocking {
        val d = Disk()
        assertTrue(LockReset.run(d, LockReset.ERASE, { d.steps += "erase"; true }) { error("not asked") })
        assertEquals(listOf("note", "erase"), d.steps)
        assertTrue(d.locked)
        assertEquals(LockReset.ERASE, d.unfinishedReset)
    }

    @Test fun `when Android refuses to erase the lock stays on`() = runBlocking {
        val d = Disk()
        assertFalse(LockReset.run(d, LockReset.ERASE, { false }) { })
        assertTrue(d.locked)
        assertNull(d.unfinishedReset)
    }
}
