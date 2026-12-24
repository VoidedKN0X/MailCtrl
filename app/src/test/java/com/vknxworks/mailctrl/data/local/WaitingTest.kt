package com.vknxworks.mailctrl.data.local

import com.vknxworks.mailctrl.data.crypto.DataKeyStore
import com.vknxworks.mailctrl.data.crypto.KeyWrapper
import com.vknxworks.mailctrl.data.drafts.Draft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** What waits on the phone (messages to send, changes to mail), also when MailCtrl is ended halfway. */
class WaitingTest {
    private object Wrapper : KeyWrapper {
        override fun wrap(plain: ByteArray) = plain.reversedArray()
        override fun unwrap(wrapped: ByteArray) = wrapped.reversedArray()
    }

    private val dir: File = Files.createTempDirectory("mailctrl-test").toFile()

    /** As after a new start of MailCtrl: nothing in memory. */
    private fun outbox() = Outbox(dir, DataKeyStore(dir, Wrapper), CoroutineScope(Dispatchers.IO))

    private fun pending() = PendingChanges(dir, DataKeyStore(dir, Wrapper))

    private val item = OutboxItem("d1", "a", Draft("d1", "a", subject = "hello"), sendAt = 1, created = 1)

    @Test
    fun aMessageThatMayHaveGoneOutIsMarkedAfterARestart() = runBlocking {
        assertTrue(outbox().add(item, "raw".toByteArray()))
        val first = outbox()
        assertArrayEquals("raw".toByteArray(), first.begin("d1")!!.second)
        // Android ends MailCtrl before the server got all of it: it can simply go out the next time.
        assertFalse(outbox().begin("d1")!!.first.handed)
        // The server has all of it, and MailCtrl is ended before the answer comes.
        first.handed("d1")
        val again = outbox()
        assertTrue(again.begin("d1")!!.first.handed)
        // It's then told so, and waits for "Send now".
        again.finish("d1", sent = false, error = "maybe")
        assertEquals("maybe", outbox().begin("d1")!!.first.error)
        outbox().reschedule("d1", 2)
        val last = outbox().begin("d1")!!.first
        assertEquals(null, last.error)
        assertFalse(last.handed)
    }

    private val change = Change("a", "INBOX", 7, listOf(1, 2), Change.What.MOVE, "Archive")

    @Test
    fun changesSurviveARestartInOrder() = runBlocking {
        val p = pending()
        assertTrue(p.add(change))
        assertTrue(p.add(change)) // the same thing again: once
        assertTrue(p.add(change.copy(uids = listOf(3), what = Change.What.SEEN, target = null)))
        assertTrue(p.add(change.copy(accountId = "b")))
        assertEquals(listOf(Change.What.MOVE, Change.What.SEEN), pending().of("a").map { it.what })
        // Only what is moved or deleted leaves the folder.
        assertEquals(setOf(1L, 2L), pending().leaving("a", "INBOX"))
        assertEquals(emptySet<Long>(), pending().leaving("a", "Sent"))
        pending().done(change)
        assertEquals(1, pending().of("a").size)
        pending().forgetAccount("a")
        assertEquals(listOf("b"), pending().all().map { it.accountId })
    }

    @Test
    fun aChangeIsRefusedWhenItCantBeKept() = runBlocking {
        // The folder's numbering isn't known: the numbers could mean other messages later.
        assertFalse(pending().add(change.copy(validity = 0)))
        assertTrue(pending().add(change))
        // A file that can't be opened makes way for a new one, and stays as it is.
        val f = File(dir, "pending.bin")
        val bytes = f.readBytes().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        f.writeBytes(bytes)
        val more = change.copy(uids = listOf(9))
        assertTrue(pending().add(more))
        assertEquals(listOf(more), pending().all())
        assertArrayEquals(bytes, dir.listFiles()!!.single { it.name.startsWith("pending.bin.unreadable-") }.readBytes())
    }

    /** A draft of an earlier version, and one whose recipient isn't an address yet. */
    @Test
    fun aHalfTypedRecipientIsNotAnEmptyDraft() {
        assertFalse(Draft("d", "a", toText = "alice@").isEmpty)
        assertTrue(Draft("d", "a", toText = " ").isEmpty)
    }

    @Test
    fun aDraftKeepsItsAttachments() {
        val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val file = com.vknxworks.mailctrl.data.drafts.DraftFile("content://files/1", "plan.pdf", 1200, "application/pdf")
        val d = Draft("d", "a", files = listOf(file), forwarded = listOf(com.vknxworks.mailctrl.mail.Attachment("2", "old.pdf", "application/pdf", 5, null, false)), forwardFolder = "INBOX", forwardUid = 7)
        // Only a file, and nothing written yet: also worth keeping.
        assertFalse(Draft("d", "a", files = listOf(file)).isEmpty)
        assertEquals(d, json.decodeFromString(Draft.serializer(), json.encodeToString(Draft.serializer(), d)))
        // One of an earlier version has none.
        assertEquals(emptyList<Any>(), json.decodeFromString(Draft.serializer(), """{"id":"d","accountId":"a","subject":"x"}""").files)
    }
}
