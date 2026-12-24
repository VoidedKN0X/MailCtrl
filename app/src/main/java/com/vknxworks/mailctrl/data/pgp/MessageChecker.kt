package com.vknxworks.mailctrl.data.pgp

import com.vknxworks.mailctrl.data.smime.SmimeSigView
import com.vknxworks.mailctrl.mail.MailText
import com.vknxworks.mailctrl.mail.MessageBody
import com.vknxworks.mailctrl.mail.MessageReader
import com.vknxworks.mailctrl.mail.PgpPayload
import com.vknxworks.mailctrl.mail.Shown
import com.vknxworks.mailctrl.pgp.CertLookup
import com.vknxworks.mailctrl.pgp.Decrypted
import com.vknxworks.mailctrl.pgp.KeyInfo
import com.vknxworks.mailctrl.pgp.PgpEngine
import com.vknxworks.mailctrl.pgp.PgpFailure
import com.vknxworks.mailctrl.pgp.SigCheck
import com.vknxworks.mailctrl.pgp.SigStatus
import com.vknxworks.mailctrl.pgp.UnlockedKey
import com.vknxworks.mailctrl.smime.SmimeFailure
import com.vknxworks.mailctrl.smime.SmimeSigStatus

/** A message as shown after OpenPGP: its (decrypted) content and what MailCtrl found out. */
data class PgpView(
    val body: MessageBody,
    /** It was encrypted (whether or not it could be decrypted). */
    val encrypted: Boolean = false,
    val signature: SigCheck? = null,
    /** It's encrypted to this key of yours, whose passphrase is needed. */
    val locked: KeyInfo? = null,
    /** Why it couldn't be decrypted or checked, for people. */
    val error: String? = null,
    /** It was S/MIME (encrypted with S/MIME, when [encrypted]). */
    val smime: Boolean = false,
    /** Its S/MIME signature, checked. */
    val smimeSignature: SmimeSigView? = null,
    /** The message was inside an S/MIME signature (opaque signed) and has been taken out of it. */
    val unwrapped: Boolean = false,
    /** Only the signed (or encrypted) part of the message is in [body]: this is everything. */
    val whole: MessageBody? = null,
    /** The signature can't be checked, and it is for a part of the message only: all of it is in [body]. */
    val partSigned: Boolean = false,
    /** [whole] has something that wasn't encrypted, next to what was. */
    val partEncrypted: Boolean = false,
) {
    /** What to show; [everything]: also what isn't signed, and then nothing may say "Signed by". */
    fun shown(everything: Boolean): MessageBody = whole?.takeIf { everything } ?: body

    /** A good signature: what [body] shows must be exactly what it covers. */
    val signed: Boolean get() = signature?.status == SigStatus.VALID || smimeSignature?.status == SmimeSigStatus.VALID
}

/**
 * Decrypts a message and checks its signature. Only exactly what a good signature covers is shown as signed: with
 * anything else in the message, only the signed part is in [PgpView.body] and everything in [PgpView.whole].
 * No Android code, so it's tested on the computer.
 */
