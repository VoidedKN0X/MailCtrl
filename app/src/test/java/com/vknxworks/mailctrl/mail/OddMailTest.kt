package com.vknxworks.mailctrl.mail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** Mail as it isn't supposed to be (all of it made up): broken MIME, every character set, text in several parts. */
class OddMailTest {
    private class Odd(
        val name: String,
        val raw: ByteArray,
        val subject: String? = null,
        /** Must be in the text or the HTML. */
        val text: String? = null,
        /** The names of the attachments (null: not looked at). */
        val files: List<String>? = null,
    )

    private val reader = MessageReader { "(too long)" }

    private fun head(subject: String) =
        "From: Bob <bob@example.org>\r\nTo: alice@example.org\r\nDate: Tue, 01 Dec 2026 10:00:00 +0100\r\nMessage-ID: <odd@example.org>\r\nSubject: $subject\r\nMIME-Version: 1.0\r\n"

    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun open(raw: ByteArray) = reader.bodyFromRaw("a", "INBOX", 1, raw, null, null)

    private fun problems(all: List<Odd>): List<String> = buildList {
        for (o in all) {
            val b = try {
                open(o.raw)
            } catch (e: Throwable) {
                add("${o.name}: can't be opened: $e")
                continue
            }
            if (o.subject != null && b.header.subject != o.subject) add("${o.name}: the subject is '${b.header.subject.take(80)}', not '${o.subject.take(80)}'")
            if (o.text != null && b.text?.contains(o.text) != true && !b.html.joinToString("").contains(o.text)) {
                add("${o.name}: no '${o.text}' in text '${b.text?.take(80)}' / html '${b.html.toString().take(120)}'")
            }
            val names = b.attachments.map { it.name }
            if (o.files != null && names != o.files) add("${o.name}: attachments $names, not ${o.files}")
        }
    }

