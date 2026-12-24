package com.vknxworks.mailctrl.mail

import com.sun.mail.imap.IMAPBodyPart
import com.sun.mail.imap.IMAPMessage
import com.vknxworks.mailctrl.pgp.PgpMime
import com.vknxworks.mailctrl.smime.SmimeMime
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Base64
import java.util.Properties
import javax.mail.FolderClosedException
import javax.mail.Message
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.StoreClosedException
import javax.mail.internet.ContentType
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimePart
import javax.mail.internet.ParseException

/**
 * Takes received messages apart: their text, pictures, attachments, and what is signed or encrypted. Only
 * JavaMail, no Android code and no server, so it's tested on the computer. [tooLong] is shown in place of a text
 * that is too long.
 */
class MessageReader(private val tooLong: () -> String) {
    private class TooLongException : Exception()

    init {
        MailOptions.set()
    }

    /** For reading kept copies of small messages: no server, just the MIME rules. */
    internal val parseSession: Session by lazy {
        Session.getInstance(
            Properties().apply {
                put("mail.mime.address.strict", "false")
                put("mail.mime.decodetext.strict", "false")
                put("mail.mime.decodefilename", "true")
            },
        )
    }

    private fun InternetAddress.toAddress(): Address = Address(MailText.bare(personal?.trim().orEmpty()), address?.trim().orEmpty())

    fun addresses(list: Array<javax.mail.Address>?): List<Address> =
        list.orEmpty().filterIsInstance<InternetAddress>().map { it.toAddress() }

    /** The subject of [m], read from the header as it came. */
    fun subject(m: MimeMessage): String? =
        (runCatching { m.getHeader("Subject", null) }.getOrNull()?.let(MailText::header) ?: runCatching { m.subject }.getOrNull())?.trim()

    fun hasAttachments(p: Part): Boolean {
        if (p.isMimeType("multipart/*")) return children(p).orEmpty().any(::hasAttachments)
        return isAttachment(p)
    }

    /**
     * The parts of a multipart; null when it can't be taken apart (no boundary, or one that never comes). Fails when
     * the server is gone: a lost connection must not look like an empty message.
     */
    private fun children(p: Part): List<Part>? = try {
        (p.content as? Multipart)?.let { mp -> (0 until mp.count).map(mp::getBodyPart) }?.ifEmpty { null }
    } catch (e: Exception) {
        val fromServer = p is IMAPMessage || p is IMAPBodyPart
        if (e is FolderClosedException || e is StoreClosedException || fromServer && e !is ParseException) throw e
        null
    }

    /** The type of a part, lower case. What says nothing sensible is text (RFC 2045, section 5.2). */
    private fun typeOf(p: Part): String = runCatching { ContentType(p.contentType).baseType.lowercase() }.getOrNull()?.takeIf { it.length > 2 } ?: "text/plain"

    private fun nameOf(p: Part): String? = runCatching { p.fileName }.getOrNull()?.let(MailText::bare)?.takeIf { it.isNotBlank() }

    private fun isAttachment(p: Part): Boolean {
        // A PGP/MIME signature isn't a file for you to open.
        if (p.isMimeType("application/pgp-signature") || p.isMimeType("application/pgp-encrypted")) return false
        // Nor is an S/MIME signature (smime.p7s).
        if (p.isMimeType("application/pkcs7-signature") || p.isMimeType("application/x-pkcs7-signature")) return false
        val disposition = runCatching { p.disposition }.getOrNull()
        if (Part.ATTACHMENT.equals(disposition, ignoreCase = true)) return true
        if (p.isMimeType("message/rfc822")) return true
        if (nameOf(p) == null) return false
        // Pictures shown inside the message aren't attachments.
        if (Part.INLINE.equals(disposition, ignoreCase = true) && contentIdOf(p) != null) return false
        if (contentIdOf(p) != null && p.isMimeType("image/*") && disposition == null) return false
        return true
    }