class MessageChecker(
    private val lookup: CertLookup,
    private val secretKeys: () -> List<StoredKey>,
    private val unlockedKey: (String) -> UnlockedKey?,
    private val decryptedBody: (MessageBody, ByteArray) -> Pair<MessageBody, PgpPayload?>,
    private val smimeVerify: suspend (ByteArray?, ByteArray) -> Pair<SmimeSigView, ByteArray?>,
    private val smimeDecrypt: suspend (ByteArray) -> ByteArray,
    /** A failed step, said for people. */
    private val say: (Exception) -> String,
) {
    suspend fun read(body: MessageBody, key: UnlockedKey? = null): PgpView =
        open(body, key).let {
            val mixed = it.encrypted && it.whole != null && (it.partEncrypted || body.outside != null)
            // S/MIME has no way to see that an encrypted message was changed on its way; only a good signature shows that.
            val unsure = it.encrypted && it.smime
            // With text that anyone could write next to text that was encrypted, nothing in there may go out.
            val whole = it.whole?.copy(noRemote = mixed || unsure, apart = it.whole.apart.takeIf { mixed })
            it.copy(body = it.body.copy(noRemote = unsure && !it.signed), whole = whole, partEncrypted = mixed)
        }

    private suspend fun open(body: MessageBody, key: UnlockedKey?): PgpView = try {
        when (val p = body.pgp) {
            null -> PgpView(body)
            is PgpPayload.Signed -> PgpView(body, signature = detached(p)).onlySigned(p.inside, p.more)
            is PgpPayload.InlineSigned -> inlineSigned(body, p)
            is PgpPayload.Encrypted -> {
                val (locked, dec) = decrypt(body, p.data, key)
                locked ?: encrypted(body, dec!!)
            }
            is PgpPayload.InlineEncrypted -> inlineEncrypted(body, p, key)
            is PgpPayload.SmimeSigned -> PgpView(body, smime = true, smimeSignature = smimeCheck(p.content, p.signature).first).onlySigned(p.inside, p.more)
            is PgpPayload.SmimeOpaque -> smimeOpaque(body, p.data, encrypted = false)
            is PgpPayload.SmimeEncrypted -> smimeEncrypted(body, p.data)
        }
    } catch (e: PgpFailure) {
        PgpView(body.copy(pgp = null), encrypted = body.pgp is PgpPayload.Encrypted, error = say(e)).apartFromOutside()
    } catch (e: SmimeFailure) {
        PgpView(body.copy(pgp = null), encrypted = body.pgp is PgpPayload.SmimeEncrypted, error = say(e), smime = true).apartFromOutside()
    }

    // ------------------------------------------------------------------ what a signature covers

    /** [inside]: what the signed bytes themselves show; [more]: the message has something else too. */
    private fun PgpView.onlySigned(inside: Shown, more: Boolean): PgpView = (if (signed) cut(inside, more) else copy(partSigned = more)).apartFromOutside()

    /** The same for a signed text in the plain text, next to other text, an HTML version or files. */
    private fun PgpView.onlySignedText(text: String): PgpView {
        val more = body.html.isNotEmpty() || body.attachments.isNotEmpty() || body.text.orEmpty().trim() != text.trim()
        return (if (signed) cut(Shown(text, emptyList()), more) else copy(partSigned = more && signature != null)).apartFromOutside()
    }

    private fun PgpView.cut(inside: Shown, more: Boolean): PgpView = copy(
        body = body.copy(
            text = inside.text,
            html = inside.html,
            attachments = if (body.decrypted) inside.attachments.map { it.copy(path = MessageReader.PGP_PATH + it.path) } else inside.attachments,
            inlineImages = inside.inlineImages,
            hasRemoteContent = MessageReader.remote(inside.html),
        ),
        whole = if (more) body else null,
    )

    /**
     * An encrypted (or signed) part with something around it: that is only shown with the whole message, and said.
     * With a signature that isn't good, there's nothing to keep it apart from: all is shown, as not signed.
     */
    private fun PgpView.apartFromOutside(): PgpView {
        val o = body.outside ?: return this
        val b = whole ?: body
        val s = o + b.shown
        val all = b.copy(text = s.text, html = s.html, attachments = s.attachments, inlineImages = s.inlineImages, hasRemoteContent = MessageReader.remote(s.html), outside = null, apart = o to b.shown)
        return if (signed || encrypted) copy(body = body.copy(outside = null), whole = all) else copy(body = all, partSigned = true)
    }

    // ------------------------------------------------------------------ OpenPGP

    /** A signature check that never fails the whole message: a broken signature reads as "bad". */
    private fun check(block: () -> SigCheck): SigCheck = try {
        block()
    } catch (e: PgpFailure) {
        SigCheck(SigStatus.BAD, 0L)
    }

    private fun detached(p: PgpPayload.Signed) = check { PgpEngine.verifyDetached(p.content, p.signature, lookup) }

    private fun inlineSigned(body: MessageBody, p: PgpPayload.InlineSigned): PgpView {
        // The signed bytes as they came; a text in a character set like UTF-16 has no lines to find that way.
        val c = PgpEngine.parseCleartext(p.raw) { MailText.decode(it, p.charset) }
            ?: PgpEngine.parseCleartext(p.text, MailText.charsetOf(p.raw, p.charset))
            ?: return PgpView(body)
        // Without the lines of the signature; other texts of the message stay.
        val all = c.around ?: c.shown
        val view = PgpView(body.copy(text = body.text?.replaceFirst(p.text, all) ?: all, pgp = null), signature = check { PgpEngine.verifyCleartext(c, lookup) })
        return view.onlySignedText(c.shown)
    }

    private fun encrypted(body: MessageBody, dec: Decrypted): PgpView {
        val (shown, signed) = decryptedBody(body, dec.data)
        // (An S/MIME signature in there isn't taken apart, so nothing stands around it.)
        val inner = shown.copy(outside = body.outside)
        // A signature over all that was encrypted; or one inside, over a part of it.
        if (dec.signature == null && signed is PgpPayload.Signed) {
            return PgpView(inner, encrypted = true, signature = detached(signed)).onlySigned(signed.inside, signed.more)
        }
        return PgpView(inner, encrypted = true, signature = dec.signature).apartFromOutside()
    }

    private fun inlineEncrypted(body: MessageBody, p: PgpPayload.InlineEncrypted, key: UnlockedKey?): PgpView {
        val block = INLINE_BLOCK.find(p.text)?.value ?: return PgpView(body)
        // The text around the block, an HTML version that says more than that, and files weren't encrypted.
        val rest = (body.text ?: p.text).replaceFirst(block, "\n").lines().filter { it.isNotBlank() }.joinToString("\n").ifEmpty { null }
        val html = body.html.takeIf { l -> words(l.joinToString(" ") { it.replace(TAG, " ") }.replace(INLINE_BLOCK_ANYWHERE, " ")) != words(rest.orEmpty()) }.orEmpty()
        val around = Shown(rest, html, body.attachments, body.inlineImages).takeIf { !it.isEmpty }
        val only = body.copy(text = null, html = emptyList(), attachments = emptyList(), inlineImages = emptyMap(), hasRemoteContent = false, outside = around)
        val (locked, dec) = try {
            decrypt(only, block.toByteArray(Charsets.US_ASCII), key)
        } catch (e: PgpFailure) {
            PgpView(only.copy(pgp = null), encrypted = true, error = say(e)).apartFromOutside() to null
        }
        if (locked != null) return locked.copy(partEncrypted = around != null)
        val clear = MailText.decode(dec!!.data, null)
        // Signed in cleartext, then encrypted: check that signature too.
        val inner = PgpEngine.parseCleartext(clear)
        val all = inner?.let { it.around ?: it.shown } ?: clear
        val signature = dec.signature ?: inner?.let { c -> check { PgpEngine.verifyCleartext(c, lookup) } }
        return PgpView(only.copy(text = all, pgp = null, decrypted = true), encrypted = true, signature = signature)
            .onlySignedText(if (dec.signature != null) all else inner?.shown.orEmpty()).copy(partEncrypted = around != null)
    }

    /** What's shown when it can't be decrypted (now), or the decrypted message. */
    private fun decrypt(body: MessageBody, data: ByteArray, key: UnlockedKey?): Pair<PgpView?, Decrypted?> {
        val ids = PgpEngine.recipients(data)
        val mine = secretKeys().filter { k -> 0L in ids || ids.any { id -> k.ring.getPublicKey(id) != null } }
        if (mine.isEmpty()) return PgpView(body, encrypted = true, error = say(PgpFailure(PgpFailure.Kind.NO_SECRET_KEY))).apartFromOutside() to null
        val open = (listOfNotNull(key) + mine.mapNotNull { unlockedKey(it.info.fingerprint) }).distinctBy { it.fingerprint }
        if (open.isEmpty()) return PgpView(body, encrypted = true, locked = mine.first().info).apartFromOutside() to null
        return null to PgpEngine.decrypt(data, open, lookup)
    }

    // ------------------------------------------------------------------ S/MIME

    /** An S/MIME signature check that never fails the whole message: a broken signature reads as "bad". */
    private suspend fun smimeCheck(content: ByteArray?, signature: ByteArray): Pair<SmimeSigView, ByteArray?> = try {
        smimeVerify(content, signature)
    } catch (e: SmimeFailure) {
        SmimeSigView(if (e.kind == SmimeFailure.Kind.UNSUPPORTED) SmimeSigStatus.UNSUPPORTED else SmimeSigStatus.BAD, null, false, null) to null
    }

    /** An opaque S/MIME signature: check it and show the message inside it. */
    private suspend fun smimeOpaque(body: MessageBody, data: ByteArray, encrypted: Boolean): PgpView {
        val (sig, content) = smimeCheck(null, data)
        if (content == null) return PgpView(body.copy(pgp = null), encrypted = encrypted, smime = true, smimeSignature = sig).apartFromOutside()
        val (shown, _) = decryptedBody(body, content)
        return PgpView(shown.copy(decrypted = encrypted), encrypted = encrypted, smime = true, smimeSignature = sig, unwrapped = true).apartFromOutside()
    }

    /** An S/MIME encrypted message: decrypt it with your certificates, then check a signature inside. */
    private suspend fun smimeEncrypted(body: MessageBody, data: ByteArray): PgpView {
        val (decrypted, signed) = decryptedBody(body, smimeDecrypt(data))
        val shown = decrypted.copy(smimeEncrypted = true)
        return when (signed) {
            is PgpPayload.SmimeSigned ->
                PgpView(shown, encrypted = true, smime = true, smimeSignature = smimeCheck(signed.content, signed.signature).first).onlySigned(signed.inside, signed.more)
            is PgpPayload.SmimeOpaque -> smimeOpaque(shown, signed.data, encrypted = true)
            else -> PgpView(shown, encrypted = true, smime = true).apartFromOutside()
        }
    }

    private companion object {
        val INLINE_BLOCK = Regex("(?m)^[ \\t]*-----BEGIN PGP MESSAGE-----[\\s\\S]*?-----END PGP MESSAGE-----")
        val INLINE_BLOCK_ANYWHERE = Regex("-----BEGIN PGP MESSAGE-----[\\s\\S]*?-----END PGP MESSAGE-----")
        val TAG = Regex("<[^>]*>")

        /** Text without its layout, to see whether an HTML version says the same. */
        fun words(s: String): String = s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&").filterNot { it.isWhitespace() || it == '\u00A0' }
    }
}
