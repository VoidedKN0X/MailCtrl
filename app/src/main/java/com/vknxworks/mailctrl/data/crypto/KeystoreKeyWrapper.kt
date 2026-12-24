package com.vknxworks.mailctrl.data.crypto

import android.util.Base64
import com.vknxworks.mailctrl.data.lock.keystoreIsBusy

/**
 * Wraps the data key with keys in the Android Keystore ([KeystoreCrypto]: AES-256-GCM, not exportable, no fingerprint
 * or PIN needed). Every wrap has a key of its own:
 *
 *     "MAILCTRL-KEY1:" | what KeystoreCrypto made of the key (Base64 text)
 *
 * The data key itself stays a separate, random key; passwords and drafts are not touched by this.
 */
class KeystoreKeyWrapper : KeyWrapper {
    override fun wrap(plain: ByteArray): ByteArray =
        (PREFIX + KeystoreCrypto.encryptApart(Base64.encodeToString(plain, Base64.NO_WRAP))).toByteArray(Charsets.US_ASCII)

    override fun unwrap(wrapped: ByteArray): ByteArray = Base64.decode(KeystoreCrypto.decryptOrThrow(inner(wrapped)), Base64.NO_WRAP)

    override fun isOld(wrapped: ByteArray): Boolean = KeystoreCrypto.isOld(inner(wrapped))

    override fun isBusy(error: Throwable): Boolean = keystoreIsBusy(error)

    override fun drop(wrapped: ByteArray) = KeystoreCrypto.dropKeyOf(inner(wrapped))

    private fun inner(wrapped: ByteArray): String {
        val text = String(wrapped, Charsets.US_ASCII)
        check(text.startsWith(PREFIX)) { "not a key file" }
        return text.substring(PREFIX.length)
    }

    private companion object {
        const val PREFIX = "MAILCTRL-KEY1:"
    }
}