    private fun contentIdOf(p: Part): String? = (p as? MimePart)?.let { runCatching { it.contentID }.getOrNull() }
        ?.trim()?.removePrefix("<")?.removeSuffix(">")?.takeIf { it.isNotBlank() }

    /**
     * A message from its copy as received (downloaded ahead, or kept on the phone): taken apart on the phone, no
     * server needed. The list's details ([known]) fill in what the copy can't tell, like the flags.
     */
    fun bodyFromRaw(accountId: String, folder: String, uid: Long, raw: ByteArray, known: MessageHeader?, flags: FlagState?): MessageBody {
        val source = MimeMessage(parseSession, ByteArrayInputStream(raw))
        val h = MessageHeader(
            accountId = accountId,
            folder = folder,
            uid = uid,
            from = addresses(runCatching { source.from }.getOrNull()).firstOrNull() ?: known?.from,
            to = addresses(runCatching { source.getRecipients(Message.RecipientType.TO) }.getOrNull()).ifEmpty { known?.to.orEmpty() },
            subject = subject(source) ?: known?.subject.orEmpty(),
            date = known?.date?.takeIf { it > 0 } ?: runCatching { source.sentDate?.time }.getOrNull() ?: 0L,
            seen = flags?.seen ?: known?.seen ?: false,
            flagged = flags?.flagged ?: known?.flagged ?: false,
            answered = flags?.answered ?: known?.answered ?: false,
            hasAttachments = known?.hasAttachments ?: runCatching { hasAttachments(source) }.getOrDefault(false),
            size = raw.size.toLong(),
        )
        return bodyFrom(h, source, raw)
    }

    /** A message's text, attachments and pictures, read from [source]: the parsed copy, or the server's message. */
    fun bodyFrom(h: MessageHeader, source: MimeMessage, raw: ByteArray?): MessageBody {
        val parts = collectAll(source, "")
        val pgp = pgpPayload(source, raw != null, parts)
        // Encrypted: the parts are just the version line and the encrypted blob, nothing to show yet.
        // What stands around it is kept apart: it wasn't encrypted, and has to be said.
        var outside: Shown? = null
        if (pgp is PgpPayload.Encrypted || pgp is PgpPayload.SmimeEncrypted || pgp is PgpPayload.SmimeOpaque) {
            outside = parts.around()
            parts.attachments.clear()
            parts.inlineImages.clear()
            parts.text = null
            parts.html = emptyList()
        }
        val html = parts.html
        val from = h.from?.email
        return MessageBody(
            header = h,
            cc = addresses(runCatching { source.getRecipients(Message.RecipientType.CC) }.getOrNull()),
            bcc = addresses(runCatching { source.getRecipients(Message.RecipientType.BCC) }.getOrNull()),
            replyTo = addresses(runCatching { source.replyTo }.getOrNull()).filterNot { it.email.equals(from, ignoreCase = true) },
            messageId = runCatching { source.messageID }.getOrNull(),
            references = runCatching { source.getHeader("References")?.firstOrNull() }.getOrNull(),
            html = html,
            text = parts.text,
            attachments = parts.attachments,
            inlineImages = parts.inlineImages,
            hasRemoteContent = remote(html),
            unsubscribe = runCatching { source.getHeader("List-Unsubscribe")?.firstOrNull() }.getOrNull()?.let { unsubscribeLink(it) },
            pgp = pgp,
            autocrypt = runCatching { source.getHeader("Autocrypt")?.firstOrNull() }.getOrNull()?.take(AUTOCRYPT_MAX),
            outside = outside,
        )
    }

