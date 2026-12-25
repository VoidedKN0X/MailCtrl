package com.vknxworks.mailctrl.data.local

import com.vknxworks.mailctrl.data.crypto.DataKeyStore
import com.vknxworks.mailctrl.data.crypto.KeyWrapper
import com.vknxworks.mailctrl.data.drafts.Draft
import com.vknxworks.mailctrl.mail.MessageHeader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** What waits on the phone when the phone's secure storage no longer gives the key it is sealed with. */
class LostKeyTest {
    /** Wraps made in one [era] only open while that era is [alive]. */
    private class Wrapper : KeyWrapper {
        var era: Byte = 1
        var alive = setOf<Byte>(1)
        var busy = false
        override fun wrap(plain: ByteArray) = byteArrayOf(era) + plain.reversedArray()
        override fun unwrap(wrapped: ByteArray): ByteArray {
            if (busy) throw IllegalStateException("busy")
            check(wrapped[0] in alive) { "gone" }
            return wrapped.drop(1).toByteArray().reversedArray()
        }
        override fun isBusy(error: Throwable) = error.message == "busy"
    }

    private val dir: File = Files.createTempDirectory("mailctrl-test").toFile()
    private val phone = Wrapper()
    private val scope = CoroutineScope(Dispatchers.IO)

    // Every call is a new start of MailCtrl.
    private fun key() = DataKeyStore(dir, phone)
    private fun outbox() = Outbox(dir, key(), scope)
    private fun snoozes() = SnoozeStore(dir, key(), scope)

    private fun item(id: String) = OutboxItem(id, "a", Draft(id, "a", subject = "mail $id"), sendAt = 5, created = 1)
    private fun files() = dir.walk().filter { it.isFile }.associate { it.name to it.readBytes().toList() }

    /** Everything that was there is still there with the same bytes, maybe under a longer name. */
    private fun nothingLost(before: Map<String, List<Byte>>) {
        val now = files()
        for ((name, bytes) in before) assertTrue(name, now.any { it.key.startsWith(name) && it.value == bytes })
    }

    private fun lose() { phone.alive = setOf(2); phone.era = 2 }

    @Test
    fun waitingMailStaysAndIsCounted() = runBlocking {
        assertTrue(outbox().add(item("1"), "one".toByteArray()))
        assertTrue(outbox().add(item("2"), "two".toByteArray()))
        val before = files()
        lose()
        val o = outbox()
        assertEquals(emptyList<OutboxItem>(), o.load())
        assertEquals(2, o.unopened.value)
        // Its time comes: nothing is handed out to send, not even an empty message.
        assertNull(o.begin("1"))
        assertTrue(o.isUnopened("1"))
        assertFalse(o.isUnopened("other"))
        assertNull(o.cancel("1"))
        assertEquals(before, files())
        // A new one is kept and goes out, beside the old ones.
        assertTrue(o.add(item("3"), "three".toByteArray()))
        nothingLost(before)
        assertEquals(2, outbox().also { it.load() }.unopened.value)
        val later = outbox()
        assertArrayEquals("three".toByteArray(), later.begin("3")!!.second)
        later.finish("3", sent = true)
        nothingLost(before)
    }

    @Test
    fun waitingMailComesBackAndOneThatIsLateWaitsForYou() = runBlocking {
        assertTrue(outbox().add(item("1"), "one".toByteArray()))
        assertTrue(outbox().add(item("2"), "two".toByteArray()))
        lose()
        val o = outbox()
        o.load()
        o.hold("1")
        assertTrue(o.add(item("3"), "three".toByteArray()))
        phone.alive = setOf(1, 2)
        val back = outbox()
        assertEquals(setOf("1", "2", "3"), back.load().map { it.id }.toSet())
        assertEquals(0, back.unopened.value)
        assertEquals("held", back.begin("1")!!.first.error)
        val (two, raw) = back.begin("2")!!
        assertNull(two.error)
        assertArrayEquals("two".toByteArray(), raw)
        // "Send now".
        back.finish("1", sent = false, error = "held")
        back.reschedule("1", 9)
        val again = outbox().begin("1")!!
        assertNull(again.first.error)
        assertArrayEquals("one".toByteArray(), again.second)
    }

