package com.vknxworks.mailctrl.data.pgp

import android.os.SystemClock
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.data.accounts.Account
import com.vknxworks.mailctrl.data.drafts.Draft
import com.vknxworks.mailctrl.data.settings.SettingsRepository
import com.vknxworks.mailctrl.mail.MailClient
import com.vknxworks.mailctrl.mail.MailException
import com.vknxworks.mailctrl.mail.MessageBody
import com.vknxworks.mailctrl.pgp.Armor
import com.vknxworks.mailctrl.pgp.Autocrypt
import com.vknxworks.mailctrl.pgp.KeyInfo
import com.vknxworks.mailctrl.pgp.KeyType
import com.vknxworks.mailctrl.pgp.PgpEngine
import com.vknxworks.mailctrl.pgp.PgpFailure
import com.vknxworks.mailctrl.pgp.PgpOutgoing
import com.vknxworks.mailctrl.pgp.UnlockedKey
import com.vknxworks.mailctrl.pgp.Wkd
import com.vknxworks.mailctrl.str
import com.vknxworks.mailctrl.data.smime.SmimeService
import com.vknxworks.mailctrl.data.smime.friendly
import com.vknxworks.mailctrl.smime.SmimeFailure
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.bouncycastle.openpgp.PGPKeyRing
import org.bouncycastle.openpgp.PGPPublicKeyRing
import java.util.concurrent.ConcurrentHashMap

/** A public key found in a message (Autocrypt) or elsewhere, offered for import. */
class KeyOffer(val info: KeyInfo, val ring: PGPPublicKeyRing, /** You already have a different key for this address. */ val replaces: Boolean)

/** A failed OpenPGP step, said for people. */
fun PgpFailure.friendly(): String = str(
    when (kind) {
        PgpFailure.Kind.NOT_PGP -> R.string.pgp_error_not_pgp
        PgpFailure.Kind.NO_SECRET_KEY -> R.string.pgp_error_no_secret_key
        PgpFailure.Kind.BROKEN -> R.string.pgp_error_broken
        PgpFailure.Kind.NOT_PROTECTED -> R.string.pgp_error_not_protected
        PgpFailure.Kind.TOO_BIG -> R.string.pgp_error_too_big
        PgpFailure.Kind.NO_ENCRYPTION_KEY -> R.string.pgp_error_no_encryption_key
        PgpFailure.Kind.NO_SIGNING_KEY -> R.string.pgp_error_no_signing_key
    },
)

/**
 * OpenPGP for the app: reading encrypted and signed mail, making what's sent, and remembering key passphrases for
 * as long as Settings says (in memory only, and never after MailCtrl locks).
 */
