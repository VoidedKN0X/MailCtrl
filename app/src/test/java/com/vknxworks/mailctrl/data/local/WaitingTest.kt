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
        assertTrue(first.handed("d1"))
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
        val file = com.vknxworks.mailctrl.data.drafts.DraftFile("d.1", "key", "plan.pdf", 1200, "application/pdf")
        val d = Draft("d", "a", files = listOf(file), forwarded = listOf(com.vknxworks.mailctrl.mail.Attachment("2", "old.pdf", "application/pdf", 5, null, false)), forwardFolder = "INBOX", forwardUid = 7)
        // Only a file, and nothing written yet: also worth keeping.
        assertFalse(Draft("d", "a", files = listOf(file)).isEmpty)
        assertEquals(d, json.decodeFromString(Draft.serializer(), json.encodeToString(Draft.serializer(), d)))
        // One of an earlier version has none.
        assertEquals(emptyList<Any>(), json.decodeFromString(Draft.serializer(), """{"id":"d","accountId":"a","subject":"x"}""").files)
    }

    @Test
    fun onlyTheLastOfOppositesCounts() = runBlocking {
        val star = Change("a", "INBOX", 7, listOf(1), Change.What.FLAGGED)
        val unstar = star.copy(what = Change.What.UNFLAGGED)
        listOf(star, unstar, star).forEach { assertTrue(pending().add(it)) }
        assertEquals(listOf(star), pending().all())
        // The same with read and unread, which has nothing to do with the star.
        val unread = star.copy(what = Change.What.UNSEEN)
        listOf(unread, unread.copy(what = Change.What.SEEN), unread).forEach { assertTrue(pending().add(it)) }
        assertEquals(listOf(star, unread), pending().all())
        // Only for the messages it is about, in their own folder.
        assertTrue(pending().add(star.copy(uids = listOf(1, 2, 3))))
        assertTrue(pending().add(unstar.copy(uids = listOf(2))))
        assertTrue(pending().add(unstar.copy(folder = "Sent", uids = listOf(3))))
        assertEquals(
            listOf(unread, star.copy(uids = listOf(1, 3)), unstar.copy(uids = listOf(2)), unstar.copy(folder = "Sent", uids = listOf(3))),
            pending().all(),
        )
    }

    @Test
    fun whatIsHandedOverIsNotedOrItStops() = runBlocking {
        assertTrue(outbox().add(item, "raw".toByteArray()))
        val o = outbox()
        o.begin("d1")
        // Nothing can be written: a folder stands where the new list has to go.
        val inTheWay = File(dir, "outbox/outbox.bin.tmp/x").apply { mkdirs() }
        assertFalse(o.handed("d1"))
        inTheWay.parentFile!!.deleteRecursively()
        assertFalse(outbox().begin("d1")!!.first.handed)
        assertTrue(o.handed("d1"))
        assertTrue(outbox().begin("d1")!!.first.handed)
    }

    @Test
    fun aSentMessageOnlyWaitsForItsCopy() = runBlocking {
        assertTrue(outbox().add(item, "raw".toByteArray()))
        val o = outbox()
        o.begin("d1")
        assertTrue(o.handed("d1"))
        o.accepted("d1", 99)
        // MailCtrl ends here: the next start knows it went out, and that nothing is unsure.
        val again = outbox().begin("d1")!!.first
        assertEquals(99L, again.sentAt)
        assertFalse(again.handed)
        // Also after "Send now" on it.
        outbox().reschedule("d1", 5)
        assertEquals(99L, outbox().begin("d1")!!.first.sentAt)
    }

    /** An earlier version deleted the file before it put the new one there, and could be left with only the latter. */
    @Test
    fun theOnlyCopyLeftIsUsedAndNeverWrittenOver() = runBlocking {
        assertTrue(outbox().add(item, "raw".toByteArray()))
        val list = File(dir, "outbox/outbox.bin")
        val msg = File(dir, "outbox/d1.msg")
        assertTrue(list.renameTo(File(list.path + ".tmp")) && msg.renameTo(File(msg.path + ".tmp")))
        assertArrayEquals("raw".toByteArray(), outbox().begin("d1")!!.second)
        assertTrue(list.isFile && msg.isFile)

        assertTrue(pending().add(change))
        val f = File(dir, "pending.bin")
        val tmp = File(dir, "pending.bin.tmp")
        val bytes = f.readBytes().also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        f.delete()
        tmp.writeBytes(bytes)
        // This one doesn't open (now): a new list doesn't take its place.
        assertTrue(pending().add(change.copy(uids = listOf(9))))
        assertArrayEquals(bytes, dir.listFiles()!!.single { it.name.startsWith("pending.bin.tmp.left-") }.readBytes())
        assertEquals(1, pending().all().size)

        // It opens, but can't take the file's place at that moment: what it holds is not lost to the next save.
        assertTrue(f.renameTo(tmp))
        val waiting = pending()
        assertTrue(dir.setWritable(false))
        try {
            assertEquals(1, waiting.all().size)
        } finally {
            dir.setWritable(true)
        }
        assertTrue(waiting.add(change.copy(uids = listOf(10))))
        assertEquals(2, pending().all().size)
    }
}
