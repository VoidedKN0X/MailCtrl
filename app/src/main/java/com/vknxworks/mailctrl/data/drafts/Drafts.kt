package com.vknxworks.mailctrl.data.drafts

import android.content.Context
import com.vknxworks.mailctrl.data.crypto.KeystoreCrypto
import com.vknxworks.mailctrl.data.lock.LockVault
import com.vknxworks.mailctrl.mail.Address
import com.vknxworks.mailctrl.mail.Attachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID

/** A file on the phone that goes with a message: where it is, not what is in it. */
@Serializable
data class DraftFile(val uri: String, val name: String, val size: Long, val mimeType: String)

/** A message you started writing, kept on the phone until you send or delete it. */
@Serializable
data class Draft(
    val id: String = UUID.randomUUID().toString(),
    val accountId: String,
    val to: List<Address> = emptyList(),
    val cc: List<Address> = emptyList(),
    val bcc: List<Address> = emptyList(),
    val subject: String = "",
    val body: String = "",
    /** The message this answers, so a reply sent later still threads. */
    val inReplyTo: String? = null,
    val references: String? = null,
    /** The message answered, to mark it answered when this is sent. */
    val replyFolder: String? = null,
    val replyUid: Long? = null,
    /** Send it encrypted with OpenPGP. */
    val encrypt: Boolean = false,
    /** Sign it with your OpenPGP key. */
    val sign: Boolean = false,
    /** Encrypt and sign with S/MIME instead of OpenPGP. */
    val smime: Boolean = false,
    /** The address it's sent from, when it isn't the account's own (one of its identities). */
    val from: String? = null,
    val updated: Long = System.currentTimeMillis(),
    /** What was typed as recipients, for a field that isn't all addresses (yet); null: [to], [cc], [bcc] say it. */
    val toText: String? = null,
    val ccText: String? = null,
    val bccText: String? = null,
    /** Its attachments: files on the phone, and those of the message it forwards (still on the server). */
    val files: List<DraftFile> = emptyList(),
    val forwarded: List<Attachment> = emptyList(),
    val forwardFolder: String? = null,
    val forwardUid: Long? = null,
) {
    val isEmpty: Boolean get() = listOf(toText, ccText, bccText).all { it.isNullOrBlank() } && to.isEmpty() && cc.isEmpty() && bcc.isEmpty() && subject.isBlank() && body.isBlank() &&
        files.isEmpty() && forwarded.isEmpty()
}

/**
 * Drafts, each encrypted with a key in the phone's secure hardware. With the app lock on they're also sealed
 * with the app PIN, so they can't be read while MailCtrl is locked.
 */
class DraftStore(context: Context, private val vault: LockVault) {
    private val prefs = context.getSharedPreferences("drafts", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _drafts = MutableStateFlow<List<Draft>>(emptyList())
    /** The drafts that can be read now (all of them while unlocked), newest first. */
    val drafts: StateFlow<List<Draft>> = _drafts.asStateFlow()

    init {
        reload()
    }

    /** Reads every draft again (after unlocking, the sealed ones open). */
    fun reload() {
        _drafts.value = prefs.all.values.mapNotNull { v -> (v as? String)?.let(::decode) }.sortedByDescending { it.updated }
    }

    private fun decode(stored: String): Draft? {
        val plain = KeystoreCrypto.decrypt(stored) ?: return null
        val text = if (LockVault.isSealed(plain)) vault.open(plain) ?: return null else plain
        return runCatching { json.decodeFromString(Draft.serializer(), text) }.getOrNull()
    }

    private fun encode(d: Draft): String? {
        val text = json.encodeToString(Draft.serializer(), d)
        val inner = when {
            !vault.enabled -> text
            vault.isOpen -> vault.seal(text) ?: return null
            // Locked: it can't be sealed, and storing it plainly would break the promise.
            else -> return null
        }
        return KeystoreCrypto.encrypt(inner)
    }

    /** One after the other, in the order asked: a draft that is thrown away isn't saved again after that. */
    private val order = Mutex()

    suspend fun save(d: Draft) = withContext(Dispatchers.IO) {
        order.withLock {
            if (d.isEmpty) {
                prefs.edit().remove(d.id).commit()
            } else {
                val stored = encode(d.copy(updated = System.currentTimeMillis())) ?: return@withLock
                prefs.edit().putString(d.id, stored).commit()
            }
            reload()
        }
    }

    /** Every draft could be read: only then is it known what they need. */
    val allRead: Boolean get() = prefs.all.size == _drafts.value.size

    fun get(id: String): Draft? = _drafts.value.firstOrNull { it.id == id }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        order.withLock {
            prefs.edit().remove(id).commit()
            reload()
        }
    }

    /** Drops the drafts of an account that was removed. */
    suspend fun deleteForAccount(accountId: String) = withContext(Dispatchers.IO) {
        val edit = prefs.edit()
        _drafts.value.filter { it.accountId == accountId }.forEach { edit.remove(it.id) }
        edit.commit()
        reload()
    }

    /**
     * Saved with the key of an earlier version: saved again with a newer one, while the old one still works. A draft
     * that was changed or sent meanwhile is left alone. True when none are left.
     */
    suspend fun renewKeys() = withContext(Dispatchers.IO) {
        prefs.all.forEach { (k, v) ->
            val new = (v as? String)?.let(KeystoreCrypto::renewed) ?: return@forEach
            order.withLock { if (prefs.getString(k, null) == v) prefs.edit().putString(k, new).commit() }
        }
        prefs.all.values.none { it is String && KeystoreCrypto.isOld(it) }
    }

    /** The app lock was turned on: seal every draft with the PIN. */
    suspend fun sealAll() = rewrite()

    /** The app lock is being turned off (the vault is still open): store drafts with the hardware key only. */
    suspend fun unsealAll() = withContext(Dispatchers.IO) {
        val edit = prefs.edit()
        prefs.all.forEach { (k, v) ->
            val plain = (v as? String)?.let(KeystoreCrypto::decrypt) ?: return@forEach
            if (LockVault.isSealed(plain)) vault.open(plain)?.let { edit.putString(k, KeystoreCrypto.encrypt(it)) }
        }
        edit.commit()
        reload()
    }

    private suspend fun rewrite() = withContext(Dispatchers.IO) {
        val edit = prefs.edit()
        prefs.all.forEach { (k, v) ->
            val d = (v as? String)?.let(::decode) ?: return@forEach
            encode(d)?.let { edit.putString(k, it) }
        }
        edit.commit()
        reload()
    }

    /** "Forgot PIN?": drafts sealed with the old PIN can't be opened any more. */
    suspend fun dropSealed() = withContext(Dispatchers.IO) {
        val edit = prefs.edit()
        prefs.all.forEach { (k, v) ->
            val plain = (v as? String)?.let(KeystoreCrypto::decrypt)
            // One the phone can't open now may open again later, and tells nothing until then: it stays.
            if (plain != null && LockVault.isSealed(plain)) edit.remove(k)
        }
        edit.commit()
        reload()
    }
}
