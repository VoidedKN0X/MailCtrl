package com.vknxworks.mailctrl.data.lock

import android.app.KeyguardManager
import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** What [OwnerKey] needs from the phone's key storage; the tests put a pretend phone in its place. */
interface OwnerKeystore {
    /** The phone has a PIN, pattern or password. */
    fun hasScreenLock(): Boolean
    /** Makes (or replaces) the key. Throws when the phone has no screen lock. */
    fun create(alias: String)
    /** A cipher that only works after the screen lock was entered, or null when there is no such key. */
    fun cipher(alias: String): Cipher?
    fun delete(alias: String)
}

/**
 * Links the app lock to the screen lock the phone had when the PIN was set up, for "Forgot PIN?".
 *
 * Just asking for the phone's screen lock isn't proof: whoever holds a phone without one can set their own and
 * then pass that question. This key is made while the PIN is known (when the lock is set up, or at the next
 * unlock with the PIN), needs the phone's PIN, pattern or password for every use, and is thrown away by Android
 * as soon as the screen lock is removed. Changing the screen lock keeps it, because that takes the old one.
 * It never leaves the phone, so a copy of the app's files on another phone has no such key either.
 *
 * It encrypts nothing you need: being able to use it is the proof.
 */
class OwnerKey(private val alias: String, private val keystore: OwnerKeystore) {
    /** The PIN was just entered or chosen: keeps a working key, makes one when there is none. Never throws. */
    fun link() {
        try {
            val usable = try {
                keystore.cipher(alias) != null
            } catch (e: KeyPermanentlyInvalidatedException) {
                false
            } catch (e: UnrecoverableKeyException) {
                false
            }
            if (usable) return
            keystore.delete(alias)
            if (keystore.hasScreenLock()) keystore.create(alias)
        } catch (e: Exception) {
            // No key now: "Forgot PIN?" then only offers to erase, and the next PIN tries again.
        }
    }

    /** A cipher for the screen lock prompt, or null when the screen lock can't prove anything here. */
    fun cipher(): Cipher? = try {
        keystore.cipher(alias)
    } catch (e: Exception) {
        null
    }

    fun forget() {
        runCatching { keystore.delete(alias) }
    }

    companion object {
        /** Whether the prompt really unlocked [cipher]. A "success" without the screen lock can't do this. */
        fun proves(cipher: Cipher?): Boolean = cipher != null && try {
            cipher.doFinal(ByteArray(16)).isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }
}

/** The phone's own key storage. */
class PhoneOwnerKeystore(private val context: Context) : OwnerKeystore {
    override fun hasScreenLock(): Boolean = context.getSystemService(KeyguardManager::class.java)?.isDeviceSecure == true

    override fun create(alias: String) {
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(true)
                // 0 = the phone's PIN, pattern or password for every single use; a fingerprint isn't enough.
                .setUserAuthenticationParameters(0, KeyProperties.AUTH_DEVICE_CREDENTIAL)
                .build()
        )
        gen.generateKey()
    }

    override fun cipher(alias: String): Cipher? {
        val key = store().getKey(alias, null) as? SecretKey ?: return null
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
    }

    override fun delete(alias: String) = store().deleteEntry(alias)

    private fun store() = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
    }
}
