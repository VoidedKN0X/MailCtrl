package com.vknxworks.mailctrl.data.lock

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** The keys in the phone's secure hardware that every PIN check needs, by name. */
interface HardwareKeys {
    /** The key, or null when the secure storage says there is none. Throws when it doesn't answer. */
    fun find(name: String): SecretKey?

    /** Makes a new key under a name that isn't in use yet, so it never replaces another one. */
    fun make(): String

    /** [error] says the secure storage is busy, so the key itself may be fine. */
    fun isBusy(error: Throwable): Boolean
}

/** Seals the vault key with a PIN and opens it again. Without anything of Android, so it can be tested on its own. */
class PinSeal(
    private val hardware: HardwareKeys,
    private val rounds: Int = 600_000,
    private val pause: (Long) -> Unit = Thread::sleep,
) {
    private val random = SecureRandom()

    /** What to save: the hardware key's [keyName], and [check] to recognize that same key later. */
    class Sealed(val keyName: String, val salt: ByteArray, val wrapped: ByteArray, val check: ByteArray)

    sealed interface Opened {
        class Ok(val key: ByteArray) : Opened
        data object WrongPin : Opened

        /** The hardware key couldn't be used: this says nothing about the PIN. */
        data object NotTried : Opened
    }

    /** How the hardware key is doing, found out without any PIN. */
    enum class Health {
        Good,

        /** The secure storage is busy; the key may be fine. */
        Busy,

        /** The key is still listed but can't be used. A later phone update may bring it back. */
        Unusable,

        /** There is no key, or another one than the PIN was set with. */
        Gone,
    }

    /**
     * Makes a new hardware key and seals [key] with it and [pin]. Everything is read back and opened again before this
     * returns, and nothing that was there before is touched: the caller switches over by saving the result.
     */
    fun seal(pin: String, key: ByteArray): Sealed {
        val name = hardware.make()
        val salt = ByteArray(16).also(random::nextBytes)
        val stretched = stretch(pin, salt)
        try {
            val wrapped = withKek(stretched, name) { aesEncrypt(it, key) }
            val back = withKek(stretched, name) { aesDecrypt(it, wrapped) }
            val same = back.contentEquals(key)
            back.fill(0)
            check(same) { "read back something else" }
            return Sealed(name, salt, wrapped, checkOf(name))
        } finally {
            stretched.fill(0)
        }
    }

    /** Checks [pin]. [count] runs right before the PIN is really tried, so not when the phone can't try it. */
    fun open(pin: String, name: String, salt: ByteArray?, wrapped: ByteArray?, count: () -> Unit): Opened {
        if (salt == null || wrapped == null || wrapped.size <= IV_LEN) return Opened.NotTried
        val stretched = stretch(pin, salt)
        return try {
            withKek(stretched, name) { kek ->
                count()
                try {
                    Opened.Ok(aesDecrypt(kek, wrapped))
                } catch (_: AEADBadTagException) {
                    Opened.WrongPin
                }
            }
        } catch (_: Exception) {
            // Never a new key here: it would refuse the right PIN for good.
            Opened.NotTried
        } finally {
            stretched.fill(0)
        }
    }

    /** Tries the hardware key by itself. [check] is what [seal] gave, or null for a PIN from before that was saved. */
    fun health(name: String, check: ByteArray?): Health = try {
        val now = checkOf(name)
        if (check == null || MessageDigest.isEqual(check, now)) Health.Good else Health.Gone
    } catch (_: NoKey) {
        Health.Gone
    } catch (e: Exception) {
        if (hardware.isBusy(e)) Health.Busy else Health.Unusable
    }

    /** Recognizes a hardware key. It says nothing about the PIN, and is of no use without the key itself. */
    fun checkOf(name: String): ByteArray = patiently { mac(name, CHECK_TEXT.toByteArray()) }

    private inline fun <T> withKek(stretched: ByteArray, name: String, block: (ByteArray) -> T): T {
        val kek = patiently { mac(name, stretched) }
        return try {
            block(kek)
        } finally {
            kek.fill(0)
        }
    }

    /** The secret part never leaves the hardware. The key is fetched again for every try. */
    private fun mac(name: String, data: ByteArray): ByteArray {
        val key = hardware.find(name) ?: throw NoKey()
        return Mac.getInstance("HmacSHA256").run { init(key); doFinal(data) }
    }

    /** The secure storage is sometimes busy for a moment: asks again before giving up. */
    private inline fun <T> patiently(block: () -> T): T {
        for (wait in RETRY_MS) {
            try {
                return block()
            } catch (_: Exception) {
                pause(wait)
            }
        }
        return block()
    }

    /** PBKDF2 makes every guess of the PIN slow. */
    private fun stretch(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, rounds, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private class NoKey : Exception()

    companion object {
        private const val AES_GCM = "AES/GCM/NoPadding"
        const val IV_LEN = 12
        private const val CHECK_TEXT = "Ctrl app lock: is this still the same key? (v1)"
        private val RETRY_MS = longArrayOf(150, 600)

        fun aesEncrypt(key: ByteArray, plain: ByteArray): ByteArray {
            val iv = ByteArray(IV_LEN).also(SecureRandom()::nextBytes)
            val c = Cipher.getInstance(AES_GCM)
            c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            return iv + c.doFinal(plain)
        }

        fun aesDecrypt(key: ByteArray, data: ByteArray): ByteArray {
            val c = Cipher.getInstance(AES_GCM)
            c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, data, 0, IV_LEN))
            return c.doFinal(data, IV_LEN, data.size - IV_LEN)
        }
    }
}

