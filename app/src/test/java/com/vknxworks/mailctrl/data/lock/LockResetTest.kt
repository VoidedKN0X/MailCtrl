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
        var stuck = false
        var full = false
        val steps = mutableListOf<String>()
        override fun startReset(what: String) { if (full) throw java.io.IOException("full"); unfinishedReset = what; steps += "note" }
        override fun cancelReset() { unfinishedReset = null; steps += "cancel" }
        override fun disable() { if (stuck) throw LockStillOnException(); unfinishedReset = null; locked = false; steps += "unlock" }
    }

    private class Killed : Error()

    @Test fun `the note comes first and the lock goes last`() = runBlocking {
        val d = Disk()
        assertTrue(LockReset.run(d) { d.data = false; d.steps += "clear" })
        assertEquals(listOf("note", "clear", "unlock"), d.steps)
        assertFalse(d.locked)
        assertNull(d.unfinishedReset)
    }

    @Test fun `killed halfway, the next start finishes it`() = runBlocking {
        val d = Disk()
        try {
            LockReset.run(d) { throw Killed() }
        } catch (_: Killed) {
        }
        assertTrue(d.locked)
        assertEquals(LockReset.KEEP, d.unfinishedReset)
        assertTrue(LockReset.run(d) { d.data = false })
        assertFalse(d.data)
        assertFalse(d.locked)
        assertNull(d.unfinishedReset)
    }

    @Test fun `when clearing fails the lock stays on`() = runBlocking {
        val d = Disk()
        assertFalse(LockReset.run(d) { throw java.io.IOException("disk") })
        assertTrue(d.locked)
        assertNull(d.unfinishedReset)
    }

    @Test fun `the screen going away doesn't stop it`() = runBlocking {
        val d = Disk()
        val started = CompletableDeferred<Unit>()
        val go = CompletableDeferred<Unit>()
        val screen = launch(Dispatchers.Default) { LockReset.run(d) { started.complete(Unit); go.await(); d.data = false } }
        started.await()
        screen.cancel(CancellationException("closed"))
        go.complete(Unit)
        screen.join()
        assertFalse(d.data)
        assertFalse(d.locked)
    }

    @Test fun `when the lock can't be turned off it stays on`() = runBlocking {
        val d = Disk().apply { stuck = true }
        assertFalse(LockReset.run(d) { d.data = false })
        assertTrue(d.locked)
        assertNull(d.unfinishedReset)
    }

    @Test fun `erasing is written down and left to the next start`() {
        val d = Disk()
        assertTrue(LockReset.startErasing(d) { d.steps += "restart" })
        assertEquals(listOf("note", "restart"), d.steps)
        assertTrue(d.locked && d.data)
        assertTrue(LockReset.finish(d) { d.data = false; d.steps += "erase"; true })
        assertEquals(listOf("note", "restart", "erase", "unlock"), d.steps)
        assertFalse(d.locked)
        assertNull(d.unfinishedReset)
    }

    @Test fun `without the note nothing is erased`() {
        val d = Disk().apply { full = true }
        assertFalse(LockReset.startErasing(d) { d.steps += "restart" })
        assertEquals(listOf("cancel"), d.steps)
        assertTrue(d.locked && d.data)
    }

    @Test fun `what isn't all erased stays locked`() {
        val d = Disk()
        LockReset.startErasing(d) {}
        assertFalse(LockReset.finish(d) { false })
        assertTrue(d.locked)
        assertNull(d.unfinishedReset)
    }

    @Test fun `erasing takes everything but the lock`() {
        val dir = java.nio.file.Files.createTempDirectory("erase").toFile()
        try {
            val lock = TwicePrefs.places("app_lock_vault")
            val gone = listOf("shared_prefs/accounts.xml", "no_backup/accounts.copy", "no_backup/accounts.copy.unreadable-1", "shared_prefs/drafts.xml",
                "no_backup/draft-files/a.b", "no_backup/outbox/1", "no_backup/data.key", "databases/mail.db", "databases/mail.db-wal",
                "files/datastore/mailctrl.preferences_pb", "cache/attachments/x/y.pdf", "no_backup/messages/a/b/1")
            for (f in lock + gone) java.io.File(dir, f).run { parentFile!!.mkdirs(); writeText("x") }
            fun left() = dir.walk().filter { it.isFile }.map { it.relativeTo(dir).path }.toSet()
            java.io.File(dir, "no_backup/outbox").setWritable(false)
            assertFalse(LockReset.erase(listOf(dir), lock))
            assertEquals(lock + "no_backup/outbox/1", left())
            java.io.File(dir, "no_backup/outbox").setWritable(true)
            assertTrue(LockReset.erase(listOf(dir), lock))
            assertEquals(lock, left())
        } finally {
            dir.deleteRecursively()
        }
    }
}
