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
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertTrue

/** A phone on the PC for a real [LockVault]: its files, its settings and its keys. Call [stop] at the end. */
class PretendPhone {
    private val dir = File.createTempFile("pass", "").also { it.delete(); it.mkdirs() }
    val prefs: SharedPreferences = InMemory()
    var now = 1_000L
    private val phone = object : ContextWrapper(null) {
        override fun getApplicationContext(): Context = this
        override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = prefs
        override fun getDataDir(): File = dir
        override fun getNoBackupFilesDir(): File = dir
    }

    init {
        keys.clear()
        cleared = 0
        atKey = {}
        Security.addProvider(object : Provider("AndroidKeyStore", 1.0, "") { init { put("KeyStore.AndroidKeyStore", Store::class.java.name) } })
        StartAgain.now = { false }
        TwicePrefs::class.java.getDeclaredField("open").apply { isAccessible = true }.let { (it.get(null) as MutableMap<*, *>).clear() }
    }

    fun stop() {
        Security.removeProvider("AndroidKeyStore")
        dir.deleteRecursively()
    }

    /** A lock with [PIN], as after a start: closed. */
    fun lock(): LockVault {
        keys[KEY] = SecretKeySpec(ByteArray(32) { 3 }, "HmacSHA256")
        val hardware = object : HardwareKeys {
            override fun find(name: String): SecretKey? { atKey(); return keys[name] }
            override fun make() = KEY
            override fun isBusy(error: Throwable) = false
        }
        val seal = PinSeal(hardware, rounds = 10, pause = {})
        val sealed = seal.seal(PIN, ByteArray(32) { 9 })
        val saved = TwicePrefs.lock(phone, "app_lock_vault", "pin_wrapped_key")
        assertTrue(LockVault.writePin(saved, sealed, PIN.length, true) { Base64.getEncoder().encodeToString(it) })
        val vault = LockVault(phone, "test").also { it.clock = { now } }
        // With fewer rounds, and without Android's Base64, which a PC doesn't have.
        val keeper = PinKeeper(seal, { SavedPin(KEY, sealed.salt, sealed.wrapped, sealed.check) }, { _, _, _ -> }, {})
        LockVault::class.java.getDeclaredField("pinKeeper").apply { isAccessible = true }.set(vault, keeper)
        assertTrue(vault.enabled && !vault.isOpen)
        return vault
    }

    /** Whether [vault] goes on to make a fingerprint key: it clears the old one away first. The key itself can't be made on a PC. */
    fun makesFingerprintKey(vault: LockVault): Boolean {
        val before = cleared
        vault.biometricEnrolCipher()
        return cleared > before
    }

    class Store : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?): Key? = keys[alias]
        override fun engineDeleteEntry(alias: String) { if (alias == "test_lock_biometric") cleared++; keys.remove(alias) }
        override fun engineAliases(): java.util.Enumeration<String> = Collections.enumeration(keys.keys.toList())
        override fun engineContainsAlias(alias: String) = alias in keys
        override fun engineSize() = keys.size
        override fun engineIsKeyEntry(alias: String) = alias in keys
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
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

    private class InMemory : SharedPreferences {
        private val all = java.util.concurrent.ConcurrentHashMap<String, Any>()
        override fun getAll(): Map<String, *> = all.toMap()
        override fun edit() = object : SharedPreferences.Editor {
            private val steps = ArrayList<() -> Unit>()
            private fun put(k: String, v: Any?) = apply { steps += { if (v == null) all.remove(k) else all[k] = v } }
            override fun putString(k: String, v: String?) = put(k, v)
            override fun putInt(k: String, v: Int) = put(k, v)
            override fun putLong(k: String, v: Long) = put(k, v)
            override fun putBoolean(k: String, v: Boolean) = put(k, v)
            override fun putFloat(k: String, v: Float) = put(k, v)
            override fun putStringSet(k: String, v: Set<String>?) = put(k, v)
            override fun remove(k: String) = put(k, null)
            override fun clear() = apply { steps.add(0) { all.clear() } }
            override fun apply() { commit() }
            override fun commit(): Boolean { steps.forEach { it() }; return true }
        }
        override fun contains(k: String) = all.containsKey(k)
        override fun getString(k: String, d: String?) = all[k] as? String ?: d
        override fun getInt(k: String, d: Int) = all[k] as? Int ?: d
        override fun getLong(k: String, d: Long) = all[k] as? Long ?: d
        override fun getBoolean(k: String, d: Boolean) = all[k] as? Boolean ?: d
        override fun getFloat(k: String, d: Float) = all[k] as? Float ?: d
        override fun getStringSet(k: String, d: Set<String>?) = d
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    companion object {
        const val PIN = "258036"
        private const val KEY = "test_lock_pepper_0123456789ab"
        private val keys: MutableMap<String, SecretKey> = java.util.concurrent.ConcurrentHashMap()
        @Volatile private var cleared = 0
        @Volatile var atKey: () -> Unit = {}
    }
}
