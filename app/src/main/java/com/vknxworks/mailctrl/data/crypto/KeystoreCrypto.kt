package com.vknxworks.mailctrl.data.crypto

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.vknxworks.mailctrl.data.lock.keystoreIsBusy
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts what MailCtrl keeps on the phone (passwords, drafts, keys) with a non-exportable AES key held in the Android Keystore.
 *
 * Every text says which key it was made with ("k2:<key>:..."); one without that is from before and belongs to
 * [OLD_ALIAS], maybe in the separate security chip, where keys can stop working after a phone update. Such a text is
 * written again with a newer key as long as it still opens. Reading never makes a key, and making one never replaces
 * another: what can't be read today may be readable again later.
 */
object KeystoreCrypto {
    private const val OLD_ALIAS = "mailctrl_data"
    private const val PROVIDER = "AndroidKeyStore"
    private const val TRANSFORM = "AES/GCM/NoPadding"
    private const val PREFIX = "k2:"

    @Volatile private var current: String? = null

    private fun store() = KeyStore.getInstance(PROVIDER).apply { load(null) }

    private fun find(alias: String): SecretKey? = store().getKey(alias, null) as? SecretKey

    private fun make(): String {
        val alias = OLD_ALIAS + "_" + ByteArray(6).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256)
                .build()
        )
        gen.generateKey()
        return alias
    }

    @Synchronized
    fun encrypt(plain: String): String {
        val known = current?.let(::listOf) ?: runCatching { store().aliases().toList().filter { it.startsWith(OLD_ALIAS + "_") } }.getOrDefault(emptyList())
        for (alias in known) runCatching { return encryptWith(alias, plain) }
        return encryptWith(make(), plain)
    }

    /** [encrypt] with a new key that nothing else uses. */
    @Synchronized
    fun encryptApart(plain: String): String {
        val before = current
        return encryptWith(make(), plain).also { if (before != null) current = before }
    }

    /** Removes the key of [encoded], a text just made with [encryptApart] that is not going to be used. */
    @Synchronized
    fun dropKeyOf(encoded: String) {
        if (isOld(encoded)) return
        val alias = OLD_ALIAS + "_" + encoded.removePrefix(PREFIX).substringBefore(':')
        if (alias != current) store().deleteEntry(alias)
    }

    /** Encrypts and opens it again before giving it back. */
    private fun encryptWith(alias: String, plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, checkNotNull(find(alias)))
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val text = PREFIX + alias.removePrefix(OLD_ALIAS + "_") + ":" + Base64.encodeToString(cipher.iv + ct, Base64.NO_WRAP)
        check(decrypt(text) == plain) { "read back something else" }
        current = alias
        return text
    }

    /** Made with the key of an earlier version. */
    fun isOld(encoded: String): Boolean = encoded.isNotEmpty() && !encoded.startsWith(PREFIX)

    fun decrypt(encoded: String): String? = runCatching { decryptOrThrow(encoded) }.getOrNull()

    fun decryptOrThrow(encoded: String): String = runCatching { open(encoded) }.recoverCatching {
        // The secure storage is sometimes busy for a moment.
        Thread.sleep(200)
        open(encoded)
    }.getOrThrow()

    /** The key it was made with can't be used, and that isn't because the secure storage is busy. Never proof that it stays so. */
    fun isLost(encoded: String): Boolean {
        val error = runCatching { decryptOrThrow(encoded) }.exceptionOrNull() ?: return false
        return !keystoreIsBusy(error)
    }

    /**
     * [encoded] made again with a newer key when it is from before and still opens, or null when there is nothing to
     * do. What can't be opened stays as it is.
     */
    fun renewed(encoded: String): String? {
        if (!isOld(encoded)) return null
        val plain = decrypt(encoded) ?: return null
        return runCatching { encrypt(plain) }.getOrNull()
    }

    private fun open(encoded: String): String {
        val alias = if (isOld(encoded)) OLD_ALIAS else OLD_ALIAS + "_" + encoded.removePrefix(PREFIX).substringBefore(':')
        val data = Base64.decode(encoded.substringAfterLast(':'), Base64.NO_WRAP)
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, checkNotNull(find(alias)) { "no key" }, GCMParameterSpec(128, data, 0, 12))
        return String(cipher.doFinal(data, 12, data.size - 12), Charsets.UTF_8)
    }
}