    /**
     * PGP/MIME (encrypted or signed), or an inline encrypted or signed text, if the message has one. The signed bytes
     * have to come from the message exactly as received: [exact].
     */
    private fun pgpPayload(source: MimeMessage, exact: Boolean, parts: Collected): PgpPayload? {
        when (val found = runCatching { PgpMime.find(source) }.getOrNull()) {
            is PgpMime.Found.Encrypted -> return PgpPayload.Encrypted(found.data).also { parts.own = found.own }
            is PgpMime.Found.Signed -> if (exact) signed(found, parts)?.let { return it }
            null -> Unit
        }
        // S/MIME: encrypted or opaque signed (smime.p7m), or signed with smime.p7s.
        when (val found = runCatching { SmimeMime.find(source) }.getOrNull()) {
            is SmimeMime.Found.Encrypted -> return PgpPayload.SmimeEncrypted(found.data).also { parts.own = setOf(found.path) }
            is SmimeMime.Found.Opaque -> return PgpPayload.SmimeOpaque(found.data).also { parts.own = setOf(found.path) }
            is SmimeMime.Found.Signed -> if (exact) signed(found, parts)?.let { return it }
            null -> Unit
        }
        // Where an inline block is looked for: the first text of the message, not a text made of several parts.
        val text = parts.firstText ?: return null
        // Only at the start of a line: a block quoted in a reply ("> -----BEGIN …") isn't this message's own.
        return when {
            INLINE_ENCRYPTED.containsMatchIn(text) -> PgpPayload.InlineEncrypted(text)
            INLINE_SIGNED.containsMatchIn(text) -> PgpPayload.InlineSigned(text, parts.firstRaw, parts.firstCharset)
            else -> null
        }
    }

    /**
     * What a signed part shows, always read from the very bytes that get checked, and whether the message ([parts])
     * shows anything else than that: a third part, text around the signed part, text in the place of the signature.
     */
    private fun inside(part: Part, path: String, boundary: String, parts: Collected): Triple<ByteArray, Shown, Boolean>? {
        val content = PgpMime.signedContent(part, boundary) ?: return null
        val c = collectAll(MimeMessage(parseSession, ByteArrayInputStream(content)), PgpMime.childPath(path, 0))
        fun files(l: List<Attachment>) = l.map { it.path to it.name }
        val more = c.text?.trim() != parts.text?.trim() || c.html.map(String::trim) != parts.html.map(String::trim) || files(c.attachments) != files(parts.attachments)
        return Triple(content, Shown(c.text, c.html, c.attachments, c.inlineImages), more)
    }

    private fun signed(f: PgpMime.Found.Signed, parts: Collected): PgpPayload? =
        inside(f.part, f.path, f.boundary, parts)?.let { (content, inside, more) -> PgpPayload.Signed(content, f.signature, inside, more) }

    private fun signed(f: SmimeMime.Found.Signed, parts: Collected): PgpPayload? =
        inside(f.part, f.path, f.boundary, parts)?.let { (content, inside, more) -> PgpPayload.SmimeSigned(content, f.signature, inside, more) }

