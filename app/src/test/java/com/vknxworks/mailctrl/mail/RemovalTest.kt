package com.vknxworks.mailctrl.mail

import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Properties
import javax.mail.Folder
import javax.mail.Session
import kotlin.concurrent.thread

/** Deleting for good takes exactly the messages it was asked for. */
class RemovalTest {
    private data class Mail(val uid: Long, var deleted: Boolean = false)

    /** Breaks the connection once, at the first command with [at] in it, before or after doing it; then [happens]. */
    private class Cut(val at: String, val after: Boolean, val happens: (Server) -> Unit)

    /** A server with one folder, on this computer only. */
    private class Server(val caps: String, mail: List<Mail>, var cut: Cut? = null) : Closeable {
        @Volatile var validity = 5L
        val mail = mail.toMutableList()
        val copied = mutableListOf<Long>()
        val got = mutableListOf<String>()
        /** Happens once after the first command with this in it. */
        var then: Pair<String, (Server) -> Unit>? = null
        private val socket = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val port get() = socket.localPort
        val left: List<Long> get() = synchronized(this) { mail.map { it.uid } }

        init {
            thread(isDaemon = true) { while (true) { val s = runCatching { socket.accept() }.getOrNull() ?: break; thread(isDaemon = true) { runCatching { s.use { talk(it) } } } } }
        }

        private fun talk(s: java.net.Socket) {
            val r = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
            fun say(x: String) = s.getOutputStream().run { write(x.toByteArray()); flush() }
            say("* PREAUTH [CAPABILITY IMAP4rev1$caps] hello\r\n")
            while (true) {
                val (tag, c) = (r.readLine() ?: return).split(" ", limit = 2)
                val answer = synchronized(this) {
                    got += c
                    val now = cut?.takeIf { it.at in c }
                    if (now != null) {
                        cut = null
                        if (now.after) does(c)
                        now.happens(this)
                        return
                    }
                    val a = does(c)
                    then?.takeIf { it.first in c }?.let { then = null; it.second(this) }
                    a
                }
                say("$answer$tag OK done\r\n")
            }
        }

        private fun within(set: String, u: Long) = set.split(",").any { p ->
            val a = p.substringBefore(":").toLong()
            u in a..(p.substringAfter(":", "$a").toLong())
        }

        private fun does(c: String): String {
            val w = c.split(" ")
            return when {
                c == "CAPABILITY" -> "* CAPABILITY IMAP4rev1$caps\r\n"
                w[0] == "LIST" -> "* LIST () \"/\" Trash\r\n"
                w[0] == "SELECT" -> "* ${mail.size} EXISTS\r\n* 0 RECENT\r\n* FLAGS (\\Deleted \\Seen)\r\n* OK [PERMANENTFLAGS (\\Deleted \\Seen)] x\r\n* OK [UIDVALIDITY $validity] x\r\n* OK [UIDNEXT 900] x\r\n"
                c == "NOOP" -> "* ${mail.size} EXISTS\r\n"
                c.startsWith("UID SEARCH") -> "* SEARCH" + mail.filter { w[2] == "ALL" || it.deleted }.joinToString("") { " ${it.uid}" } + "\r\n"
                c.startsWith("UID STORE") -> "".also { mail.filter { within(w[2], it.uid) }.forEach { it.deleted = w[3].startsWith("+") } }
                c.startsWith("UID COPY") -> "".also { copied += mail.map { it.uid }.filter { within(w[2], it) } }
                c.startsWith("UID EXPUNGE") -> gone { it.deleted && within(w[2], it.uid) }
                c == "EXPUNGE" -> gone { it.deleted }
                // How MailCtrl 0.15.0 asked for it: by place in the folder.
                c.startsWith("STORE") -> "".also { mail.filterIndexed { i, _ -> within(w[1], i + 1L) }.forEach { it.deleted = true } }
                c.startsWith("UID FETCH") -> mail.mapIndexed { i, m -> i + 1 to m.uid }.filter { within(w[2], it.second) }.joinToString("") { "* ${it.first} FETCH (UID ${it.second})\r\n" }
                else -> ""
            }
        }

        private fun gone(which: (Mail) -> Boolean): String = buildString {
            for (i in mail.indices.reversed()) if (which(mail[i])) { mail.removeAt(i); append("* ${i + 1} EXPUNGE\r\n") }
        }

        override fun close() = socket.close()
    }

    private fun <T> Server.signedIn(block: (IMAPFolder) -> T): T {
        val session = Session.getInstance(Properties().apply { put("mail.imap.timeout", "5000") })
        val store = session.getStore("imap") as IMAPStore
        store.connect("127.0.0.1", port, "alice", "x")
        try {
            val f = store.getFolder("Trash") as IMAPFolder
            f.open(Folder.READ_WRITE)
            return block(f)
        } finally {
            runCatching { store.close() }
        }
    }

