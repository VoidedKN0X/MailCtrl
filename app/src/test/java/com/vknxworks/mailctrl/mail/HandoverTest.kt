package com.vknxworks.mailctrl.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Properties
import javax.mail.Session
import javax.mail.internet.InternetAddress
import kotlin.concurrent.thread

/** Sending to a stand-in mail server on this computer that breaks off at every step. */
class HandoverTest {
    init {
        // JavaMail reads its settings once, for all tests together.
        MailOptions.set()
    }

    private enum class Break { NOTHING, AT_FROM, AT_RCPT, AT_DATA, IN_TEXT, BEFORE_ANSWER, AT_GREETING, REFUSE_FOR_NOW, REFUSE_TEXT, REFUSE_RCPT }

    private class Outcome(val error: Throwable?, val handed: Boolean, val marks: Int, val received: Boolean)

    private fun send(at: Break): Outcome {
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        var received = false
        val t = thread {
            server.accept().use { s ->
                s.soTimeout = 5_000
                val r = s.getInputStream().bufferedReader(Charsets.ISO_8859_1)
                fun say(x: String) = s.getOutputStream().run { write("$x\r\n".toByteArray()); flush() }
                if (at == Break.AT_GREETING) return@use
                say("220 test")
                while (true) {
                    val l = r.readLine() ?: break
                    when {
                        l.startsWith("EHLO") -> say("250 test")
                        l.startsWith("MAIL") -> if (at == Break.AT_FROM) return@use else say("250 ok")
                        l.startsWith("RCPT") -> when (at) {
                            Break.AT_RCPT -> return@use
                            Break.REFUSE_FOR_NOW -> say("451 later please")
                            Break.REFUSE_RCPT -> say("550 no such person")
                            else -> say("250 ok")
                        }
                        l.startsWith("DATA") -> {
                            if (at == Break.AT_DATA) return@use
                            say("354 go")
                            while (true) {
                                val m = r.readLine() ?: return@use
                                if (at == Break.IN_TEXT) return@use
                                if (m == ".") break
                            }
                            received = true
                            if (at == Break.BEFORE_ANSWER) return@use
                            say(if (at == Break.REFUSE_TEXT) "554 not wanted" else "250 taken")
                        }
                        l.startsWith("QUIT") -> { say("221 bye"); return@use }
                        else -> say("250 ok")
                    }
                }
            }
        }
        val session = Session.getInstance(Properties().apply { put("mail.smtp.timeout", "5000"); put("mail.smtp.localhost", "[127.0.0.1]") })
        val m = HandedMessage(session)
        m.setFrom(InternetAddress("alice@example.org"))
        m.setRecipients(javax.mail.Message.RecipientType.TO, "bob@example.org")
        m.subject = "x"
        // Long enough that a connection that broke off halfway is noticed while writing.
        m.setText("words ".repeat(if (at == Break.IN_TEXT) 2_000_000 else 10))
        m.saveChanges()
        var marks = 0
        m.onHanded = { marks++ }
        val tr = session.getTransport("smtp")
        val error = try {
            tr.connect("127.0.0.1", server.localPort, null, null)
            tr.sendMessage(m, m.allRecipients)
            null
        } catch (e: Exception) {
            e
        } finally {
            runCatching { tr.close() }
        }
        server.close()
        t.join(6_000)
        return Outcome(error, m.handed, marks, received)
    }

    private fun mayHaveGone(o: Outcome) = o.error != null && o.handed && !Handover.refused(o.error)

    @Test
    fun onlyALostAnswerMeansMaybeSent() {
        for (at in Break.entries) {
            val o = send(at)
            assertEquals("$at: an error", at != Break.NOTHING, o.error != null)
            assertEquals("$at: may have gone out", at == Break.BEFORE_ANSWER, mayHaveGone(o))
            // Whatever the server really received has been marked before.
            if (o.received) assertEquals("$at: marked", 1, o.marks)
            if (at in setOf(Break.AT_FROM, Break.AT_RCPT, Break.AT_DATA, Break.REFUSE_RCPT)) assertEquals("$at: not marked", 0, o.marks)
            // Broken off before all of it was there: it goes out by itself later.
            assertEquals("$at: tried again", at in setOf(Break.AT_GREETING, Break.AT_FROM, Break.AT_RCPT, Break.AT_DATA, Break.IN_TEXT), o.error != null && !o.handed && Handover.lost(o.error))
            if (at == Break.REFUSE_TEXT || at == Break.REFUSE_RCPT) assertFalse("$at: a refusal isn't kept for later", Handover.unreachable(o.error!!))
        }
    }

    @Test
    fun aServerThatIsntThereWasNeverReached() {
        val port = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }
        val e = runCatching { Session.getInstance(Properties()).getTransport("smtp").connect("127.0.0.1", port, null, null) }.exceptionOrNull()!!
        assertTrue(Handover.neverConnected(e))
        assertTrue(Handover.unreachable(MailException("said for people", e)))
        assertFalse(Handover.unreachable(MailException("NO not allowed", null)))
    }

    /** A waiting message goes out byte for byte as it was kept, also when it isn't copied in memory first. */
    @Test
    fun aKeptMessageGoesOutUnchanged() {
        val body = "--b\r\nContent-Type: text/plain\r\n\r\n  two  spaces \t\r\n.dot\r\n--b\r\nContent-Type: application/octet-stream\r\n\r\n" + "QUJD".repeat(40_000) + "\r\n--b--\r\n"
        val raw = ("From: alice@example.org\r\nTo: bob@example.org\r\nDate: x\r\nSubject: =?utf-8?q?h=C3=A9?=\r\n =?utf-8?q?_two?=\r\nContent-Type: multipart/signed; boundary=b\r\n\r\n" + body).toByteArray()
        fun written(from: java.io.InputStream): ByteArray {
            val m = HandedMessage(Session.getInstance(Properties()), from).apply { setHeader("Date", "y") }
            // Twice: to the server, and for the copy in Sent.
            return List(2) { java.io.ByteArrayOutputStream().also { m.writeTo(it) }.toByteArray() }.also { assertTrue(it[0].contentEquals(it[1])) }[0]
        }
        val shared = written(javax.mail.util.SharedByteArrayInputStream(raw))
        assertTrue(shared.contentEquals(written(raw.inputStream())))
        assertTrue(shared.contentEquals(String(raw).replace("Date: x", "Date: y").toByteArray()))
    }
}