    private fun check(all: List<Odd>) {
        val bad = problems(all)
        assertTrue("${bad.size} of ${all.size}:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /** name, the text, its bytes in hex */
    private val charsets = listOf(
        Triple("iso-8859-1", "Größe für Zoë", "4772f6df652066fc72205a6feb"),
        Triple("iso-8859-2", "Zażółć gęślą jaźń", "5a61bff3b3e62067eab66cb1206a61bcf1"),
        Triple("iso-8859-5", "Привет мир", "bfe0d8d2d5e220dcd8e0"),
        Triple("iso-8859-7", "Καλημέρα", "cae1ebe7ecddf1e1"),
        Triple("iso-8859-9", "Şimdi ığü", "de696d646920fdf0fc"),
        Triple("iso-8859-15", "100 € café", "31303020a420636166e9"),
        Triple("windows-1250", "Příliš žluťoučký", "50f8ed6c699a209e6c759d6f75e86bfd"),
        Triple("windows-1251", "Привет мир", "cff0e8e2e5f220ece8f0"),
        Triple("windows-1252", "“quoted” – 5 €", "9371756f74656494209620352080"),
        Triple("cp1252", "“quoted” – 5 €", "9371756f74656494209620352080"),
        Triple("windows-1253", "Καλημέρα", "cae1ebe7ecddf1e1"),
        Triple("windows-1255", "שלום עולם", "f9ece5ed20f2e5eced"),
        Triple("iso-8859-8-i", "שלום עולם", "f9ece5ed20f2e5eced"),
        Triple("windows-1256", "مرحبا", "e3d1cdc8c7"),
        Triple("windows-1257", "Ąžuolas", "c0fe756f6c6173"),
        Triple("koi8-r", "Привет мир", "f0d2c9d7c5d420cdc9d2"),
        Triple("koi8-u", "Привіт", "f0d2c9d7a6d4"),
        Triple("windows-874", "สวัสดี", "cac7d1cab4d5"),
        Triple("tis-620", "สวัสดี", "cac7d1cab4d5"),
        Triple("macintosh", "Größe", "47729aa765"),
        Triple("ibm850", "Größe", "477294e165"),
        Triple("shift_jis", "日本語テスト", "93fa967b8cea836583588367"),
        Triple("euc-jp", "日本語テスト", "c6fccbdcb8eca5c6a5b9a5c8"),
        Triple("iso-2022-jp", "日本語テスト", "1b2442467c4b5c386c2546253925481b2842"),
        Triple("gb2312", "你好世界", "c4e3bac3cac0bde7"),
        Triple("gbk", "你好世界", "c4e3bac3cac0bde7"),
        Triple("gb18030", "你好世界", "c4e3bac3cac0bde7"),
        Triple("big5", "你好世界", "a741a66ea540acc9"),
        Triple("euc-kr", "안녕하세요", "bec8b3e7c7cfbcbcbfe4"),
        Triple("ks_c_5601-1987", "안녕하세요", "bec8b3e7c7cfbcbcbfe4"),
        Triple("utf-7", "Größe", "47722b4150594133772d65"),
        Triple("utf-16", "日本語", "fffee5652c679e8a"),
        Triple("utf-16le", "日本語", "e5652c679e8a"),
        Triple("utf-16be", "日本語", "65e5672c8a9e"),
        Triple("utf8", "Größe 日本", "4772c3b6c39f6520e697a5e69cac"),
        Triple("UTF-8", "Größe 日", "4772c3b6c39f6520e697a5"),
        Triple("us-ascii", "Größe", "4772c3b6c39f65"),
        Triple("us-ascii", "Größe", "4772f6df65"),
        Triple("x-unknown", "Größe", "4772c3b6c39f65"),
        Triple("", "Größe 日本", "4772c3b6c39f6520e697a5e69cac"),
        Triple("", "“Größe”", "934772f6df6594"),
        Triple("unknown-8bit", "Größe", "4772c3b6c39f65"),
    )

    @Test
    fun everyCharacterSet() = check(
        charsets.flatMap { (cs, text, hex) ->
            val b = bytes(hex)
            val type = "Content-Type: text/plain" + if (cs.isEmpty()) "" else "; charset=$cs"
            listOfNotNull(
                Odd("$cs, base64", (head("x") + type + "\r\nContent-Transfer-Encoding: base64\r\n\r\n" + Base64.getEncoder().encodeToString(b) + "\r\n").toByteArray(), "x", text, emptyList()),
                // UTF-16 has zero bytes: only as base64.
                if (0.toByte() in b) null else Odd("$cs, 8bit", (head("x") + type + "\r\nContent-Transfer-Encoding: 8bit\r\n\r\n").toByteArray() + b + "\r\n".toByteArray(), "x", text, emptyList()),
            )
        },
    )

    @Test
    fun everyCharacterSetInASubject() = check(
        charsets.filter { it.first !in setOf("", "us-ascii", "x-unknown", "unknown-8bit") }.map { (cs, text, hex) ->
            Odd("$cs in the subject", (head("=?$cs?B?${Base64.getEncoder().encodeToString(bytes(hex))}?=") + "\r\nx\r\n").toByteArray(), text, "x", emptyList())
        },
    )

    @Test
    fun htmlThatNamesItsOwnCharacterSet() {
        val h = "Content-Type: text/html\r\nContent-Transfer-Encoding: 8bit\r\n\r\n"
        fun page(meta: String) = "<html><head>$meta</head><body>".toByteArray()
        check(
            listOf(
                Odd("meta charset", (head("x") + h).toByteArray() + page("<meta charset=\"iso-8859-2\">") + bytes("5a61bff3b3e6") + "</body></html>".toByteArray(), text = "Zażółć"),
                Odd("meta http-equiv", (head("x") + h).toByteArray() + page("<meta http-equiv=\"Content-Type\" content=\"text/html; charset=windows-1251\">") + bytes("cff0e8e2e5f2") + "</body></html>".toByteArray(), text = "Привет"),
                Odd("no charset anywhere", (head("x") + h).toByteArray() + page("") + bytes("4772f6df65") + "</body></html>".toByteArray(), text = "Größe"),
            ),
        )
    }

    @Test
    fun brokenMail() = check(
        buildList {
            fun odd(name: String, raw: String, subject: String?, text: String?, files: List<String>? = emptyList()) = add(Odd(name, raw.toByteArray(), subject, text, files))
            odd("nothing but a body", "just text without any header\r\n", null, null)
            odd("no body", head("no body"), "no body", null)
            odd("no From, no Date", "Subject: bare\r\n\r\nhello\r\n", "bare", "hello")
            odd("bare 8-bit subject", head("Größe") + "\r\nhello\r\n", "Größe", "hello")
            odd("quotes and brackets", head("a \"quoted\" (subject) \\ {12} [x] <y> *") + "\r\nhello\r\n", "a \"quoted\" (subject) \\ {12} [x] <y> *", "hello")
            odd("encoded words back to back", head("=?utf-8?q?Gr=C3=B6?=\r\n =?utf-8?q?=C3=9Fe?= and =?utf-8?q?more?=") + "\r\nhello\r\n", "Größe and more", "hello")
            odd("a letter cut over two encoded words", head("=?utf-8?B?R3LD?= =?utf-8?B?tsOfZQ==?=") + "\r\nhello\r\n", "Größe", "hello")
            odd("a broken encoded word", head("=?utf-8?B?not base64!!?= tail") + "\r\nhello\r\n", null, "hello")
            odd("a multipart without an end", head("x") + "Content-Type: multipart/mixed; boundary=\"b\"\r\n\r\n--b\r\nContent-Type: text/plain\r\n\r\nstill here", "x", "still here")
            odd("a multipart without a boundary", head("x") + "Content-Type: multipart/mixed\r\n\r\n--b\r\nContent-Type: text/plain\r\n\r\nstill here\r\n--b--\r\n", "x", "still here")
            odd("a boundary that never comes", head("x") + "Content-Type: multipart/mixed; boundary=zzz\r\n\r\nonly this text\r\n", "x", "only this text")
            odd("an empty multipart", head("x") + "Content-Type: multipart/mixed; boundary=b\r\n\r\n--b--\r\n", "x", null)
            odd("a strange content type", head("x") + "Content-Type: ;;;=\r\n\r\nstill text\r\n", "x", "still text")
            odd("an unknown encoding", head("x") + "Content-Type: text/plain\r\nContent-Transfer-Encoding: x-rot13\r\n\r\nstill text\r\n", "x", "still text")
            odd("broken base64", head("x") + "Content-Type: text/plain\r\nContent-Transfer-Encoding: base64\r\n\r\naGVsbG8gd29ybGQ*\r\n==\r\n", "x", "hello")
            odd("broken quoted-printable", head("x") + "Content-Type: text/plain; charset=utf-8\r\nContent-Transfer-Encoding: quoted-printable\r\n\r\n100=% =ZZ caf=C3=A9 =\r\n", "x", "café")
            odd("lines ending in LF only", head("bare LF").replace("\r\n", "\n") + "\nfirst\nsecond\n", "bare LF", "second")
            odd("one very long line", head("x") + "Content-Type: text/plain\r\n\r\n" + "word ".repeat(40_000) + "END\r\n", "x", "END")
            odd("a huge header", head("x") + "X-Big: " + "abcdefghi\r\n ".repeat(20_000) + "\r\n\r\nafter the header\r\n", "x", "after the header")
            odd("two thousand recipients", head("x") + "Cc: " + (0 until 2000).joinToString("") { "Person $it <p$it@example.org>,\r\n " } + "last@example.org\r\n\r\nhello all\r\n", "x", "hello all")
            odd("a group address", head("x") + "Cc: Team: a@example.org, b@example.org;, undisclosed-recipients:;\r\n\r\nhello\r\n", "x", "hello")
            var deep = "Content-Type: text/plain\r\n\r\ndeep down\r\n"
            repeat(60) { deep = "Content-Type: multipart/mixed; boundary=\"m$it\"\r\n\r\n--m$it\r\n$deep\r\n--m$it--\r\n" }
            odd("sixty nested multiparts", head("x") + deep, "x", null, null)
        },
    )

    @Test
    fun namesOfAttachments() = check(
        listOf(
            "attachment; filename*=utf-8''Gr%C3%B6%C3%9Fe%20%E6%97%A5.pdf" to "Größe 日.pdf",
            "attachment; filename*0*=utf-8''Gr%C3%B6; filename*1*=%C3%9Fe; filename*2=.pdf" to "Größe.pdf",
            "attachment; filename=\"=?utf-8?B?R3LDtsOfZS5wZGY=?=\"" to "Größe.pdf",
            "attachment; filename=\"a \\\"b\\\" \\\\ c.pdf\"" to "a \"b\" \\ c.pdf",
            "attachment; filename=plain name.pdf" to "plain name.pdf",
        ).map { (disposition, name) ->
            Odd(disposition, (head("x") + "Content-Type: multipart/mixed; boundary=b\r\n\r\n--b\r\nContent-Type: text/plain\r\n\r\nsee the file\r\n--b\r\nContent-Type: application/pdf\r\nContent-Disposition: $disposition\r\n\r\ndata\r\n--b--\r\n").toByteArray(), "x", "see the file", listOf(name))
        },
    )

    private fun parts(sub: String, vararg parts: Pair<String, String>): String {
        val b = "$sub-${parts.size}"
        return "Content-Type: multipart/$sub; boundary=\"$b\"\r\n\r\n" +
            parts.joinToString("") { (h, body) -> "--$b\r\n$h" + (if (h.isEmpty()) "" else "\r\n\r\n") + body + "\r\n" } + "--$b--\r\n"
    }

    private val plain = "Content-Type: text/plain"
    private val html = "Content-Type: text/html"
    private val picture = "Content-Type: image/png; name=p.png\r\nContent-Disposition: inline; filename=p.png" to "xx"

    @Test
    fun textInSeveralPartsIsAllShown() {
        val twoVersions = parts("alternative", plain to "words", html to "<p>words</p>")
        check(
            listOf(
                Odd("text around a picture", (head("x") + parts("mixed", plain to "above", picture, plain to "below")).toByteArray(), text = "above\nbelow", files = listOf("p.png")),
                Odd("HTML around a picture", (head("x") + parts("mixed", html to "<p>above</p>", picture, html to "<p>below</p>")).toByteArray(), text = "<p>above</p><p>below</p>", files = listOf("p.png")),
                Odd("Apple Mail's way", (head("x") + parts("alternative", plain to "one two", "" to parts("mixed", html to "<p>one</p>", picture, html to "<p>two</p>"))).toByteArray(), text = "<p>one</p><p>two</p>", files = listOf("p.png")),
                Odd("a mailing list's footer", (head("x") + parts("mixed", "" to twoVersions, plain to "foot & <er>")).toByteArray(), text = "<p>words</p><pre>foot &amp; &lt;er&gt;</pre>", files = emptyList()),
            ),
        )
    }

    /** The two versions of one text are still one text, not two under each other. */
    @Test
    fun versionsOfOneTextAreShownOnce() {
        val b = open((head("x") + parts("alternative", plain to "words", html to "<p>words</p>", "Content-Type: text/calendar" to "BEGIN:VCALENDAR")).toByteArray())
        assertEquals("words", b.text?.trim())
        assertEquals("<p>words</p>", b.html.joinToString("").trim())
    }
}
