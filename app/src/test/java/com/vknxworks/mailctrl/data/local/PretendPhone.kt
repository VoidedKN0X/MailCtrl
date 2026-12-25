package com.vknxworks.mailctrl.data.local

import android.content.SharedPreferences
import com.vknxworks.mailctrl.data.crypto.TextCrypto
import com.vknxworks.mailctrl.data.lock.LockVault
import com.vknxworks.mailctrl.data.lock.TextVault
import com.vknxworks.mailctrl.data.lock.TwicePrefs
import java.io.File
import java.nio.file.Files

/** What the stores need of a phone, on the computer: preferences in real files, and a storage that can be full. */
class PretendPhone {
    val dir: File = Files.createTempDirectory("mailctrl-test").toFile()
    val prefsDir = File(dir, "shared_prefs").also { it.mkdirs() }
    val copyDir = File(dir, "no_backup").also { it.mkdirs() }
    fun file(name: String) = File(prefsDir, "$name.xml")
    fun copy(name: String) = File(copyDir, "$name.copy")

    /** Every call is a new start of MailCtrl: everything is read from the disk again. */
    fun open(name: String) = TwicePrefs(Prefs(file(name)), file(name), copy(name), null) { it.run() }

    fun damage(name: String) = listOf(file(name), copy(name)).forEach { it.writeText("<map>\n    <string name=\"half") }
    fun asides() = copyDir.list()!!.filter { "unreadable" in it || "replaced" in it }

    fun full(on: Boolean) = listOf(prefsDir, copyDir).forEach { it.setWritable(!on) }

    fun clean() {
        full(false)
        dir.deleteRecursively()
    }

    /** As Android's: read once, a damaged file gives nothing, and written to another file first. Only texts and what [TwicePrefs] adds. */
    private class Prefs(private val file: File) : SharedPreferences {
        private val line = Regex("<string name=\"([^\"]*)\">([^<]*)</string>|<long name=\"([^\"]*)\" value=\"([^\"]*)\" />")
        private fun out(s: String) = s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace("\n", "&#10;")
        private fun back(s: String) = s.replace("&#10;", "\n").replace("&lt;", "<").replace("&quot;", "\"").replace("&amp;", "&")

        private var now: Map<String, Any> = runCatching {
            val text = file.readText()
            check(text.trimEnd().endsWith("</map>"))
            line.findAll(text).associate { m -> if (m.groupValues[1] != "") back(m.groupValues[1]) to back(m.groupValues[2]) else m.groupValues[3] to m.groupValues[4].toLong() }
        }.getOrDefault(emptyMap())

        override fun getAll(): Map<String, *> = now
        override fun edit() = object : SharedPreferences.Editor {
            private val next = now.toMutableMap()
            private fun put(k: String, v: Any?) = apply { if (v == null) next.remove(k) else next[k] = v }
            override fun putString(k: String, v: String?) = put(k, v)
            override fun putInt(k: String, v: Int) = throw UnsupportedOperationException()
            override fun putLong(k: String, v: Long) = put(k, v)
            override fun putBoolean(k: String, v: Boolean) = throw UnsupportedOperationException()
            override fun putFloat(k: String, v: Float) = throw UnsupportedOperationException()
            override fun putStringSet(k: String, v: Set<String>?) = throw UnsupportedOperationException()
            override fun remove(k: String) = put(k, null)
            override fun clear() = apply { next.clear() }
            override fun apply() { commit() }
            override fun commit(): Boolean {
                now = next.toMap()
                return runCatching {
                    val new = File(file.path + ".new")
                    new.writeText(now.entries.joinToString("\n", "<map>\n", "\n</map>\n") { (k, v) ->
                        if (v is Long) "<long name=\"${out(k)}\" value=\"$v\" />" else "<string name=\"${out(k)}\">${out(v as String)}</string>"
                    })
                    check(new.renameTo(file))
                }.isSuccess
            }
        }
        override fun contains(k: String) = k in now
        override fun getString(k: String, d: String?) = now[k] as? String ?: d
        override fun getInt(k: String, d: Int) = d
        override fun getLong(k: String, d: Long) = now[k] as? Long ?: d
        override fun getBoolean(k: String, d: Boolean) = d
        override fun getFloat(k: String, d: Float) = d
        override fun getStringSet(k: String, d: Set<String>?) = d
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    /** The secure storage: "hw:" in front of what it closed. */
    class Crypto : TextCrypto {
        var busy = false
        var lost = false
        override fun encrypt(plain: String) = if (busy) throw IllegalStateException("busy") else "hw:$plain"
        override fun decrypt(encoded: String) = if (busy || lost) null else encoded.removePrefix("hw:")
        override fun isOld(encoded: String) = false
        override fun isLost(encoded: String) = lost
        override fun renewed(encoded: String): String? = null
    }

    /** The app lock: what is sealed with one [pin] only opens with that one. */
    class Vault(var pin: String? = null) : TextVault {
        override var isOpen = false
        override val enabled get() = pin != null
        private fun mark() = "$PREFIX$pin:"
        override fun seal(plain: String) = if (isOpen) mark() + plain else null
        override fun open(sealed: String) = if (isOpen && sealed.startsWith(mark())) sealed.removePrefix(mark()) else null
    }

    companion object {
        /** What [LockVault] puts in front of what it sealed. */
        val PREFIX: String = LockVault::class.java.getDeclaredField("SEALED_PREFIX").apply { isAccessible = true }.get(null) as String
    }
}