    private fun mail(vararg uids: Long) = uids.map { Mail(it) }
    private val plus = " UIDPLUS"

    @Test
    fun emptyingAgainAfterABreakLeavesNewMail() {
        for (caps in listOf(plus, "")) for (at in listOf("STORE", "EXPUNGE")) for (after in listOf(false, true)) {
            Server(caps, mail(3, 4, 9), Cut(at, after) { it.mail += Mail(12) }).use { s ->
                val noted = Removal.Noted()
                assertTrue(Handover.unreachable(runCatching { s.signedIn { Removal.empty(it, noted) } }.exceptionOrNull()!!))
                s.signedIn { Removal.empty(it, noted) }
                assertEquals("$caps $at $after", listOf(12L), s.left)
            }
        }
    }

    @Test
    fun aFolderMadeAnewIsLeftAlone() {
        val anew = { s: Server -> s.validity = 6; s.mail.clear(); s.mail += mail(3, 4) }
        Server(plus, mail(3, 4), Cut("STORE", false, anew)).use { s ->
            val noted = Removal.Noted()
            assertTrue(runCatching { s.signedIn { Removal.empty(it, noted) } }.isFailure)
            assertTrue(runCatching { s.signedIn { Removal.empty(it, noted) } }.exceptionOrNull() is Removal.ChangedException)
            assertEquals(mail(3, 4), s.mail)
        }
        // One message or a selection, also when the numbering wasn't known before the first try.
        for (known in listOf(0L, 5L)) Server(plus, mail(3, 4), Cut("STORE", false, anew)).use { s ->
            val numbers = Removal.Numbers(known)
            fun once() = runCatching { s.signedIn { numbers.check(it); Removal.remove(it, listOf(3)) } }
            assertTrue(once().isFailure)
            assertTrue(once().exceptionOrNull() is Removal.ChangedException)
            assertEquals(mail(3, 4), s.mail)
        }
    }

    @Test
    fun whatAnotherAppMarkedStays() {
        fun marked() = listOf(Mail(3), Mail(4, true), Mail(9))
        Server(plus, marked()).use { s ->
            s.signedIn { Removal.remove(it, listOf(3)) }
            assertEquals(listOf(Mail(4, true), Mail(9)), s.mail)
        }
        // The server can't delete by number: nothing is marked, copied or deleted, and it's said.
        Server("", marked()).use { s ->
            for (what in listOf<(IMAPFolder) -> Unit>({ Removal.remove(it, listOf(3)) }, { Removal.move(it, listOf(3), listOf(3), "Archive") })) {
                assertTrue(runCatching { s.signedIn(what) }.exceptionOrNull() is Removal.OthersMarkedException)
            }
            assertEquals(marked(), s.mail)
            assertTrue(s.copied.isEmpty())
            assertFalse(s.got.any { it.startsWith("EXPUNGE") })
        }
        // Marked in between: ours are put back as they were.
        Server("", mail(3, 4)).use { s ->
            s.then = "UID STORE" to { x -> x.mail[1].deleted = true }
            assertTrue(runCatching { s.signedIn { Removal.remove(it, listOf(3)) } }.exceptionOrNull() is Removal.OthersMarkedException)
            assertEquals(listOf(Mail(3), Mail(4, true)), s.mail)
        }
        // Marked by an earlier try that broke off: that's ours.
        Server("", listOf(Mail(3, true), Mail(4))).use { s ->
            s.signedIn { Removal.remove(it, listOf(3)) }
            assertEquals(listOf(4L), s.left)
        }
    }

    @Test
    fun movingByCopyTakesOnlyWhatWasAsked() {
        Server("", mail(3, 4, 9)).use { s ->
            s.signedIn { Removal.move(it, listOf(3, 4), listOf(4), "Archive") }
            assertEquals(listOf(4L), s.copied)
            assertEquals(listOf(9L), s.left)
        }
    }

    @Test
    fun numbersInPieces() {
        assertEquals(listOf("1:3,7,9:10"), Removal.sets(listOf(9, 1, 2, 3, 7, 10, 3)))
        assertEquals(emptyList<String>(), Removal.sets(emptyList()))
        val many = (0L until 5000).map { 100_000 + it * 2 }
        val sets = Removal.sets(many)
        assertTrue(sets.size > 1 && sets.all { it.length < 7100 })
        assertEquals(many, sets.joinToString(",").split(",").map { it.toLong() })
    }

    @Test
    fun `without knowing the Trash nothing is deleted for good`() = kotlinx.coroutines.runBlocking {
        assertEquals("Trash", Removal.trashFor("INBOX") { "Trash" })
        assertEquals("in it already: for good", null, Removal.trashFor("Trash") { "Trash" })
        assertEquals("the server has none: for good", null, Removal.trashFor("INBOX") { null })
        assertTrue(runCatching { Removal.trashFor("INBOX") { throw java.io.IOException("no answer") } }.isFailure)
    }
}
