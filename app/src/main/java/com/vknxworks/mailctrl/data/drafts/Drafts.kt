package com.vknxworks.mailctrl.data.drafts

import android.content.Context
import com.vknxworks.mailctrl.data.crypto.KeystoreCrypto
import com.vknxworks.mailctrl.data.lock.LockVault
import com.vknxworks.mailctrl.mail.Address
import com.vknxworks.mailctrl.mail.Attachment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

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
    /** Its attachments: files copied into [DraftFiles], and those of the message it forwards (still on the server). */
    val files: List<DraftFile> = emptyList(),
    /** [files] says what it had; a message put away by an earlier version didn't keep that. */
    val filesKept: Boolean = false,
    val forwarded: List<Attachment> = emptyList(),
    val forwardFolder: String? = null,
    val forwardUid: Long? = null,
) {
    val isEmpty: Boolean get() = listOf(toText, ccText, bccText).all { it.isNullOrBlank() } && to.isEmpty() && cc.isEmpty() && bcc.isEmpty() && subject.isBlank() && body.isBlank() &&
        files.isEmpty() && forwarded.isEmpty()
}

/**
 * What is still being done for a draft in the background (saving it, copying a file for it), so that a screen that is
 * built anew starts with all of it.
 */
class DraftWork {
    private val jobs = HashMap<String, List<Job>>()

    fun add(draftId: String, job: Job) {
        synchronized(jobs) { jobs[draftId] = jobs[draftId].orEmpty().filter { it.isActive } + job }
    }

    /** Waits until all of it is done, also what was added meanwhile. */
    suspend fun settle(draftId: String) {
        while (true) {
            val busy = synchronized(jobs) { jobs[draftId].orEmpty().filter { it.isActive }.also { if (it.isEmpty()) jobs.remove(draftId) } }
            if (busy.isEmpty()) return
            busy.joinAll()
        }
    }
}

/**
 * Drafts, each encrypted with a key in the phone's secure hardware. With the app lock on they're also sealed
 * with the app PIN, so they can't be read while MailCtrl is locked.
 */
class DraftStore(context: Context, private val vault: LockVault, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("drafts", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _drafts = MutableStateFlow<List<Draft>>(emptyList())
    /** The drafts that can be read now (all of them while unlocked), newest first. */
    val drafts: StateFlow<List<Draft>> = _drafts.asStateFlow()

    private val _unopened = MutableStateFlow(0)
    /** How many drafts can't be opened though MailCtrl isn't locked: the phone lost the key, or can't use it now. */
    val unopened: StateFlow<Int> = _unopened.asStateFlow()

    /**
     * Drafts that couldn't be written (the secure storage doesn't answer, the storage is full): they stay here, listed
     * like the others, and it's tried again until it works.
     */
    private val unsaved = ConcurrentHashMap<String, Draft>()

    init {
        reload()
    }

    /** Reads every draft again (after unlocking, the sealed ones open). */
    fun reload() {
        unsaved.values.forEach { d -> if (write(d)) unsaved.remove(d.id, d) }
        val waiting = unsaved.toMap()
        val stored = prefs.all.filterKeys { it !in waiting }.values.filterIsInstance<String>()
        val opened = stored.mapNotNull(::decode)
        _drafts.value = (opened + waiting.values).sortedByDescending { it.updated }
        _unopened.value = if (vault.enabled && !vault.isOpen) 0 else stored.size - opened.size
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

    /** False when it couldn't be written: it's then only there as long as MailCtrl isn't ended. */
    suspend fun save(d: Draft): Boolean = withContext(Dispatchers.IO) {
        order.withLock {
            unsaved.remove(d.id)
            if (d.isEmpty) prefs.edit().remove(d.id).commit() else unsaved[d.id] = d.copy(updated = System.currentTimeMillis())
            reload()
            val kept = !unsaved.containsKey(d.id)
            if (!kept) keepTrying()
            kept
        }
    }

    /** Tries again to write what couldn't be written before. */
    suspend fun retry() {
        if (unsaved.isNotEmpty()) withContext(Dispatchers.IO) { order.withLock { reload() } }
    }

    private val trying = AtomicBoolean(false)

    private fun keepTrying() {
        if (!trying.compareAndSet(false, true)) return
        scope.launch {
            var pause = 1_500L
            while (unsaved.isNotEmpty()) {
                delay(pause)
                pause = (pause * 2).coerceAtMost(60_000L)
                // Locked: they're written right after the unlock.
                if (!vault.enabled || vault.isOpen) runCatching { retry() }
            }
            trying.set(false)
            // One that failed just now.
            if (unsaved.isNotEmpty()) keepTrying()
        }
    }

    private fun write(d: Draft): Boolean =
        runCatching { encode(d)?.let { prefs.edit().putString(d.id, it).commit() } }.getOrNull() ?: false

    /** The ids of every draft, also of those that can't be read or written now. */
    fun ids(): Set<String> = prefs.all.keys + unsaved.keys

    fun get(id: String): Draft? = _drafts.value.firstOrNull { it.id == id }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        order.withLock {
            unsaved.remove(id)
            prefs.edit().remove(id).commit()
            reload()
        }
    }

    /** Drops the drafts of an account that was removed. */
    suspend fun deleteForAccount(accountId: String) = withContext(Dispatchers.IO) {
        val edit = prefs.edit()
        _drafts.value.filter { it.accountId == accountId }.forEach {
            unsaved.remove(it.id)
            edit.remove(it.id)
        }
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
        unsaved.clear()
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
