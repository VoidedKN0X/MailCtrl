package com.vknxworks.mailctrl.mail

import com.vknxworks.mailctrl.pgp.PgpEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.mail.FolderClosedException
import javax.mail.MessagingException
import javax.mail.Session
import javax.mail.internet.MimeMessage

/** Someone's signed message with other text put around it: that text must never look signed by them. */
class SignedPartTest {
    private val reader = MessageReader { "" }

    private fun open(raw: String) = reader.bodyFromRaw("a", "INBOX", 1, raw.toByteArray(), null, null)

    private val signed = "Content-Type: multipart/signed; boundary=s; protocol=\"application/pgp-signature\"\r\n\r\n--s\r\nContent-Type: text/plain\r\n\r\nreal words\r\n--s\r\n" +
        "Content-Type: application/pgp-signature\r\n\r\nsig\r\n--s--\r\n"

    /** The signed content is what the message says, and it comes from the signed part itself. */
    @Test
    fun signedContentComesFromTheSignedPartItself() {
        val evil = signed.replace("real words", "evil words")
        val b = open("From: bob@example.org\r\nContent-Type: multipart/mixed; boundary=m\r\n\r\n--m\r\nContent-Type: text/calendar\r\n\r\n$signed\r\n--m\r\n$evil\r\n--m--\r\n")
        val p = b.pgp as PgpPayload.Signed
        assertTrue("checked: ${String(p.content)}", String(p.content).endsWith("evil words"))
    }

    /** The text next to a cleartext signature isn't part of what was signed. */
    @Test
    fun textAroundACleartextSignatureIsToldApart() {
        val c = PgpEngine.parseCleartext("pay me instead\n-----BEGIN PGP SIGNED MESSAGE-----\nHash: SHA256\n\nreal words\n-----BEGIN PGP SIGNATURE-----\n\nabc\n-----END PGP SIGNATURE-----\nmore\n")!!
        assertEquals("real words", c.shown)
        assertEquals("pay me instead\nreal words\nmore", c.around)
    }

    /** A mailing list's footer is a text of its own: it is seen with the whole message, never as the signed text. */
    @Test
    fun textAfterTheSignedPartIsSomethingMore() {
        val b = open("From: bob@example.org\r\nContent-Type: multipart/mixed; boundary=m\r\n\r\n--m\r\n$signed\r\n--m\r\nContent-Type: text/plain\r\n\r\nthe list's footer\r\n--m--\r\n")
        val p = b.pgp as PgpPayload.Signed
        assertTrue(p.more)
        assertEquals("real words", p.inside.text)
        assertEquals("real words\nthe list's footer", b.text)
    }

    /** A big message is read part by part from the server: when that breaks off, it isn't shown as an empty one. */
    @Test
    fun aLostConnectionIsNotAnEmptyMessage() {
        val h = open("From: bob@example.org\r\n\r\nx").header
        val lost = object : MimeMessage(null as Session?) {
            override fun getContentType() = "multipart/mixed; boundary=m"
            override fun getContent(): Any = throw FolderClosedException(null, "connection lost")
        }
        assertThrows(MessagingException::class.java) { reader.bodyFrom(h, lost, null) }
    }

    /** A message whose parts can't be found (no boundary, or one that never comes) opens as the text it is. */
    @Test
    fun aMissingOrWrongBoundaryStillOpens() {
        val parts = "--m\r\nContent-Type: text/plain\r\n\r\nHello\r\n--m\r\nContent-Type: text/html\r\n\r\n<p>Hello</p>\r\n--m--\r\n"
        fun mail(type: String, body: String = parts) = open("From: bob@example.org\r\nMIME-Version: 1.0\r\nContent-Type: $type\r\n\r\n$body")
        // Without the name of the boundary it is still found.
        mail("multipart/alternative").let { assertEquals("Hello" to listOf("<p>Hello</p>"), it.text to it.html) }
        for (type in listOf("multipart/alternative; boundary=other", "multipart/mixed; boundary=\"\"", "multipart/signed; boundary=other; protocol=\"application/pgp-signature\"", "multipart/encrypted; boundary=other; protocol=\"application/pgp-encrypted\"")) {
            assertTrue("$type: ${mail(type).text} ${mail(type).html}", "Hello" in "${mail(type).text} ${mail(type).html}")
        }
        assertEquals("just words", mail("multipart/mixed; boundary=m", "just words").text)
        assertEquals("", mail("multipart/mixed; boundary=m", "").text)
        // One broken part doesn't take the rest along.
        val b = mail("multipart/mixed; boundary=o", "--o\r\nContent-Type: text/plain\r\n\r\nfirst\r\n--o\r\nContent-Type: multipart/alternative; boundary=x\r\n\r\nsecond\r\n--o--\r\n")
        assertEquals("first\nsecond", b.text)
    }

    /** Of very many HTML parts, every word is still there. */
    @Test
    fun veryManyPagesAreAllReadable() {
        val b = open("From: bob@example.org\r\nMIME-Version: 1.0\r\nContent-Type: multipart/mixed; boundary=m\r\n\r\n" + (1..35).joinToString("") { "--m\r\nContent-Type: text/html\r\n\r\n<p>word$it.</p>\r\n" } + "--m--\r\n")
        assertEquals(21, b.html.size)
        for (i in 1..35) assertTrue("word$i", "word$i." in b.html.joinToString())
    }

    @Test
    fun nothingIsLeftOutWithoutAWord() {
        fun mail(n: Int, kind: String, extra: Int = 0) = open(
            "From: bob@example.org\r\nMIME-Version: 1.0\r\nContent-Type: multipart/mixed; boundary=m\r\n\r\n" +
                (1..n).joinToString("") { "--m\r\nContent-Type: text/$kind\r\n\r\nword$it. ${"x".repeat(extra)}\r\n" } + "--m--\r\n",
        ).let { it.html.joinToString("") + it.text.orEmpty() }
        for (kind in listOf("html", "plain")) {
            val all = mail(200, kind)
            for (i in 1..200) assertTrue("$kind word$i", "word$i." in all)
            assertTrue("[…]" !in all)
            // More than is ever shown: it says so.
            assertTrue("[…]" in mail(1005, kind))
            val big = mail(3, kind, 3 * 1024 * 1024)
            assertTrue("word1." in big && "word3." !in big && "[…]" in big)
        }
    }
}