/** What is saved for the PIN, read in one go. [check] is missing for a PIN from before that was saved. */
class SavedPin(val keyName: String, val salt: ByteArray?, val wrapped: ByteArray?, val check: ByteArray?)

/**
 * The saved PIN with its hardware key. Replacing it and looking at it never happen at the same time: a check that saw
 * the new key's name next to what was saved for the old one would call a good key lost.
 */
class PinKeeper(
    private val seal: PinSeal,
    private val load: () -> SavedPin,
    /** Switches over to the new copy in one write, or throws. With newLock that write also ends all of the old lock. */
    private val save: (sealed: PinSeal.Sealed, length: Int, newLock: Boolean) -> Unit,
    /** Deletes the hardware keys that aren't used any more. */
    private val cleanUp: (keep: String) -> Unit,
) {
    @Synchronized
    fun <T> alone(block: () -> T): T = block()

    /**
     * What was saved before stays until the new copy has been opened again; the old hardware key goes last. [newLock]:
     * [key] is another vault key than before, so nothing that still opens the old one may stay behind.
     */
    fun store(pin: String, key: ByteArray, newLock: Boolean = false) = alone {
        val sealed = seal.seal(pin, key)
        save(sealed, pin.length, newLock)
        cleanUp(sealed.keyName)
    }

    /** Checks [pin] against one snapshot of what is saved. */
    fun open(pin: String, count: () -> Unit): PinSeal.Opened {
        val s = alone(load)
        return seal.open(pin, s.keyName, s.salt, s.wrapped, count)
    }

    /** Asks the hardware about the key. [then] still belongs to the check: nothing is replaced meanwhile. */
    fun <T> health(then: (PinSeal.Health) -> T): T = alone {
        val s = load()
        then(if (s.salt == null || s.wrapped == null) PinSeal.Health.Gone else seal.health(s.keyName, s.check))
    }
}

/**
 * The vault key in memory. Everyone who uses it gets a copy: locking overwrites the key itself, and something still
 * busy with it at that moment would otherwise go on with zeros (a PIN change then saved a key that opens nothing).
 */
class KeyInMemory {
    private var key: ByteArray? = null

    @get:Synchronized
    val isSet: Boolean get() = key != null

    @Synchronized
    fun set(value: ByteArray) {
        key?.fill(0)
        key = value.copyOf()
    }

    @Synchronized
    fun wipe() {
        key?.fill(0)
        key = null
    }

    @Synchronized
    private fun copy(): ByteArray? = key?.copyOf()

    /** Runs [block] with a copy of the key, or gives null while locked. */
    fun <T : Any> use(block: (ByteArray) -> T?): T? {
        val copy = copy() ?: return null
        return try {
            block(copy)
        } finally {
            copy.fill(0)
        }
    }
}
