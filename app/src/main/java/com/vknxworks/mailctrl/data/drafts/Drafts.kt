package com.vknxworks.mailctrl.data.drafts

import com.vknxworks.mailctrl.data.crypto.KeystoreCrypto
import com.vknxworks.mailctrl.data.crypto.TextCrypto
import com.vknxworks.mailctrl.data.local.KeptRecord
import com.vknxworks.mailctrl.data.local.NotSavedException
import com.vknxworks.mailctrl.data.lock.LockVault
import com.vknxworks.mailctrl.data.lock.TextVault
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
class DraftStore(
    private val record: KeptRecord,
    private val vault: TextVault,
    private val scope: CoroutineScope,
    private val crypto: TextCrypto = KeystoreCrypto,
) {
    private val prefs get() = record.prefs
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
        record.readable()
        unsaved.values.forEach { d -> if (write(d)) unsaved.remove(d.id, d) }
        val waiting = unsaved.toMap()
        val stored = prefs.all.filterKeys { it !in waiting }.values.filterIsInstance<String>()
        val opened = stored.mapNotNull(::decode)
        _drafts.value = (opened + waiting.values).sortedByDescending { it.updated }
        _unopened.value = if (vault.enabled && !vault.isOpen) 0 else stored.size - opened.size
    }

    private fun decode(stored: String): Draft? {
        val plain = crypto.decrypt(stored) ?: return null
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
        return crypto.encrypt(inner)
    }

    /** One after the other, in the order asked: a draft that is thrown away isn't saved again after that. */
    private val order = Mutex()

    /** False when it couldn't be written: it's then only there as long as MailCtrl isn't ended. */
    suspend fun save(d: Draft): Boolean = withContext(Dispatchers.IO) {
        order.withLock {
            if (d.isEmpty) drop(d.id) else unsaved[d.id] = d.copy(updated = System.currentTimeMillis())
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
        runCatching { encode(d)?.let { text -> record.change { putString(d.id, text) } } }.getOrNull() != null

    /** Every draft is known by its id, so what belongs to none of them can go. Not while the drafts can't be read, or once couldn't. */
    fun complete(): Boolean = record.complete()

    /** The ids of every draft, also of those that can't be read or written now. */
    fun ids(): Set<String> = prefs.all.keys + unsaved.keys

    fun get(id: String): Draft? = _drafts.value.firstOrNull { it.id == id }

    /** Its text is gone from the disk when this returns. Throws when it isn't: the draft is still there then. */
    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        order.withLock {
            try {
                drop(id)
            } finally {
                reload()
            }
        }
    }

    private fun drop(id: String) {
        if (id in prefs.all) record.remove(listOf(id))
        unsaved.remove(id)
    }

    /** Drops the drafts of an account that was removed. While the drafts can't be read, only what is in memory. */
    suspend fun deleteForAccount(accountId: String) = withContext(Dispatchers.IO) {
        order.withLock {
            val ids = _drafts.value.filter { it.accountId == accountId }.map { it.id }
            if (ids.any { it in prefs.all }) record.remove(ids)
            ids.forEach { unsaved.remove(it) }
            reload()
        }
    }

    /** The last account was removed: what couldn't be read once, and was kept, goes too. False: something is left. */
    suspend fun dropAsides(): Boolean = withContext(Dispatchers.IO) { record.prefs.dropAsides() }

    /** "Try again". True when the drafts are there. */
    suspend fun tryAgain(): Boolean = withContext(Dispatchers.IO) { order.withLock { record.tryAgain().also { reload() } } }

    /** "Start over": without the drafts that can't be read. They are kept. */
    suspend fun startOver() = withContext(Dispatchers.IO) { order.withLock { record.startOver(); reload() } }

    /**
     * Saved with the key of an earlier version: saved again with a newer one, while the old one still works. A draft
     * that was changed or sent meanwhile is left alone. True when none are left.
     */
    suspend fun renewKeys() = withContext(Dispatchers.IO) {
        prefs.all.forEach { (k, v) ->
            val new = (v as? String)?.let(crypto::renewed) ?: return@forEach
            order.withLock { if (prefs.getString(k, null) == v) record.change { putString(k, new) } }
        }
        record.readable() && prefs.all.values.none { it is String && crypto.isOld(it) }
    }

    /**
     * The app lock is on: seals with the PIN what isn't yet. A draft that can't be opened now stays as it is. Throws when
     * it can't be saved; done again at the next unlock.
     */
    suspend fun sealAll() = withContext(Dispatchers.IO) {
        order.withLock {
            val next = prefs.all.mapNotNull { (k, v) ->
                val plain = (v as? String)?.let(crypto::decrypt) ?: return@mapNotNull null
                if (LockVault.isSealed(plain)) null else vault.seal(plain)?.let { k to crypto.encrypt(it) }
            }
            if (next.isNotEmpty()) record.change { next.forEach { (k, v) -> putString(k, v) } }
            reload()
        }
    }

    /**
     * The app lock is being turned off (the vault is still open): stores the drafts with the hardware key only, and then
     * has [lockOff] do it. No draft is sealed in between. Throws before [lockOff] when a draft that may be sealed can't be
     * opened just now or can't be saved: without the lock it would be lost.
     */
    suspend fun unsealAll(lockOff: () -> Unit) = withContext(Dispatchers.IO) {
        order.withLock {
            if (!record.readable()) throw NotSavedException()
            val next = prefs.all.mapNotNull { (k, v) ->
                if (v !is String) return@mapNotNull null
                val plain = crypto.decrypt(v) ?: if (crypto.isLost(v)) return@mapNotNull null else throw NotSavedException()
                if (!LockVault.isSealed(plain)) return@mapNotNull null
                // Sealed with another PIN than this one: no use with or without the lock.
                val open = vault.open(plain) ?: if (vault.isOpen) return@mapNotNull null else throw NotSavedException()
                k to crypto.encrypt(open)
            }
            if (next.isNotEmpty()) record.change { next.forEach { (k, v) -> putString(k, v) } }
            lockOff()
            reload()
        }
    }

    /** "Forgot PIN?": drafts sealed with the old PIN can't be opened any more. Throws when they aren't gone from the disk. */
    suspend fun dropSealed() = withContext(Dispatchers.IO) {
        order.withLock {
            val sealed = prefs.all.filterValues { v ->
                // One the phone can't open now may open again later, and tells nothing until then: it stays.
                (v as? String)?.let(crypto::decrypt)?.let(LockVault::isSealed) == true
            }.keys
            if (sealed.isNotEmpty()) record.remove(sealed)
            unsaved.clear()
            reload()
        }
    }
}
