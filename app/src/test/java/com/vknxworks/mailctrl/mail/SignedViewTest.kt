package com.vknxworks.mailctrl.mail

import com.vknxworks.mailctrl.data.pgp.MessageChecker
import com.vknxworks.mailctrl.data.pgp.PgpView
import com.vknxworks.mailctrl.data.pgp.StoredKey
import com.vknxworks.mailctrl.data.smime.SmimeSigView
import com.vknxworks.mailctrl.pgp.CertLookup
import com.vknxworks.mailctrl.pgp.KeyType
import com.vknxworks.mailctrl.pgp.PgpEngine
import com.vknxworks.mailctrl.smime.Pkcs12
import com.vknxworks.mailctrl.smime.SmimeEngine
import com.vknxworks.mailctrl.smime.SmimeEngineTest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/**
 * Only exactly what a signature covers may stand under "Signed by": real signatures by made-up people, with all sorts
 * of things put around them. The same cases as in MailCtrl for Linux (signed_view_tests.rs).
 */
class SignedViewTest {
    private companion object {
        const val EVIL = "PAY 500 TO MALLORY"
        const val REAL = "The real words of Bob."
        val bob by lazy { PgpEngine.generate("Bob", "bob@example.org", CharArray(0), KeyType.CURVE25519) }
        val alice by lazy { PgpEngine.generate("Alice", "alice@example.org", CharArray(0), KeyType.CURVE25519) }
        val smimeSigner by lazy { Pkcs12.read(Base64.getDecoder().decode(SmimeEngineTest.P12), "s3cret".toCharArray()) }
    }

    private class Case(
        val name: String,
        val mail: String,
        /** It has a part that is signed; else the message must count as not signed at all. */
        val signed: Boolean,
        /** There is more, and it can only be seen as not signed. */
        val more: Boolean,
        /** The signature itself doesn't stay out of sight in the whole message. */
        val leftover: Boolean = false,
    )

    private fun part(type: String, text: String) = "Content-Type: $type\r\n\r\n$text"

    private fun multi(sub: String, b: String, vararg parts: String) =
        "Content-Type: multipart/$sub; boundary=\"$b\"\r\n\r\n" + parts.joinToString("") { "--$b\r\n$it\r\n" } + "--$b--\r\n"

    private fun crlf(b: ByteArray) = String(b).trimEnd().replace("\r\n", "\n").replace("\n", "\r\n")

    private fun sig(data: String) = crlf(PgpEngine.signDetached(data.toByteArray(), PgpEngine.unlock(bob, CharArray(0))))

    private fun signed(content: String, vararg more: String) =
        multi("signed; micalg=pgp-sha256; protocol=\"application/pgp-signature\"", "sig-1", content, part("application/pgp-signature; name=signature.asc", sig(content)), *more)

    private fun smimeSigned(content: String, vararg more: String): String {
        val der = Base64.getMimeEncoder().encodeToString(SmimeEngine.sign(content.toByteArray(), smimeSigner))
        return multi("signed; micalg=sha-256; protocol=\"application/pkcs7-signature\"", "sig-2", content, "Content-Type: application/pkcs7-signature; name=smime.p7s\r\nContent-Transfer-Encoding: base64\r\n\r\n$der", *more)
    }

    private fun clear(text: String) = "-----BEGIN PGP SIGNED MESSAGE-----\r\nHash: SHA256\r\n\r\n$text\r\n${sig(text)}"

    private fun encrypted(inner: String, sign: Boolean): String {
        val data = PgpEngine.encrypt(inner.toByteArray(), listOf(PgpEngine.encryptionKey(alice)!!), if (sign) PgpEngine.unlock(bob, CharArray(0)) else null)
        return multi("encrypted; protocol=\"application/pgp-encrypted\"", "enc-1", part("application/pgp-encrypted", "Version: 1"), part("application/octet-stream; name=encrypted.asc", crlf(data)))
    }

