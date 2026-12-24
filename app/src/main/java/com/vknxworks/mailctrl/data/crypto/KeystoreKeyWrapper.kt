package com.vknxworks.mailctrl.data.crypto

import android.util.Base64

/**
 * [KeystoreWrapper], and the data keys of 0.14.6 and earlier, which were wrapped as a text with the same Keystore key as
 * the passwords ([KeystoreCrypto]):
 *
 *     "MAILCTRL-KEY1:" | what KeystoreCrypto made of the key (Base64 text)
 *
 * Those are only read; [DataKeyStore] replaces them.
 */
class KeystoreKeyWrapper(private val now: KeystoreWrapper = KeystoreWrapper("mailctrl_key")) : KeyWrapper by now {
    override fun isOld(wrapped: ByteArray): Boolean = String(wrapped, Charsets.US_ASCII).startsWith(PREFIX)

    override fun unwrap(wrapped: ByteArray): ByteArray =
        if (isOld(wrapped)) Base64.decode(KeystoreCrypto.decryptOrThrow(String(wrapped, Charsets.US_ASCII).removePrefix(PREFIX)), Base64.NO_WRAP)
        else now.unwrap(wrapped)

    private companion object {
        const val PREFIX = "MAILCTRL-KEY1:"
    }
}