    /**
     * A decrypted PGP/MIME message (its inner MIME part), read like any message: text, pictures and attachments.
     * Returns the inner signature to check too, when it was signed and then encrypted as a separate step.
     * The decrypted message is kept in memory only (until MailCtrl locks), so its attachments can be opened.
     */
    fun decryptedBody(original: MessageBody, inner: ByteArray): Pair<MessageBody, PgpPayload?> {
        val h = original.header
        val firstLine = String(inner, 0, minOf(inner.size, 200), Charsets.ISO_8859_1).substringBefore('\n')
        // Some programs encrypt bare text instead of a MIME part.
        if (!Regex("^[A-Za-z][A-Za-z0-9-]*:").containsMatchIn(firstLine)) {
            return original.copy(text = MailText.decode(inner, null), html = emptyList(), attachments = emptyList(), inlineImages = emptyMap(), hasRemoteContent = false, pgp = null, decrypted = true) to null
        }
        val msg = MimeMessage(parseSession, ByteArrayInputStream(inner))
        val parts = collectAll(msg, "")
        val signed: PgpPayload? = (runCatching { PgpMime.find(msg) }.getOrNull() as? PgpMime.Found.Signed)?.let { signed(it, parts) }
            ?: when (val f = runCatching { SmimeMime.find(msg) }.getOrNull()) {
                // S/MIME signs first and then encrypts, so the signature is inside.
                is SmimeMime.Found.Signed -> signed(f, parts)
                is SmimeMime.Found.Opaque -> PgpPayload.SmimeOpaque(f.data).also { parts.own = setOf(f.path) }
                else -> null
            }
        // Protected headers: the real subject travels inside the encryption (the outer one can be a placeholder).
        val subject = runCatching { msg.getHeader("Subject", null)?.let(MailText::header) }.getOrNull()?.trim()
        val html = parts.html
        val body = original.copy(
            header = if (subject.isNullOrEmpty()) h else h.copy(subject = subject),
            html = html,
            text = parts.text,
            attachments = parts.attachments.map { it.copy(path = PGP_PATH + it.path) },
            inlineImages = parts.inlineImages,
            hasRemoteContent = remote(html),
            pgp = null,
            decrypted = true,
            // Around a message inside a signature, in what was encrypted. (Files there can't be opened: they are only named.)
            outside = if (signed !is PgpPayload.SmimeOpaque) original.outside else {
                val o = parts.around()
                val named = o?.copy(text = (listOfNotNull(o.text) + o.attachments.map { it.name }).joinToString("\n").ifEmpty { null }, attachments = emptyList())
                listOfNotNull(original.outside, named).reduceOrNull { a, b -> a + b }
            },
        )
        return body to signed
    }

    private class Collected {
        var html: List<String> = emptyList()
        var text: String? = null
        /** The first plain text on its own, as it was sent, for checking an inline signature over its exact bytes. */
        var firstText: String? = null
        var firstRaw: ByteArray = ByteArray(0)
        var firstCharset: String? = null
        val attachments = mutableListOf<Attachment>()
        val inlineImages = mutableMapOf<String, String>()
        var inlineBytes = 0L
        val texts = mutableMapOf<String, String>()
        /** The parts that are the encrypted message itself; everything else stands around it. */
        var own: Set<String> = emptySet()

        fun around(): Shown? {
            val files = attachments.filter { it.path !in own }
            if (text.isNullOrBlank() && html.isEmpty() && files.isEmpty()) return null
            return Shown(text?.takeIf { it.isNotBlank() }, html, files, inlineImages.filterKeys { cid -> files.any { it.contentId == cid } })
        }
    }

    /** One piece of a message's text: the paths of its plain and its HTML version. */
    private class Piece(var text: String? = null, var html: String? = null) {
        /** Plain text that is in the HTML too, in another piece. */
        var version = false
    }

    /**
     * The text of a message, in order. Versions of the same text (multipart/alternative) are one piece; the texts
     * before and after a picture or a file, and a mailing list's footer, are pieces of their own.
     */
    private fun pieces(p: Part, path: String, out: MutableList<Piece>, depth: Int) {
        val type = typeOf(p)
        if (type.startsWith("multipart/")) {
            if (depth > MAX_DEPTH) return
            val kids = children(p)
            if (kids == null) {
                if (out.size < MAX_PIECES) out += Piece(text = path)
                return
            }
            // The parts of a multipart/related after the first belong to it (its pictures).
            if (type != "multipart/alternative" && type != "multipart/related") {
                kids.forEachIndexed { i, c -> pieces(c, PgpMime.childPath(path, i), out, depth + 1) }
                return
            }
            // Everything in here is one piece; where a version is itself in pieces, they stay together.
            val inner = mutableListOf<Piece>()
            kids.forEachIndexed { i, c ->
                val own = mutableListOf<Piece>()
                pieces(c, PgpMime.childPath(path, i), own, depth + 1)
                own.forEachIndexed { n, x ->
                    val have = inner.getOrNull(n)
                    if (have == null) {
                        inner += x
                    } else {
                        have.text = have.text ?: x.text
                        have.html = have.html ?: x.html
                    }
                }
            }
            // The HTML version is complete: plain text that has no counterpart in it isn't something more.
            if (inner.any { it.html != null }) inner.filter { it.html == null }.forEach { it.version = true }
            out += inner
            return
        }
        if (out.size >= MAX_PIECES || isAttachment(p)) return
        if (type == "text/html") out += Piece(html = path)
        if (type == "text/plain") out += Piece(text = path)
    }

