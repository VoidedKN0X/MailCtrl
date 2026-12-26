package com.vknxworks.mailctrl.mail

import com.sun.mail.smtp.SMTPAddressFailedException
import com.sun.mail.smtp.SMTPSendFailedException
import com.sun.mail.smtp.SMTPSenderFailedException
import com.sun.mail.util.MailConnectException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import javax.mail.FolderClosedException
import javax.mail.MessagingException
import javax.mail.Session
import javax.mail.StoreClosedException
import javax.mail.internet.MimeMessage
import javax.net.ssl.SSLHandshakeException

/** The connection broke after the whole message was handed over and before the server answered: it may have gone out. */
class MaybeSentException(message: String, cause: Throwable) : Exception(message, cause)

/** The connection broke before all of the message was handed over: it didn't go out, and can be tried again. */
class NotHandedException(message: String, cause: Throwable) : Exception(message, cause)

/** MailCtrl couldn't note that the message was being handed over, so it stopped before the server had all of it. */
class NotNotedException : java.io.IOException("not noted")

/** The folder was numbered again on the server: the numbers on the phone mean other messages now. */
class RenumberedException(message: String) : Exception(message)

/** Part of the server's answer is missing: that says nothing about what it has, so nothing is concluded from it. */
class IncompleteException(message: String = "incomplete answer") : Exception(message)

/** The account has no Trash (or the messages are in it): nothing was deleted, and deleting for good is asked first. */
class NoTrashException(message: String = "no trash") : Exception(message)

/** A message that tells when all of it has been written to the server, just before the line that ends it. */
open class HandedMessage : MimeMessage {
    constructor(session: Session) : super(session)
    constructor(session: Session, from: InputStream) : super(session, from)

    var onHanded: (() -> Unit)? = null

    /** From here on only the server's answer tells whether it was accepted. */
    @Volatile
    var handed = false
        private set

    override fun writeTo(os: OutputStream, ignoreList: Array<out String>?) {
        super.writeTo(os, ignoreList)
        // Only the mail server gets it without the Bcc line; a copy for a folder or the outbox is written whole.
        if (ignoreList != null) {
            onHanded?.invoke()
            handed = true
        }
    }
}

/** What a failure says about whether something was done. No Android code, so it's tested on the computer. */
object Handover {
    private fun chain(e: Throwable): Sequence<Throwable> = generateSequence(e) { x ->
        ((x as? MessagingException)?.nextException ?: x.cause).takeIf { it !== x }
    }.take(12)

    /** The server answered with a refusal, so the message didn't go out. */
    fun refused(e: Throwable): Boolean = chain(e).any {
        when (it) {
            is SMTPSendFailedException -> it.returnCode >= 400
            is SMTPAddressFailedException -> it.returnCode >= 400
            is SMTPSenderFailedException -> it.returnCode >= 400
            else -> false
        }
    }

    /** The connection to the server was never made: trying again can't do anything twice. */
    fun neverConnected(e: Throwable): Boolean =
        chain(e).any { it is UnknownHostException || it is ConnectException || it is NoRouteToHostException || it is MailConnectException }

    /**
     * The connection was lost (or never made), without a refusal. The mail library says "[EOF]" or "response: -1" when a
     * server hangs up while it waits for an answer.
     */
    fun lost(e: Throwable): Boolean = !refused(e) &&
        chain(e).none { it is SSLHandshakeException || it is UntrustedCertificateException || it is NotNotedException } &&
        (hungUp(e) || chain(e).any { it is IOException })

    fun hungUp(e: Throwable): Boolean = chain(e).any { it is MessagingException && HUNG_UP.containsMatchIn(it.message.orEmpty()) }

    private val HUNG_UP = Regex("^\\s*\\[EOF]|response: (-1\\b|\\[EOF])")

    /** No connection, or it broke: the server didn't refuse, it can be tried again later. */
    fun unreachable(e: Throwable): Boolean = chain(e).none { it is SSLHandshakeException || it is UntrustedCertificateException } &&
        chain(e).any { it is IOException || it is StoreClosedException || it is FolderClosedException || it is MailConnectException }
}
