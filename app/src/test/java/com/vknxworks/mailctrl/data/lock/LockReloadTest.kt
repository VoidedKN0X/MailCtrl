package com.vknxworks.mailctrl.data.lock

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The lock's record can't be read when the app starts, and can be when the lock screen looks again. */
class LockReloadTest {
    private val dir = File.createTempFile("reload", "").also { it.delete(); it.mkdirs() }
    private val file = File(dir, "shared_prefs/$NAME.xml").also { it.parentFile!!.mkdirs() }
    private val copy = File(dir, "no_backup/$NAME.copy").also { it.parentFile!!.mkdirs() }
    private var startedAgain = 0

    init { StartAgain.now = { startedAgain++; false } }

    @After fun clean() { dir.deleteRecursively() }

    /** What Android gives for a file that it can't read, and it goes on giving that. */
    private object Empty : SharedPreferences {
        override fun getAll(): Map<String, *> = emptyMap<String, Any>()
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            override fun putString(k: String, v: String?) = this
            override fun putInt(k: String, v: Int) = this
            override fun putLong(k: String, v: Long) = this
            override fun putBoolean(k: String, v: Boolean) = this
            override fun putFloat(k: String, v: Float) = this
            override fun putStringSet(k: String, v: Set<String>?) = this
            override fun remove(k: String) = this
            override fun clear() = this
            override fun apply() = Unit
            override fun commit() = true
        }
        override fun contains(k: String) = false
        override fun getString(k: String, d: String?) = d
        override fun getInt(k: String, d: Int) = d
        override fun getLong(k: String, d: Long) = d
        override fun getBoolean(k: String, d: Boolean) = d
        override fun getFloat(k: String, d: Float) = d
        override fun getStringSet(k: String, d: Set<String>?) = d
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    private inner class Phone : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = Empty
        override fun getDataDir(): File = dir
        override fun getNoBackupFilesDir(): File = File(dir, "no_backup")
    }

    /** The app starts with both files unreadable; then the copy says [write], and the lock screen asks for the key. */
    private fun afterABadStart(write: SharedPreferences.Editor.() -> Unit): LockVault {
        file.writeText(""); copy.delete()
        TwicePrefs(Empty, File(dir, "other.xml"), copy, "pin_wrapped_key") {}.edit().apply(write).commit()
        val good = copy.readBytes()
        file.writeText("zz"); copy.writeText("zz")
        // One for the whole process: forgotten here, as when the app starts.
        TwicePrefs::class.java.getDeclaredField("open").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
        val vault = LockVault(Phone(), "test")
        assertTrue(vault.enabled)
        copy.writeBytes(good)
        // What comes after reading again needs the phone's keys.
        runCatching { vault.checkPinKey() }
        return vault
    }

    @Test fun aLockThatWasOffOpensAsAtAStart() {
        val vault = afterABadStart { clear() }
        assertEquals(1, startedAgain)
        assertFalse(vault.enabled)
        assertEquals(LockVault.PinKey.Good, vault.checkPinKey())
    }

    @Test fun aLockThatIsOnStaysWithoutStartingAgain() {
        val vault = afterABadStart { putString("pin_wrapped_key", "x").putString("bio_wrapped_key", "y") }
        assertEquals(0, startedAgain)
        assertTrue(vault.enabled)
        assertTrue(vault.biometricEnabled)
    }

    @Test fun aResetThatWasCutOffIsFinishedAsAtAStart() {
        val vault = afterABadStart { putString("pin_wrapped_key", "x").putString("reset", "erase") }
        assertEquals(1, startedAgain)
        assertEquals("erase", vault.unfinishedReset)
        assertTrue(vault.enabled)
    }

    @Test fun neverInCircles() {
        val mark = File(dir, "no_backup/mark")
        assertTrue(StartAgain.may(mark, 1_000_000, false))
        assertFalse(StartAgain.may(mark, 1_030_000, false))
        assertTrue(StartAgain.may(mark, 1_070_000, false))
        // The clock was set back.
        assertTrue(StartAgain.may(mark, 5, false))
        mark.writeText("zz")
        assertTrue(StartAgain.may(mark, 6, false))
    }

    @Test fun notWhileSomethingIsRunning() {
        val mark = File(dir, "no_backup/mark")
        assertFalse(StartAgain.may(mark, 1_000_000, true))
        // And that doesn't count as a time it was done.
        assertFalse(mark.exists())
        assertTrue(StartAgain.may(mark, 1_000_001, false))
    }

    private companion object { const val NAME = "app_lock_vault" }
}
