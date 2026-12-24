package com.vknxworks.mailctrl.mail

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Base64

/**
 * The text of received mail from its bytes, also when the mail names its character set wrongly, under another name
 * or not at all. No Android code, so it's tested on the computer.
 */
object MailText {
    /** Names that Java doesn't know, or that mail programs use for something wider than what they say. */
    private val NAMES = mapOf(
        "iso-8859-8-i" to "iso-8859-8", "iso-8859-8-e" to "iso-8859-8",
        "macintosh" to "x-MacRoman", "mac" to "x-MacRoman", "x-mac-roman" to "x-MacRoman",
        "iso-8859-1" to "windows-1252", "iso8859-1" to "windows-1252", "latin1" to "windows-1252",
        "iso-8859-9" to "windows-1254", "gb2312" to "gb18030", "gbk" to "gb18030",
        "shift_jis" to "windows-31j", "shift-jis" to "windows-31j", "ks_c_5601-1987" to "x-windows-949", "euc-kr" to "x-windows-949",
        "tis-620" to "x-windows-874", "windows-874" to "x-windows-874",
    )
    private val UTF7_NAMES = setOf("utf-7", "utf7", "unicode-1-1-utf-7")

    /** The character set called [name]; null when it's unknown, or says nothing about bytes above 127. */
    fun charset(name: String?): Charset? {
        val n = name?.trim()?.trim('"', '\'')?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        if (n == "us-ascii" || n == "ascii" || n == "ansi_x3.4-1968") return null
        return listOfNotNull(NAMES[n], n).firstNotNullOfOrNull { runCatching { Charset.forName(it) }.getOrNull() }
    }

    private fun strictUtf8(b: ByteArray): String? = runCatching {
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString()
    }.getOrNull()

    private val META = Regex("""(?is)<meta[^>]*?charset\s*=\s*["']?\s*([\w.:-]+)""")

    /** [bytes] as text. [said] is the character set the mail names; [html]: the page may name its own. */
    fun decode(bytes: ByteArray, said: String?, html: Boolean = false): String {
        if (said?.trim()?.trim('"')?.lowercase() in UTF7_NAMES) return utf7(bytes)
        charset(said)?.let { return String(bytes, it) }
        strictUtf8(bytes)?.let { return it }
        val meta = if (html) META.find(String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1))?.groupValues?.get(1) else null
        return String(bytes, charset(meta)?.takeIf { it != Charsets.UTF_8 } ?: Charset.forName("windows-1252"))
    }

    /** The charset an inline signature is checked in: the exact bytes come back out of the text that [decode] made. */
    fun charsetOf(bytes: ByteArray, said: String?): Charset =
        charset(said) ?: if (strictUtf8(bytes) != null) Charsets.UTF_8 else Charset.forName("windows-1252")

    /** UTF-7 (RFC 2152): plain text with "+base64-" for the rest. */
    private fun utf7(b: ByteArray): String {
        val s = String(b, Charsets.ISO_8859_1)
        return Regex("\\+([A-Za-z0-9+/]*)-?").replace(s) { m ->
            val code = m.groupValues[1]
            if (code.isEmpty()) {
                "+"
            } else {
                val raw = lenientBase64(code)
                String(raw, 0, raw.size / 2 * 2, Charsets.UTF_16BE)
            }
        }
    }

    /** Base64 with everything skipped that isn't part of it. */
    fun lenientBase64(s: String): ByteArray {
        val clean = s.filter { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' || it == '+' || it == '/' }
        // One letter left over holds no whole byte.
        val n = if (clean.length % 4 == 1) clean.length - 1 else clean.length
        return Base64.getDecoder().decode(clean.substring(0, n))
    }

    private val WORD = Regex("=\\?([^?\\s*]+)(?:\\*[^?\\s]*)?\\?([bBqQ])\\?([^?]*)\\?=")

    /**
     * A header as it came (each char one byte) as text: folded lines joined, encoded words decoded, and bare bytes
     * above 127, which some programs send against the rules, read as well.
     */
    fun header(raw: String): String {
        val s = raw.replace(Regex("\\r?\\n(?=[ \\t])"), "").replace("\r", "").replace("\n", " ")
        val out = StringBuilder()
        var at = 0
        // Words next to each other in one character set are one text: a letter can be cut over two of them.
        val open = ByteArrayOutputStream()
        var openSet: String? = null
        fun close() {
            openSet?.let { out.append(decode(open.toByteArray(), it)) }
            open.reset()
            openSet = null
        }
        for (m in WORD.findAll(s)) {
            val between = s.substring(at, m.range.first)
            if (openSet == null || between.isNotBlank()) {
                close()
                out.append(bare(between))
            }
            val cs = m.groupValues[1].lowercase()
            if (openSet != null && openSet != cs) close()
            openSet = cs
            open.write(if (m.groupValues[2].equals("B", true)) lenientBase64(m.groupValues[3]) else quoted(m.groupValues[3]))
            at = m.range.last + 1
        }
        close()
        out.append(bare(s.substring(at)))
        return out.toString()
    }

    /** Text whose chars are really bytes, when it has any above 127 and isn't text already. */
    fun bare(s: String): String =
        if (s.any { it.code in 128..255 } && s.none { it.code > 255 }) decode(s.toByteArray(Charsets.ISO_8859_1), null) else s

    private fun quoted(s: String): ByteArray {
        val out = ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val hex = if (s[i] == '=' && i + 2 < s.length) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            when {
                hex != null -> { out.write(hex); i += 3 }
                s[i] == '_' -> { out.write(' '.code); i++ }
                else -> { out.write(s[i].code); i++ }
            }
        }
        return out.toByteArray()
    }
}

/**
 * How JavaMail reads mail that doesn't keep to the rules. It looks at these once, when its classes are first used,
 * and only in the system's properties (not in a session's).
 */
object MailOptions {
    init {
        mapOf(
            "mail.mime.decodefilename" to "true",
            "mail.mime.parameters.strict" to "false",
            "mail.mime.base64.ignoreerrors" to "true",
            "mail.mime.multipart.allowempty" to "true",
            "mail.mime.ignoreunknownencoding" to "true",
            "mail.mime.decodetext.strict" to "false",
        ).forEach { (k, v) -> System.setProperty(k, v) }
    }

    fun set() = Unit
}