class PgpService(
    private val keys: PgpKeyStore,
    private val settings: SettingsRepository,
    private val mail: () -> MailClient,
    private val smime: () -> SmimeService,
) {
    private class Remembered(val key: UnlockedKey, val until: Long)

    private val unlocked = ConcurrentHashMap<String, Remembered>()

    // ------------------------------------------------------------------ passphrases

    /** The key, open, when its passphrase is remembered (or it has none). */
    fun unlockedKey(fingerprint: String): UnlockedKey? {
        unlocked[fingerprint]?.let { r ->
            if (SystemClock.elapsedRealtime() < r.until) return r.key
            unlocked.remove(fingerprint, r)
        }
        val ring = keys.get(fingerprint)?.secret ?: return null
        if (PgpEngine.needsPassphrase(ring)) return null
        return runCatching { PgpEngine.unlock(ring, CharArray(0)) }.getOrNull()
    }

    /** Whether the key can be used without asking for its passphrase now. */
    fun isOpen(fingerprint: String): Boolean = unlockedKey(fingerprint) != null

    /**
     * Opens the key with [passphrase] and remembers it for as long as Settings says. The passphrase itself is
     * wiped once used. Throws [WrongPassphraseException].
     */
    suspend fun unlock(fingerprint: String, passphrase: CharArray): UnlockedKey = withContext(Dispatchers.Default) {
        keys.load()
        val ring = keys.get(fingerprint)?.secret ?: throw PgpFailure(PgpFailure.Kind.NO_SECRET_KEY)
        try {
            val key = PgpEngine.unlock(ring, passphrase)
            val keep = settings.current().pgpPassphrase.millis
            when {
                keep < 0 -> unlocked[fingerprint] = Remembered(key, Long.MAX_VALUE)
                keep > 0 -> unlocked[fingerprint] = Remembered(key, SystemClock.elapsedRealtime() + keep)
            }
            key
        } finally {
            passphrase.fill('\u0000')
        }
    }

    /** Forgets every remembered passphrase (MailCtrl locked, or you changed the setting). */
    fun forget() = unlocked.clear()

    // ------------------------------------------------------------------ reading

    private val checker = MessageChecker(
        lookup = keys.lookup,
        secretKeys = { keys.secretKeys() },
        unlockedKey = ::unlockedKey,
        decryptedBody = { body, inner -> mail().decryptedBody(body, inner) },
        smimeVerify = { content, signature -> smime().verify(content, signature) },
        smimeDecrypt = { smime().decrypt(it) },
        say = { e -> if (e is SmimeFailure) e.friendly() else (e as PgpFailure).friendly() },
    )

    /** Decrypts and checks [body] as far as it can. [key]: a key opened just now for this message. */
    suspend fun read(body: MessageBody, key: UnlockedKey? = null): PgpView = withContext(Dispatchers.Default) {
        keys.load()
        checker.read(body, key)
    }

    /** The sender's key from their Autocrypt header, when it's for their address and isn't on the phone yet. */
    suspend fun autocryptOffer(body: MessageBody): KeyOffer? = withContext(Dispatchers.Default) {
        val header = body.autocrypt?.let(Autocrypt::parse) ?: return@withContext null
        val from = body.header.from?.email?.trim()?.lowercase() ?: return@withContext null
        if (header.addr != from) return@withContext null
        keys.load()
        val ring = runCatching { PgpEngine.readKeys(header.keyData).firstOrNull()?.let(PgpEngine::publicOf) }.getOrNull() ?: return@withContext null
        val info = PgpEngine.info(ring)
        if (from !in info.emails || keys.get(info.fingerprint) != null) return@withContext null
        KeyOffer(info, ring, replaces = keys.anyForEmail(from).isNotEmpty())
    }

    // ------------------------------------------------------------------ keys

    /** The keys in a file or attachment, without adding them. Throws [PgpFailure] when there are none. */
    suspend fun preview(bytes: ByteArray): List<PGPKeyRing> = withContext(Dispatchers.Default) {
        PgpEngine.readKeys(bytes).ifEmpty { throw PgpFailure(PgpFailure.Kind.NOT_PGP) }
    }

    suspend fun import(rings: List<PGPKeyRing>): List<KeyInfo> = keys.import(rings)

    /** Makes a key for [account] and, when the account has none yet, makes it the account's key. */
    suspend fun generate(name: String, email: String, passphrase: CharArray, type: KeyType, validSeconds: Long): KeyInfo =
        withContext(Dispatchers.Default) {
            try {
                val ring = PgpEngine.generate(name, email, passphrase, type, validSeconds)
                keys.import(listOf(ring)).first()
            } finally {
                passphrase.fill('\u0000')
            }
        }

    /** The public key, armored, to share or save as a .asc file. */
    fun exportPublic(fingerprint: String): String? = keys.get(fingerprint)?.let { Armor.armor(it.public.encoded) }

    suspend fun delete(fingerprint: String) {
        unlocked.remove(fingerprint)
        keys.delete(fingerprint)
    }

    /** Asks [email]'s own domain for their key (WKD). Network: only when you tap it. */
    suspend fun lookup(email: String): List<PGPKeyRing> = withContext(Dispatchers.IO) { Wkd.lookup(email) }

    // ------------------------------------------------------------------ sending

    /** Recipients of [draft] with no key to encrypt to. */
    fun missingKeys(draft: Draft): List<String> =
        (draft.to + draft.cc + draft.bcc).map { it.email.trim().lowercase() }.distinct().filter { keys.forEmail(it).isEmpty() }

    /**
     * What [draft] needs to be sent encrypted and/or signed, or null for a plain message. [signer]: your key, opened
     * just now (when the passphrase isn't remembered).
     */
    fun outgoing(account: Account, draft: Draft, signer: UnlockedKey?): PgpOutgoing? {
        if (!draft.encrypt && !draft.sign) return null
        val own = account.pgpKey?.let(keys::get)?.takeIf { it.info.secret } ?: throw MailException(str(R.string.pgp_error_no_own_key))
        val sig = if (draft.sign) signer ?: unlockedKey(own.info.fingerprint) ?: throw MailException(str(R.string.pgp_error_key_locked)) else null
        val to = if (draft.encrypt) {
            val missing = missingKeys(draft)
            if (missing.isNotEmpty()) throw MailException(str(R.string.pgp_error_missing_keys, missing.joinToString(", ")))
            val theirs = (draft.to + draft.cc + draft.bcc).map { it.email.trim().lowercase() }.distinct().map { email ->
                keys.forEmail(email).firstNotNullOfOrNull { PgpEngine.encryptionKey(it.ring) }
                    ?: throw MailException(str(R.string.pgp_error_missing_keys, email))
            }
            // Encrypted to yourself too, so you can read it in Sent.
            val mine = PgpEngine.encryptionKey(own.ring) ?: throw MailException(str(R.string.pgp_error_own_key_unusable))
            theirs + mine
        } else {
            emptyList()
        }
        return PgpOutgoing(to, sig)
    }

    /** The Autocrypt header for [account], when it's turned on and the account has a key. */
    fun autocryptHeader(account: Account): String? {
        if (!account.autocrypt) return null
        val own = account.pgpKey?.let(keys::get) ?: return null
        return Autocrypt.build(account.email.trim().lowercase(), own.public.encoded)
    }
}
