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
}