    @Test
    fun aBusyPhoneMakesNoNewKey() = runBlocking {
        assertTrue(outbox().add(item("1"), "one".toByteArray()))
        val before = files()
        phone.busy = true
        val o = outbox()
        assertFalse(o.add(item("2"), "two".toByteArray()))
        assertEquals(before, files())
        assertEquals(1, o.unopened.value)
        phone.busy = false
        assertEquals(listOf("1"), outbox().load().map { it.id })
        // Also without a new start.
        Thread.sleep(DataKeyStore.PAUSE + 100)
        assertEquals(listOf("1"), o.load().map { it.id })
        assertEquals(0, o.unopened.value)
    }

    @Test
    fun snoozedMailShowsAgain() = runBlocking {
        fun mail(uid: Long) = MessageHeader("a", "INBOX", uid, null, emptyList(), "mail $uid", 0, true, false, false, false)
        snoozes().snooze(listOf(mail(1), mail(2)), until = Long.MAX_VALUE)
        val before = files()
        assertEquals(2, snoozes().also { it.load() }.hidden.value.size)
        lose()
        val s = snoozes()
        s.load()
        assertEquals(emptySet<String>(), s.hidden.value)
        assertTrue(s.lost.value)
        assertEquals(before, files())
        s.snooze(listOf(mail(3)), until = Long.MAX_VALUE)
        assertFalse(s.lost.value)
        nothingLost(before)
        assertEquals(setOf("a/INBOX/3"), snoozes().also { it.load() }.hidden.value)
        // What you saw come back doesn't disappear again by itself.
        phone.alive = setOf(1, 2)
        assertEquals(setOf("a/INBOX/3"), snoozes().also { it.load() }.hidden.value)
        nothingLost(before)
    }

    /** Snoozed while the phone's secure storage didn't answer: it joins what was snoozed before, also after a restart. */
    @Test
    fun snoozedWhileTheListWasClosedStays() = runBlocking {
        fun mail(uid: Long) = MessageHeader("a", "INBOX", uid, null, emptyList(), "mail $uid", 0, true, false, false, false)
        snoozes().snooze(listOf(mail(1), mail(2)), until = 50)
        phone.busy = true
        val s = snoozes()
        s.snooze(listOf(mail(3)), until = 60)
        s.snooze(listOf(mail(2)), until = 70)
        assertTrue(s.lost.value)
        phone.busy = false
        Thread.sleep(DataKeyStore.PAUSE + 100)
        val want = mapOf("a/INBOX/1" to 50L, "a/INBOX/2" to 70L, "a/INBOX/3" to 60L)
        assertEquals(want, s.load().associate { it.key to it.until })
        assertEquals(want, snoozes().load().associate { it.key to it.until })
    }

    /** A list you cleared doesn't come back from a copy that an earlier version left behind. */
    @Test
    fun whatYouClearedStaysCleared() = runBlocking {
        fun senders() = PictureSenders(dir, key(), scope)
        senders().set("alice@example.org", true)
        val f = File(dir, "picture_senders.bin")
        for (left in listOf(".tmp", ".tmp.left-1", ".unreadable-1")) f.copyTo(File(f.path + left))
        val s = senders()
        s.clear()
        assertFalse(senders().also { it.set("bob@example.org", true) }.allowed("alice@example.org"))
        f.delete()
        assertFalse(senders().allowed("alice@example.org"))
        assertEquals(emptyList<String>(), files().keys.filter { it.startsWith("picture_senders") })
    }

    @Test
    fun listsJoinAgain() = runBlocking {
        PictureSenders(dir, key(), scope).set("alice@example.org", true)
        lose()
        val p = PictureSenders(dir, key(), scope)
        assertFalse(p.allowed("alice@example.org"))
        p.set("bob@example.org", true)
        phone.alive = setOf(1, 2)
        val back = PictureSenders(dir, key(), scope)
        assertTrue(back.allowed("alice@example.org"))
        assertTrue(back.allowed("bob@example.org"))
        back.clear()
        assertFalse(PictureSenders(dir, key(), scope).allowed("alice@example.org"))
    }
}