    /** Puts the pieces in order. With HTML in one of them, the ones that only have plain text become pages too. */
    private fun join(plan: List<Piece>, out: Collected) {
        val list = plan.map { Triple(it.text?.let(out.texts::get), it.html?.let(out.texts::get), it.version) }.filter { it.first != null || it.second != null }
        if (list.size == 1) {
            out.text = list[0].first
            out.html = listOfNotNull(list[0].second)
            return
        }
        val anyHtml = list.any { it.second != null }
        val html = mutableListOf<String>()
        val text = StringBuilder()
        var length = 0L
        var cut = plan.size >= MAX_PIECES
        for ((t, h, version) in list) {
            length += (t?.length ?: 0) + (h?.length ?: 0)
            if (length > TEXT_MAX) {
                cut = true
                break
            }
            // Every page is a web view of its own: of very many, the rest is shown as text.
            val page = h?.takeIf { html.size < PAGES_MAX } ?: t?.takeIf { anyHtml && !version }?.let(::textPage) ?: h?.let { textPage(it.replace(TAG, " ")) }
            if (page != null) if (html.size <= PAGES_MAX) html += page else html[PAGES_MAX] += page
            if (t != null) {
                if (text.isNotEmpty() && !text.endsWith("\n")) text.append('\n')
                text.append(t)
            }
        }
        if (cut) {
            if (anyHtml) html += textPage(MORE)
            text.append("\n$MORE\n")
        }
        out.html = html
        if (list.any { it.first != null }) out.text = text.toString()
    }

    /** Everything to show of [p]: a whole message, or (at [path]) one part of it. */
    private fun collectAll(p: Part, path: String): Collected {
        val out = Collected()
        val plan = mutableListOf<Piece>()
        pieces(p, path, plan, 0)
        collect(p, path, plan.flatMap { listOfNotNull(it.text, it.html) }.toSet(), out, 0)
        if (out.texts.isNotEmpty()) join(plan, out)
        return out
    }

    private fun collect(p: Part, path: String, wanted: Set<String>, out: Collected, depth: Int) {
        val type = typeOf(p)
        if (type.startsWith("multipart/")) {
            if (depth > MAX_DEPTH) return
            val kids = children(p)
            if (kids == null) {
                if (path in wanted) out.texts[path] = rawText(p).orEmpty()
                return
            }
            kids.forEachIndexed { i, c -> collect(c, PgpMime.childPath(path, i), wanted, out, depth + 1) }
            return
        }
        val cid = contentIdOf(p)
        val size = runCatching { p.size.toLong() }.getOrDefault(-1L)
        val file = isAttachment(p)
        when {
            // OpenPGP's own parts (a signature, the "Version: 1" line) are handled by MailCtrl, not shown as files.
            type == "application/pgp-signature" || type == "application/pgp-encrypted" -> Unit
            // Likewise an S/MIME signature (smime.p7s).
            SmimeMime.isSignaturePart(type) -> Unit
            !file && (type == "text/html" || type == "text/plain") -> if (path in wanted) {
                val said = runCatching { ContentType(p.contentType).getParameter("charset") }.getOrNull()
                val bytes = textBytes(p)
                val text = if (bytes == null) tooLong() else MailText.decode(bytes, said, type == "text/html")
                if (type == "text/plain" && out.firstText == null) {
                    out.firstText = text
                    out.firstRaw = bytes ?: ByteArray(0)
                    out.firstCharset = said
                }
                out.texts[path] = text
            }
            !file && type.startsWith("text/") -> Unit // other text versions (calendar, enriched): ignored
            else -> {
                val name = nameOf(p) ?: if (type == "message/rfc822") "message.eml" else "attachment"
                val isInline = cid != null && type.startsWith("image/") && !Part.ATTACHMENT.equals(runCatching { p.disposition }.getOrNull(), true)
                out.attachments += Attachment(path, name, type, size, cid, isInline)
                // Pictures inside the message are fetched right away (small ones), so the message shows complete.
                if (isInline && cid != null && size in 0..INLINE_MAX && out.inlineBytes + size <= INLINE_TOTAL_MAX) {
                    runCatching {
                        val bytes = p.inputStream.use { it.readLimited(INLINE_MAX) }
                        out.inlineBytes += bytes.size
                        out.inlineImages[cid] = "data:$type;base64," + Base64.getEncoder().encodeToString(bytes)
                    }
                }
            }
        }
    }