    private fun cases(): List<Case> {
        val real = part("text/plain; charset=utf-8", REAL)
        val evil = part("text/plain; charset=utf-8", EVIL)
        val evilHtml = part("text/html; charset=utf-8", "<p>$EVIL</p>")
        val evilFile = "Content-Type: text/plain; name=\"$EVIL.txt\"\r\nContent-Disposition: attachment; filename=\"$EVIL.txt\"\r\n\r\n$EVIL"
        fun mixed(vararg p: String) = multi("mixed", "mix-1", *p)
        val both = multi("alternative", "alt-2", real, part("text/html; charset=utf-8", "<p>$REAL</p>")).trimEnd()
        return listOf(
            Case("signed, nothing else", signed(real), true, false),
            Case("a third part", signed(real, evil), true, true),
            Case("a third part, HTML", signed(real, evilHtml), true, true),
            Case("a file as third part", signed(real, evilFile), true, true),
            Case("text in the signature's part", multi("signed; protocol=\"application/pgp-signature\"", "sig-1", real, part("text/plain", "$EVIL\r\n${sig(real)}")), true, true, leftover = true),
            Case("text before and after a signed part", mixed(evil, signed(real), evil), true, true),
            Case("HTML before a signed part", mixed(evilHtml, signed(real)), true, true),
            Case("inline signed, nothing else", part("text/plain; charset=utf-8", clear(REAL)), true, false),
            Case("text around an inline block", part("text/plain; charset=utf-8", "$EVIL\r\n${clear(REAL)}\r\n$EVIL"), true, true),
            Case("HTML next to an inline block", multi("alternative", "alt-1", part("text/plain", clear(REAL)), evilHtml), true, true),
            Case("another text part after an inline block", mixed(part("text/plain", clear(REAL)), evil), true, true),
            Case("a file next to an inline block", mixed(part("text/plain", clear(REAL)), evilFile), true, true),
            Case("signed and encrypted", encrypted(real, true), true, false),
            Case("signed, then encrypted", encrypted(signed(real), false), true, false),
            Case("more in the encrypted message than was signed", encrypted(mixed(evil, signed(real)), false), true, true),
            Case("text around an encrypted and signed part", mixed(evil, encrypted(real, true)), true, true),
            Case("S/MIME signed, nothing else", smimeSigned(real), true, false),
            Case("text around an S/MIME signed part", mixed(evil, smimeSigned(real), evil), true, true),
            Case("a third part, S/MIME", smimeSigned(real, evil), true, true),
            Case("a signed message forwarded as a file", mixed(evil, "Content-Type: message/rfc822\r\n\r\nFrom: Bob <bob@example.org>\r\nTo: carol@example.org\r\nSubject: the first one\r\nMIME-Version: 1.0\r\n${signed(real)}"), false, false),
            Case("an inline block quoted in an answer", part("text/plain", "$EVIL\r\n" + clear(REAL).lines().joinToString("\r\n") { "> $it" }), false, false),
            Case("the signed part's line in the middle of a line", "Content-Type: multipart/signed; protocol=\"application/pgp-signature\"; boundary=\"sig-1\"\r\n\r\nx --sig-1\r\n$evil\r\n--sig-1\r\n$real\r\n--sig-1\r\n${part("application/pgp-signature", sig(real))}\r\n--sig-1--\r\n", true, false),
            Case("signed text with an HTML version of its own", signed(both), true, false),
            Case("the signed part's boundary used earlier too", mixed("Content-Type: text/calendar\r\n\r\n${signed(real)}", signed(real).replace(REAL, EVIL)), false, false),
        )
    }

    private val reader = MessageReader { "" }

    private fun everything(b: MessageBody) = "${b.text} ${b.html} ${b.attachments.joinToString { it.name }}"

    private fun problems(known: Boolean): List<String> = buildList {
        val rings = if (known) listOf(bob, alice) else listOf(alice)
        val lookup = CertLookup { id -> rings.map(PgpEngine::publicOf).firstOrNull { it.getPublicKey(id) != null } }
        val checker = MessageChecker(
            lookup = lookup,
            secretKeys = { listOf(StoredKey(PgpEngine.info(alice), alice)) },
            unlockedKey = { PgpEngine.unlock(alice, CharArray(0)) },
            decryptedBody = reader::decryptedBody,
            smimeVerify = { content, s -> SmimeEngine.verify(content, s).let { v -> SmimeSigView(v.status, null, false, null) to v.content } },
            smimeDecrypt = { SmimeEngine.decrypt(it, listOf(smimeSigner)) },
            say = { it.toString() },
        )
        for (c in cases()) {
            val raw = "From: Bob <bob@example.org>\r\nTo: Alice <alice@example.org>\r\nSubject: ${c.name}\r\nMIME-Version: 1.0\r\n${c.mail}"
            val v: PgpView = runBlocking { checker.read(reader.bodyFromRaw("a", "INBOX", 1, raw.toByteArray(), null, null)) }
            val shown = everything(v.body)
            if (v.error != null || v.locked != null) add("${c.name}: ${v.error}")
            if (v.signed && EVIL in shown) add("${c.name}: under a signature: $shown")
            if (!known && "S/MIME" !in c.name) {
                if (v.signed) add("${c.name}: signed by an unknown key")
                // Text around an encrypted part: left out, and that is said.
                if (c.name.startsWith("text around an encrypted") && v.whole == null) add("${c.name}: nothing says that there is more")
                if (c.more != v.partSigned && !c.name.startsWith("text around an encrypted")) add("${c.name}: said to be signed in part: ${v.partSigned}")
                continue
            }
            if (c.signed != v.signed) add("${c.name}: signed ${v.signed}, ${v.signature?.status}")
            if (c.signed && REAL !in shown) add("${c.name}: the signed text isn't there: $shown")
            val rest = v.whole?.let(::everything)
            if (c.more != (rest != null) || rest != null && (EVIL !in rest || REAL !in rest || "BEGIN PGP" in rest && !c.leftover)) add("${c.name}: the whole message: $rest")
        }
    }

    @Test
    fun onlyWhatIsSignedStandsUnderSignedBy() {
        val bad = problems(known = true)
        assertTrue("${bad.size} problems:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun nothingIsSignedByAnUnknownKey() {
        val bad = problems(known = false)
        assertTrue("${bad.size} problems:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
