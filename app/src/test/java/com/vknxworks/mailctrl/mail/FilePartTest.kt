package com.vknxworks.mailctrl.mail

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Properties
import javax.mail.Session
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart

/** An attached file arrives with the bytes it has on the phone. */
class FilePartTest {
    init { MailOptions.set() }

    private val session = Session.getInstance(Properties())

    /** The file as it stands in the message that is sent, read again. */
    private fun sent(mime: String, bytes: ByteArray): MimeBodyPart {
        val m = MimeMessage(session)
        m.setContent(MimeMultipart("mixed").apply { addBodyPart(filePart(OutgoingAttachment("a", mime, bytes), protect = false)) })
        m.saveChanges()
        val out = ByteArrayOutputStream().also { m.writeTo(it) }.toByteArray()
        return (MimeMessage(session, ByteArrayInputStream(out)).content as MimeMultipart).getBodyPart(0) as MimeBodyPart
    }

    @Test
    fun aTextFileKeepsItsLineEnds() {
        for (text in listOf("one\ntwo\n", "one\r\ntwo\r\n", "one\rtwo", "no end", "")) {
            val bytes = text.toByteArray()
            assertArrayEquals(bytes, sent("text/plain", bytes).inputStream.readBytes())
        }
    }

    @Test
    fun anyOtherFileToo() {
        val bytes = ByteArray(1000) { (it * 7).toByte() }
        for (mime in listOf("application/pdf", "", "text/csv")) assertArrayEquals(bytes, sent(mime, bytes).inputStream.readBytes())
    }

    @Test
    fun aMessageAsAFileIsNotEncoded() {
        val eml = "Subject: x\r\n\r\nbody\r\n".toByteArray()
        assertNotEquals("base64", sent("message/rfc822", eml).encoding)
    }
}
