package com.vknxworks.mailctrl.data.lock

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.Security
import java.security.cert.Certificate
import java.util.Base64
import java.util.Collections
import java.util.Date
import java.util.concurrent.TimeUnit.SECONDS
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Turning the lock off, with folders that really can't be written to: never a lock that no PIN opens. */
class LockOffTest {
    private val dir = File.createTempFile("off", "").also { it.delete(); it.mkdirs() }
    private val prefsDir = File(dir, "shared_prefs").also { it.mkdirs() }
    private val copyDir = File(dir, "no_backup").also { it.mkdirs() }
    private val file = File(prefsDir, "$NAME.xml")
    private val copy = File(copyDir, "$NAME.copy")
    private val vaultKey = ByteArray(32) { 9 }

    @Before fun phone() {
        keys.clear()
        atAliases = {}
        atDelete = {}
        Security.addProvider(object : Provider("AndroidKeyStore", 1.0, "") { init { put("KeyStore.AndroidKeyStore", PhoneKeyStore::class.java.name) } })
        StartAgain.now = { false }
    }

    @After fun clean() {
        Security.removeProvider("AndroidKeyStore")
        for (d in listOf(prefsDir, copyDir)) d.setWritable(true)
        dir.deleteRecursively()
    }

    /** The phone's secure storage, for this test. */
    class PhoneKeyStore : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?): Key? = keys[alias]
        override fun engineDeleteEntry(alias: String) { atDelete(); keys.remove(alias) }
        override fun engineAliases(): java.util.Enumeration<String> { atAliases(); return names() }
        private fun names() = Collections.enumeration(keys.keys.toList())
        override fun engineContainsAlias(alias: String) = alias in keys
        override fun engineSize() = keys.size
        override fun engineIsKeyEntry(alias: String) = alias in keys
        override fun engineLoad(stream: InputStream?, password: CharArray?) { asked++ }
        override fun engineGetCreationDate(alias: String): Date? = null
        override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String): Certificate? = null
        override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<Certificate>?) = throw UnsupportedOperationException()
        override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<Certificate>?) = throw UnsupportedOperationException()
        override fun engineSetCertificateEntry(alias: String, cert: Certificate) = throw UnsupportedOperationException()
        override fun engineIsCertificateEntry(alias: String) = false
        override fun engineGetCertificateAlias(cert: Certificate): String? = null
        override fun engineStore(stream: OutputStream?, password: CharArray?) = throw UnsupportedOperationException()
    }

    /** As Android's: another file first, then in the old one's place. Here one line for each value. */
    private class FakePrefs(private val file: File) : SharedPreferences {
        private var now: Map<String, Any> = runCatching {
            Regex("<(string|int|long|boolean) name=\"([^\"]*)\" value=\"([^\"]*)\" />").findAll(file.readText()).associate { m ->
                m.groupValues[2] to when (m.groupValues[1]) {
                    "int" -> m.groupValues[3].toInt()
                    "long" -> m.groupValues[3].toLong()
                    "boolean" -> m.groupValues[3].toBoolean()
                    else -> m.groupValues[3]
                }
            }
        }.getOrDefault(emptyMap())

        override fun getAll(): Map<String, *> = now
        override fun edit() = object : SharedPreferences.Editor {
            private val next = now.toMutableMap()
            private fun put(k: String, v: Any?) = apply { if (v == null) next.remove(k) else next[k] = v }
            override fun putString(k: String, v: String?) = put(k, v)
            override fun putInt(k: String, v: Int) = put(k, v)
            override fun putLong(k: String, v: Long) = put(k, v)
            override fun putBoolean(k: String, v: Boolean) = put(k, v)
            override fun putFloat(k: String, v: Float) = put(k, v)
            override fun putStringSet(k: String, v: Set<String>?) = put(k, v)
            override fun remove(k: String) = put(k, null)
            override fun clear() = apply { next.clear() }
            override fun apply() { commit() }
            override fun commit(): Boolean {
                now = next.toMap()
                return runCatching {
                    val new = File(file.path + ".new")
                    new.writeText(now.entries.joinToString("\n", "<map>\n", "\n</map>\n") { (k, v) ->
                        val type = when (v) { is Int -> "int"; is Long -> "long"; is Boolean -> "boolean"; else -> "string" }
                        "<$type name=\"$k\" value=\"$v\" />"
                    })
                    check(new.renameTo(file))
                }.isSuccess
            }
        }
        override fun contains(k: String) = k in now
        override fun getString(k: String, d: String?) = now[k] as? String ?: d
        override fun getInt(k: String, d: Int) = now[k] as? Int ?: d
        override fun getLong(k: String, d: Long) = now[k] as? Long ?: d
        override fun getBoolean(k: String, d: Boolean) = now[k] as? Boolean ?: d
        override fun getFloat(k: String, d: Float) = now[k] as? Float ?: d
        override fun getStringSet(k: String, d: Set<String>?) = d
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    private inner class Phone : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = FakePrefs(file)
        override fun getDataDir(): File = dir
        override fun getNoBackupFilesDir(): File = copyDir
    }

    private val phone = Phone()
    private val saved get() = TwicePrefs.lock(phone, NAME, "pin_wrapped_key")

    /** The app starts: everything is read from the disk again. */
    private fun start(wait: Boolean = true): LockVault {
        TwicePrefs::class.java.getDeclaredField("open").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
        val vault = LockVault(phone, "test")
        if (wait) keysThreads().forEach { it.join(10_000) }
        return vault
    }

    private fun keysThreads() = Thread.getAllStackTraces().keys.filter { it.name == LockVault.KEYS_THREAD }

    private var made = 0
    private val hardware = object : HardwareKeys {
        override fun find(name: String): SecretKey? = keys[name]
        override fun make() = "test_lock_pepper_%012x".format(++made).also { keys[it] = SecretKeySpec(ByteArray(32) { i -> (i + 3).toByte() }, "HmacSHA256") }
        override fun isBusy(error: Throwable) = false
    }
    private val seal = PinSeal(hardware, rounds = 10, pause = {})

    private fun write(pin: String): Boolean = LockVault.writePin(saved, seal.seal(pin, vaultKey), pin.length, true) { Base64.getEncoder().encodeToString(it) }

    private fun opens(pin: String): Boolean {
        fun value(k: String) = saved.getString(k, null)?.let { Base64.getDecoder().decode(it) }
        val opened = seal.open(pin, saved.getString("pepper_name", null) ?: "none", value("pin_salt"), value("pin_wrapped_key")) {}
        if (opened is PinSeal.Opened.Ok) assertArrayEquals(vaultKey, opened.key)
        return opened is PinSeal.Opened.Ok
    }

    /** A lock with a PIN and a fingerprint, right after a start; with a key of the app's that isn't the lock's. */
    private fun lock(): LockVault {
        start()
        assertTrue(write(PIN))
        assertTrue(saved.edit().putString("bio_wrapped_key", "x").commit())
        keys["test_lock_biometric"] = SecretKeySpec(ByteArray(32), "AES")
        keys["test_data"] = SecretKeySpec(ByteArray(32), "AES")
        return start().also { assertTrue(it.enabled && it.biometricEnabled && opens(PIN)) }
    }

    private fun shut(vararg folders: File) = folders.forEach {
        it.setWritable(false)
        assertTrue("this test needs a folder that can't be written to", runCatching { File(it, "try").writeText("x") }.isFailure)
    }

    private fun onlyTheAppsOwn() = assertEquals(setOf("test_data"), keys.keys.toSet())

    @Test fun offLeavesNothingOfTheLock() {
        val vault = lock()
        vault.disable()
        assertFalse(vault.enabled)
        onlyTheAppsOwn()
        assertFalse(saved.contains("keys_left"))
        assertFalse(start().enabled)
        copy.delete()
        assertFalse(start().enabled)
    }

    @Test fun offThatCannotBeSavedChangesNothing() {
        for (folders in listOf(arrayOf(prefsDir, copyDir), arrayOf(copyDir))) {
            val vault = lock()
            val before = keys.toMap()
            shut(*folders)
            for (again in 1..2) {
                assertThrows(LockStillOnException::class.java) { vault.disable() }
                assertTrue(vault.enabled && vault.biometricEnabled)
                assertEquals(before, keys.toMap())
                assertTrue(opens(PIN))
            }
            assertTrue(start().enabled)
            assertTrue(opens(PIN))
            folders.forEach { it.setWritable(true) }
            // What was in the way is gone: the same lock goes off now.
            start().let { assertTrue(it.enabled); it.disable(); assertFalse(it.enabled) }
            onlyTheAppsOwn()
        }
    }

    @Test fun offThatOnlyTheCopyHasKeepsTheKeysUntilBothHaveIt() {
        lock().let { shut(prefsDir); it.disable(); assertFalse(it.enabled) }
        assertEquals(3, keys.size)
        assertFalse(start().enabled)
        assertEquals(3, keys.size)
        // The preferences still say "on". Without the copy that holds again, and its PIN opens it.
        val off = copy.readBytes()
        copy.delete()
        assertTrue(start().enabled)
        assertTrue(opens(PIN))
        copy.writeBytes(off)
        prefsDir.setWritable(true)
        assertFalse(start().enabled)
        onlyTheAppsOwn()
        copy.delete()
        assertFalse(start().enabled)
    }

    @Test fun cutOffAfterOffTheNextStartRemovesTheKeys() {
        lock()
        assertTrue(saved.edit().clear().putBoolean("keys_left", true).commit())
        assertEquals(3, keys.size)
        assertFalse(start().enabled)
        onlyTheAppsOwn()
        assertFalse(saved.contains("keys_left"))
    }

    @Test fun offCountsAlsoWhenTheKeysCannotGo() {
        val broken = { throw java.security.ProviderException("secure storage doesn't answer") }
        for (what in listOf<(() -> Unit) -> Unit>({ atAliases = it }, { atDelete = it }, { atAliases = it; atDelete = it })) {
            val vault = lock()
            what(broken)
            vault.disable()
            assertFalse(vault.enabled || vault.biometricEnabled)
            assertTrue(saved.contains("keys_left"))
            // Not at this start either: that is no reason to stop the app.
            assertFalse(start().enabled)
            assertTrue(saved.contains("keys_left"))
            what {}
            assertFalse(start().enabled)
            onlyTheAppsOwn()
            assertFalse(saved.contains("keys_left"))
        }
    }

    @Test fun aNewPinWhileTheOldKeysGoKeepsItsOwn() {
        lock()
        assertTrue(saved.edit().clear().putBoolean("keys_left", true).commit())
        val looking = java.util.concurrent.CountDownLatch(1)
        val goOn = java.util.concurrent.CountDownLatch(1)
        atAliases = { looking.countDown(); goOn.await(10, SECONDS) }
        val vault = start(wait = false)
        assertTrue("nobody removes the old keys", looking.await(10, SECONDS))
        // The old keys are being removed. The new PIN's key is made and saved in the same turn, as [PinKeeper.store] does it.
        val keeper = LockVault::class.java.getDeclaredField("pinKeeper").apply { isAccessible = true }.get(vault) as PinKeeper
        val pin = Thread { keeper.alone { assertTrue(write("135791")) } }.apply { start() }
        while (pin.state != Thread.State.BLOCKED) { assertTrue("the new PIN didn't wait for its turn", pin.isAlive); Thread.sleep(5) }
        atAliases = {}
        goOn.countDown()
        pin.join(10_000)
        keysThreads().forEach { it.join(10_000) }
        assertTrue(start().enabled)
        assertTrue(opens("135791"))
    }

    /** The new PIN was faster than the thread that removes the old keys. */
    @Test fun aNewPinBeforeTheOldKeysGoKeepsItsOwn() {
        val vault = lock()
        LockVault::class.java.getDeclaredMethod("forgetKeys").apply { isAccessible = true }.invoke(vault)
        assertTrue(vault.enabled && opens(PIN))
        assertTrue(start().enabled && opens(PIN))
    }

    @Test fun otherLocksKeepTheirKeys() {
        val vault = lock()
        // Another lock of the same app, with a name that begins like this one's.
        val others = listOf("test_lock_pepper_two_lock_pepper", "test_lock_pepper_two_lock_pepper_0123456789ab", "test_lock_pepper_two_lock_biometric", "test2_lock_pepper_0123456789ab", "test2_lock_biometric")
        for (name in others) keys[name] = SecretKeySpec(ByteArray(32), "HmacSHA256")
        vault.disable()
        assertEquals((others + "test_data").toSet(), keys.keys.toSet())
    }

    @Test fun anOrdinaryStartDoesNotAskForKeys() {
        lock()
        asked = 0
        start()
        assertEquals(0, asked)
        start().disable()
        asked = 0
        assertFalse(start().enabled)
        assertEquals(0, asked)
    }

    @Test fun aNewPinAfterThatKeepsItsKeys() {
        lock()
        assertTrue(saved.edit().clear().putBoolean("keys_left", true).commit())
        assertTrue(write("135791"))
        assertFalse(saved.contains("keys_left"))
        assertTrue(start().enabled)
        assertTrue(opens("135791"))
    }

    @Test fun anotherPinThatCannotBeSavedLeavesTheOldOne() {
        lock()
        shut(prefsDir, copyDir)
        assertFalse(write("135791"))
        assertTrue(opens(PIN))
        assertFalse(opens("135791"))
        assertTrue(start().enabled)
        assertTrue(opens(PIN))
    }

    @Test fun wrongTriesCountAlsoWhenTheyCannotBeSaved() {
        lock()
        assertNull(saved.getString("nothing", null))
        shut(prefsDir, copyDir)
        assertFalse(saved.edit().putInt("pin_failed", 4).commit())
        assertEquals(4, saved.getInt("pin_failed", 0))
    }

    private companion object {
        const val NAME = "app_lock_vault"
        const val PIN = "258036"
        @Volatile var asked = 0
        @Volatile var atAliases: () -> Unit = {}
        @Volatile var atDelete: () -> Unit = {}
        val keys: MutableMap<String, SecretKey> = java.util.concurrent.ConcurrentHashMap()
    }
}
