package com.vknxworks.mailctrl.data.lock

import com.vknxworks.mailctrl.data.lock.PinSeal.Health
import com.vknxworks.mailctrl.data.lock.PinSeal.Opened
import java.security.KeyStoreException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.thread
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PinSealTest {
    /** Stands in for the phone's secure storage: it can fail a number of times, and lose keys. */
    private class FakeHardware : HardwareKeys {
        val keys = mutableMapOf<String, SecretKey>()
        var failures = 0
        var busy = false
        var made = 0

        override fun find(name: String): SecretKey? {
            if (failures > 0) {
                failures--
                throw KeyStoreException("can't")
            }
            return keys[name]
        }

        override fun make(): String {
            val n = ++made
            keys["key$n"] = SecretKeySpec(ByteArray(32) { (it + n).toByte() }, "HmacSHA256")
            return "key$n"
        }

        override fun isBusy(error: Throwable) = busy
    }

    /** Is listed and handed over, but every use fails: what a phone update can leave behind. */
    private object Unusable : SecretKey {
        override fun getAlgorithm() = "HmacSHA256"
        override fun getFormat(): String? = null
        override fun getEncoded(): ByteArray? = null
        private fun readResolve(): Any = Unusable
    }

    private val hardware = FakeHardware()
    private val seal = PinSeal(hardware, rounds = 10, pause = {})
    private val vaultKey = ByteArray(32) { it.toByte() }
    private var counted = 0

    private fun open(pin: String, s: PinSeal.Sealed) = seal.open(pin, s.keyName, s.salt, s.wrapped) { counted++ }

    @Test
    fun theRightPinOpensAndAWrongOneIsCounted() {
        val s = seal.seal("258036", vaultKey)
        assertArrayEquals(vaultKey, (open("258036", s) as Opened.Ok).key)
        assertEquals(1, counted)
        assertEquals(Opened.WrongPin, open("258037", s))
        assertEquals(2, counted)
    }

    @Test
    fun storageThatFailsOnceIsAskedAgain() {
        val s = seal.seal("258036", vaultKey)
        hardware.failures = 1
        assertTrue(open("258036", s) is Opened.Ok)
        assertEquals(1, counted)
        hardware.failures = 1
        assertEquals(Health.Good, seal.health(s.keyName, s.check))
    }

    @Test
    fun storageThatKeepsFailingIsNotAWrongPin() {
        val s = seal.seal("258036", vaultKey)
        hardware.failures = 100
        assertEquals(Opened.NotTried, open("258036", s))
        assertEquals(Health.Unusable, seal.health(s.keyName, s.check))
        hardware.busy = true
        assertEquals(Health.Busy, seal.health(s.keyName, s.check))
        assertEquals(0, counted)
        hardware.failures = 0
        assertTrue(open("258036", s) is Opened.Ok)
    }

    @Test
    fun aKeyThatCanNotBeUsedAnyMoreIsNotAWrongPin() {
        val s = seal.seal("258036", vaultKey)
        val good = hardware.keys.getValue(s.keyName)
        hardware.keys[s.keyName] = Unusable
        assertEquals(Opened.NotTried, open("258036", s))
        assertEquals(Health.Unusable, seal.health(s.keyName, s.check))
        assertEquals(Health.Unusable, seal.health(s.keyName, null))
        assertEquals(0, counted)
        assertEquals(1, hardware.made)
        // A later phone update brings it back.
        hardware.keys[s.keyName] = good
        assertTrue(open("258036", s) is Opened.Ok)
    }

    @Test
    fun aLostKeyIsSaidAndNeverReplacedWhileUnlocking() {
        val s = seal.seal("258036", vaultKey)
        val lost = hardware.keys.remove(s.keyName)!!
        assertEquals(Opened.NotTried, open("258036", s))
        assertEquals(Health.Gone, seal.health(s.keyName, s.check))
        assertEquals(0, counted)
        assertEquals(1, hardware.made)
        hardware.keys[s.keyName] = lost
        assertTrue(open("258036", s) is Opened.Ok)
    }

    @Test
    fun anotherKeyUnderTheSameNameIsNoticed() {
        val s = seal.seal("258036", vaultKey)
        hardware.keys[s.keyName] = SecretKeySpec(ByteArray(32) { 99 }, "HmacSHA256")
        assertEquals(Health.Gone, seal.health(s.keyName, s.check))
        // A PIN from before the check was saved: nothing to compare with.
        assertEquals(Health.Good, seal.health(s.keyName, null))
    }

    @Test
    fun wrongPinsNeverMakeTheKeyLookLost() {
        val s = seal.seal("258036", vaultKey)
        repeat(50) { assertEquals(Opened.WrongPin, open("111222", s)) }
        assertEquals(Health.Good, seal.health(s.keyName, s.check))
    }

    @Test
    fun nothingSavedToCheckAgainstIsNotAWrongPin() {
        val s = seal.seal("258036", vaultKey)
        assertEquals(Opened.NotTried, seal.open("258036", s.keyName, null, s.wrapped) { counted++ })
        assertEquals(Opened.NotTried, seal.open("258036", s.keyName, s.salt, null) { counted++ })
        assertEquals(0, counted)
    }

    @Test
    fun aNewPinLeavesTheOldOneWorkingUntilItIsSaved() {
        val first = seal.seal("258036", vaultKey)
        val second = seal.seal("314159", vaultKey)
        assertNotEquals(first.keyName, second.keyName)
        assertTrue(open("258036", first) is Opened.Ok)
        assertTrue(open("314159", second) is Opened.Ok)
    }

    @Test
    fun aNewKeyThatDoesNotWorkIsNotHandedOut() {
        val first = seal.seal("258036", vaultKey)
        hardware.failures = 100
        assertThrows(KeyStoreException::class.java) { seal.seal("314159", vaultKey) }
        hardware.failures = 0
        assertTrue(open("258036", first) is Opened.Ok)
    }

    @Test
    fun onlyPassingErrorsCountAsBusy() {
        fun message(code: Int) = "Failed (internal Keystore code: $code message: something)"
        for (code in listOf(-28, -31, -48, -49, -85)) assertTrue(isBusyCode(message(code)))
        for (code in listOf(-33, -62, -68, -1000, 4, 7, 17)) assertFalse(isBusyCode(message(code)))
        assertFalse(isBusyCode("no number"))
        assertFalse(isBusyCode(null))
    }

    @Test
    fun aCheckDuringAMoveToANewKeyNeverMixesOldAndNew() {
        // Saved in separate fields with a pause in between, so a check that isn't kept out would read both.
        var name = ""
        var salt: ByteArray? = null
        var wrapped: ByteArray? = null
        var check: ByteArray? = null
        val keeper = PinKeeper(
            seal,
            load = {
                val n = name
                Thread.sleep(1)
                SavedPin(n, salt, wrapped, check)
            },
            save = { s, _, _ ->
                name = s.keyName
                Thread.sleep(2)
                salt = s.salt
                wrapped = s.wrapped
                check = s.check
            },
            cleanUp = { keep -> hardware.keys.keys.retainAll(setOf(keep)) },
        )
        keeper.store("258036", vaultKey)
        val seen = java.util.concurrent.ConcurrentLinkedQueue<Health>()
        val moves = thread { repeat(40) { keeper.store("258036", vaultKey) } }
        val checks = List(3) { thread { while (moves.isAlive) keeper.health(seen::add) } }
        moves.join()
        checks.forEach(Thread::join)
        assertEquals(setOf(Health.Good), seen.toSet())
        assertTrue(keeper.open("258036") { counted++ } is Opened.Ok)
    }

    @Test
    fun lockingDuringAPinChangeDoesNotSaveZeros() {
        val memory = KeyInMemory().apply { set(vaultKey) }
        val started = CountDownLatch(1)
        val locked = CountDownLatch(1)
        var s: PinSeal.Sealed? = null
        val change = thread {
            memory.use {
                started.countDown()
                locked.await(5, TimeUnit.SECONDS)
                s = seal.seal("314159", it)
            }
        }
        started.await(5, TimeUnit.SECONDS)
        memory.wipe()
        locked.countDown()
        change.join()
        assertNull(memory.use { it })
        assertArrayEquals(vaultKey, (open("314159", s!!) as Opened.Ok).key)
    }

    /** SharedPreferences in memory that counts its writes. */
    private class FakePrefs(val map: MutableMap<String, Any?>) : android.content.SharedPreferences {
        var writes = 0
        override fun getAll() = map
        override fun getString(k: String, d: String?) = map[k] as String? ?: d
        override fun getStringSet(k: String, d: MutableSet<String>?) = d
        override fun getInt(k: String, d: Int) = map[k] as Int? ?: d
        override fun getLong(k: String, d: Long) = map[k] as Long? ?: d
        override fun getFloat(k: String, d: Float) = d
        override fun getBoolean(k: String, d: Boolean) = d
        override fun contains(k: String) = k in map
        override fun registerOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: android.content.SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun edit() = object : android.content.SharedPreferences.Editor {
            val next = map.toMutableMap()
            private fun put(k: String, v: Any?) = apply { next[k] = v }
            override fun putString(k: String, v: String?) = put(k, v)
            override fun putStringSet(k: String, v: MutableSet<String>?) = put(k, v)
            override fun putInt(k: String, v: Int) = put(k, v)
            override fun putLong(k: String, v: Long) = put(k, v)
            override fun putFloat(k: String, v: Float) = put(k, v)
            override fun putBoolean(k: String, v: Boolean) = put(k, v)
            override fun remove(k: String) = apply { next.remove(k) }
            override fun clear() = apply { next.clear() }
            override fun commit(): Boolean {
                writes++
                map.clear()
                map.putAll(next)
                return true
            }
            override fun apply() { commit() }
        }
    }

    private class Killed : RuntimeException()

    /** Ended right after the first write: nothing that opened the old lock is left, and the new PIN opens the new key. */
    @Test
    fun aNewLockOverAnOldOneIsOneWrite() {
        fun text(b: ByteArray) = java.util.Base64.getEncoder().encodeToString(b)
        val old = mapOf("bio_wrapped_key" to "old", "pin_failed" to 7, "lockout_remaining" to 600_000L, "lockout_base_elapsed" to 5L, "lockout_boot" to 3, "other" to "stays")
        for (newLock in listOf(true, false)) {
            val prefs = FakePrefs(old.toMutableMap())
            var saved: PinSeal.Sealed? = null
            val keeper = PinKeeper(
                seal,
                load = { error("not asked") },
                save = { s, n, fresh -> saved = s; check(LockVault.writePin(prefs, s, n, fresh, ::text)) },
                cleanUp = { throw Killed() },
            )
            assertThrows(Killed::class.java) { keeper.store("258036", vaultKey, newLock) }
            assertEquals(1, prefs.writes)
            assertEquals(if (newLock) mapOf("other" to "stays") else old, prefs.map.filterKeys { it in old })
            assertEquals(text(saved!!.wrapped), prefs.map["pin_wrapped_key"])
            assertArrayEquals(vaultKey, (open("258036", saved!!) as Opened.Ok).key)
        }
    }
}