    private fun rawText(p: Part): String? = runCatching {
        val raw = (p as? MimeBodyPart)?.rawInputStream ?: (p as? MimeMessage)?.rawInputStream ?: return null
        MailText.decode(raw.use { it.readLimited(TEXT_MAX) }, null).ifBlank { null }
    }.getOrNull()

    private fun InputStream.readLimited(max: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val n = read(buf)
            if (n < 0) break
            total += n
            if (total > max) throw TooLongException()
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    /** The bytes of a text part, its transfer encoding undone; null when there are too many. */
    private fun textBytes(p: Part): ByteArray? = try {
        p.inputStream.use { it.readLimited(TEXT_MAX) }
    } catch (e: TooLongException) {
        null
    } catch (e: Exception) {
        // An encoding the phone can't undo: show the text as it came, rather than nothing.
        try {
            ((p as? MimeBodyPart)?.rawInputStream ?: (p as? MimeMessage)?.rawInputStream)?.use { it.readLimited(TEXT_MAX) } ?: ByteArray(0)
        } catch (e2: TooLongException) {
            null
        }
    }

    companion object {
        const val PGP_PATH = "pgp:"
        private const val INLINE_MAX = 3L * 1024 * 1024
        private const val INLINE_TOTAL_MAX = 12L * 1024 * 1024
        private const val TEXT_MAX = 6L * 1024 * 1024
        /** Pieces of text that are read; what is left out is marked with [MORE]. */
        private const val MAX_PIECES = 1000

        /** Stands where the rest of a message isn't shown. */
        private const val MORE = "[…]"
        private const val MAX_DEPTH = 80
        private const val PAGES_MAX = 20
        private val TAG = Regex("<[^>]*>")

        /** Plain text as an HTML page of its own. */
        fun textPage(text: String): String = "<pre>${escaped(text)}</pre>"

        fun remote(pages: List<String>): Boolean = pages.any(REMOTE::containsMatchIn)

        fun escaped(text: String): String = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

        /** An Autocrypt header longer than this isn't a key MailCtrl wants (a normal one is a few kilobytes). */
        private const val AUTOCRYPT_MAX = 64 * 1024

        private val INLINE_ENCRYPTED = Regex("(?m)^[ \\t]*-----BEGIN PGP MESSAGE-----")
        private val INLINE_SIGNED = Regex("(?m)^[ \\t]*-----BEGIN PGP SIGNED MESSAGE-----")

        /** Pictures, styles or frames from the internet in an HTML message. */
        val REMOTE = Regex("""(?i)(\bsrc\s*=|\bsrcset\s*=|\bbackground\s*=|\bposter\s*=|url\s*\(|@import)\s*["']?\s*(https?:)?//""")

        private fun unsubscribeLink(header: String): String? {
            val links = Regex("<([^>]+)>").findAll(header).map { it.groupValues[1].trim() }.toList()
            return links.firstOrNull { it.startsWith("https://", true) } ?: links.firstOrNull { it.startsWith("mailto:", true) }
        }
    }
}
