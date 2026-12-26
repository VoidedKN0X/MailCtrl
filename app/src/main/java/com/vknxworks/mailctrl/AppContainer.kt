package com.vknxworks.mailctrl

import com.vknxworks.mailctrl.mail.SignIns
import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.vknxworks.mailctrl.data.MailActions
import com.vknxworks.mailctrl.data.accounts.Account
import com.vknxworks.mailctrl.data.accounts.AccountStore
import com.vknxworks.mailctrl.data.cache.MailCache
import com.vknxworks.mailctrl.data.crypto.DataKeyStore
import com.vknxworks.mailctrl.data.crypto.KeystoreKeyWrapper
import com.vknxworks.mailctrl.data.drafts.Draft
import com.vknxworks.mailctrl.data.drafts.DraftFiles
import com.vknxworks.mailctrl.data.drafts.DraftStore
import com.vknxworks.mailctrl.data.local.KeptRecord
import com.vknxworks.mailctrl.data.local.MailedAddresses
import com.vknxworks.mailctrl.data.local.Outbox
import com.vknxworks.mailctrl.data.local.PendingChanges
import com.vknxworks.mailctrl.data.local.OutboxItem
import com.vknxworks.mailctrl.data.local.PictureSenders
import com.vknxworks.mailctrl.data.local.SnoozeStore
import com.vknxworks.mailctrl.data.lock.LockReset
import com.vknxworks.mailctrl.data.lock.LockStillOnException
import com.vknxworks.mailctrl.data.lock.LockTextVault
import com.vknxworks.mailctrl.data.lock.LockVault
import com.vknxworks.mailctrl.data.lock.TwicePrefs
import com.vknxworks.mailctrl.data.pgp.PgpKeyStore
import com.vknxworks.mailctrl.data.pgp.PgpService
import com.vknxworks.mailctrl.data.settings.NotificationContent
import com.vknxworks.mailctrl.data.settings.SettingsRepository
import com.vknxworks.mailctrl.mail.MailClient
import com.vknxworks.mailctrl.mail.MessageBody
import com.vknxworks.mailctrl.mail.MessageHeader
import com.vknxworks.mailctrl.mail.OutgoingAttachment
import com.vknxworks.mailctrl.mail.OutgoingMessage
import com.vknxworks.mailctrl.notify.LaterWork
import com.vknxworks.mailctrl.notify.SendEnd
import com.vknxworks.mailctrl.notify.Sending
import com.vknxworks.mailctrl.notify.Notifier
import com.vknxworks.mailctrl.notify.RefusedNotice
import com.vknxworks.mailctrl.pgp.UnlockedKey
import com.vknxworks.mailctrl.ui.components.Unreadable
import com.vknxworks.mailctrl.ui.components.friendlyMessage
import com.vknxworks.mailctrl.ui.components.fullTime
import com.vknxworks.mailctrl.ui.components.say
import com.vknxworks.mailctrl.ui.lock.AppLock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Something another app, a notification or a shortcut asked the app to open. */
sealed interface PendingAction {
    data class OpenMessage(val accountId: String, val folder: String, val uid: Long) : PendingAction
    data object OpenInbox : PendingAction
    /** Write a new message, with some fields and files ready (mailto: links, shares). */
    data class Compose(
        val to: List<String> = emptyList(),
        val cc: List<String> = emptyList(),
        val bcc: List<String> = emptyList(),
        val subject: String = "",
        val body: String = "",
        val attachments: List<Uri> = emptyList(),
    ) : PendingAction
}

/** A message that waits a few seconds before it's sent, so it can still be taken back. */
class PendingUndo(val id: String, val accountId: String, val until: Long)

/** Manual dependency container; one per process. */
class AppContainer(val context: Context) {
    /** Work that outlives a screen. A failure in one job never takes the app down. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })

    val settings = SettingsRepository(context, appScope)

    /** The app lock's PIN, fingerprint key and the key that seals drafts (and passwords) while locked. */
    val vault = LockVault(context, LockReset.ALIAS)
    private val textVault = LockTextVault(vault)
    // Kept twice, because losing them can't be undone. Each is opened when it's first needed.
    private val draftRecord = KeptRecord { TwicePrefs.of(context, "drafts") }
    private val pgpRecord = KeptRecord { TwicePrefs.of(context, "pgp_keys") }
    private val smimeRecord = KeptRecord { TwicePrefs.of(context, "smime_certs") }
    val accounts = AccountStore(AccountStore.record { TwicePrefs.of(context, "accounts") }, textVault)

    /** What can't be read is said, with the choice to try again or start over. Not for the accounts: nothing else shows then. */
    val unreadableKeys = Unreadable(R.string.record_pgp, R.string.record_pgp_body, R.string.record_pgp_sure, pgpRecord.unreadable, { pgpKeys.tryAgain() }) { pgpKeys.startOver() }
    val unreadableCerts = Unreadable(R.string.record_smime, R.string.record_smime_body, R.string.record_smime_sure, smimeRecord.unreadable, { smimeCerts.tryAgain() }) { smimeCerts.startOver() }
    val unreadable = listOf(
        Unreadable(R.string.record_drafts, R.string.record_drafts_body, R.string.record_drafts_sure, draftRecord.unreadable, { drafts.tryAgain() }) { drafts.startOver() },
        unreadableKeys,
        unreadableCerts,
    )
    val unreadableAccounts = Unreadable(
        R.string.record_accounts, R.string.record_accounts_body, R.string.record_accounts_sure, accounts.unreadable,
        { accounts.tryAgain().also { if (it) appScope.launch { runCatching { sendDue() } } } },
    ) { accounts.startOver() }
    // Made when first needed, so starting the app (or a background check) doesn't open what it won't use.
    // The data key encrypts the message list at rest; it's only read (off the main thread) when the list is.
    private val dataKey = DataKeyStore(context.noBackupFilesDir, KeystoreKeyWrapper())
    val cache by lazy {
        MailCache(context, dataKey, appScope) {
            // What couldn't be read either: drafts, messages to send later, snoozed ones.
            runCatching { drafts.reload() }
            runCatching { snoozes.load() }
            runCatching { sendDue() }
        }
    }
    /** Senders whose pictures always load, and the addresses you've mailed (for suggestions): encrypted, on the phone only. */
    val pictureSenders by lazy { PictureSenders(context.noBackupFilesDir, dataKey, appScope) }
    val mailed by lazy { MailedAddresses(context.noBackupFilesDir, dataKey, appScope) }
    /** Messages waiting to be sent (Send later, the Undo seconds) and snoozed messages: encrypted, on the phone only. */
    val outbox by lazy { Outbox(context.noBackupFilesDir, dataKey, appScope) { str(R.string.later_held) } }
    val snoozes by lazy { SnoozeStore(context.noBackupFilesDir, dataKey, appScope) }

    /** A message held for the Undo seconds: the bar at the bottom of the screen offers Undo until [PendingUndo.until]. */
    val pendingUndo = MutableStateFlow<PendingUndo?>(null)

    /** Messages kept on the phone, encrypted, so they open without the server. */
    val messages by lazy { com.vknxworks.mailctrl.mail.MessageStore(context) }
    private val refusals by lazy { context.getSharedPreferences(SignIns.PREFS, Context.MODE_PRIVATE) }

    /** Goes up when a sign-in that had been refused works after all. */
    val signedInAgain = MutableStateFlow(0)

    private val refusedNotice = RefusedNotice(
        refused = { refusals.getStringSet(SignIns.KEY, null).orEmpty() },
        told = { refusals.getStringSet(RefusedNotice.KEY, null).orEmpty() },
        keep = { refusals.edit().putStringSet(RefusedNotice.KEY, it).apply() },
        cancel = { notifier.signedInAgain(it) },
    )

    /** After looking for new mail of [account] by itself: says once that its password was refused. */
    fun tellRefused(account: Account, content: NotificationContent) {
        val id = "${account.id}:imap"
        refusedNotice.tell(id) { notifier.passwordRefused(id, account, content) }
    }

    /** Which saved sign-ins the servers refused. */
    private val signIns = SignIns(
        load = { refusals.getStringSet(SignIns.KEY, null).orEmpty() },
        save = {
            refusals.edit().putStringSet(SignIns.KEY, it).apply()
            refusedNotice.changed(it)
        },
    ).also { s ->
        accounts.onSignInSaved = { id -> s.savedAnew("$id:imap"); s.savedAnew("$id:smtp") }
        s.onAccepted = { signedInAgain.update { n -> n + 1 } }
    }

    /** The app was opened, or Retry tapped, or a page pulled down: what a server refused may be sent once more. */
    fun trySignInsAgain() = signIns.newStart()

    val mail by lazy { MailClient(context, accounts, messages, signIns) }
    /** What was done to mail without a connection, until it's done on the server too. */
    val pending by lazy { PendingChanges(context.noBackupFilesDir, dataKey) }
    val actions by lazy {
        MailActions(mail, cache, accounts, appScope, pending, { LaterWork.changes(context) }, { offlineRefused.value = true }) { n -> cameBack.update { it + n } }
    }

    /** So many messages you deleted are back in their list, because the account has no Trash: said until you close it. */
    val cameBack = MutableStateFlow(0)

    /** Messages that can't go to Trash: "Delete for good?" is asked when MailCtrl is on screen. */
    val askForGood = MutableStateFlow<List<com.vknxworks.mailctrl.mail.MessageHeader>>(emptyList())

    /** Deletes messages. Without a Trash they stay, and you're asked; locked meanwhile, it's only said after unlocking. */
    suspend fun delete(items: List<com.vknxworks.mailctrl.mail.MessageHeader>) {
        val left = actions.delete(items)
        if (left.isEmpty()) return
        if (vault.enabled && !AppLock.unlocked) cameBack.update { it + left.size } else askForGood.update { (it + left).distinctBy { h -> h.key } }
    }

    /** The server refused something you did without a connection: said when MailCtrl is on screen. */
    val offlineRefused = MutableStateFlow(false)

    /** Why something you asked for wasn't done, when that's too long for a toast: shown as a dialog, until you close it. */
    val notice = MutableStateFlow<String?>(null)
    val drafts by lazy { DraftStore(draftRecord, textVault, appScope) }
    /** The attachments of drafts and of messages that wait to be sent: copies, encrypted. */
    val draftWork = com.vknxworks.mailctrl.data.drafts.DraftWork()
    val draftFiles by lazy { DraftFiles(java.io.File(context.noBackupFilesDir, "draft-files")) }
    val notifier = Notifier(context)
    /** OpenPGP keys (yours and your contacts'), read from storage in the background the first time they're needed. */
    val pgpKeys by lazy { PgpKeyStore(pgpRecord).also { store -> appScope.launch { runCatching { store.load() } } } }
    val smimeCerts by lazy { com.vknxworks.mailctrl.data.smime.SmimeStore(smimeRecord).also { store -> appScope.launch { runCatching { store.load() } } } }
    val smime by lazy { com.vknxworks.mailctrl.data.smime.SmimeService(smimeCerts) }
    private val pgpService = lazy { PgpService(pgpKeys, settings, { mail }, { smime }) }
    val pgp by pgpService

    /** Set by MainActivity for notifications, mailto: links and shares; the main screen consumes it. */
    val pendingAction = MutableStateFlow<PendingAction?>(null)

    /** Set by "All inboxes" in the Folders tab: the Inbox tab switches to it. */
    val showAllInboxes = MutableStateFlow(false)

    /** What to put in the next Compose screen that opens (a share, a mailto: link). */
    val composeRequest = MutableStateFlow<PendingAction.Compose?>(null)

    /** The message open on screen, so answering or forwarding it doesn't download it again. */
    @Volatile
    var lastOpened: MessageBody? = null

    /**
     * Background work can't read the passwords right now: they're sealed with the app lock (notifications are
     * off) and MailCtrl is locked.
     */
    fun backgroundBlocked(): Boolean = vault.enabled && !vault.isOpen && accounts.anySealed()

    /** Turns the app lock on: drafts are sealed with the PIN, and passwords too when notifications are off. */
    suspend fun enableLock(pin: String) {
        // Unlocked first, so the lock screen doesn't flash up while the PIN is being saved.
        AppLock.markUnlocked()
        withContext(Dispatchers.Default) { vault.setUp(pin) }
        // What can't be sealed now is sealed at the next unlock.
        runCatching { accounts.applySealing() }
        runCatching { drafts.sealAll() }
    }

    /**
     * Turns the app lock off (after the PIN was confirmed): secrets go back to the hardware key only. Throws when that
     * can't be done for all of them, or can't be saved: the lock is still on then.
     */
    suspend fun disableLock() = withContext(NonCancellable) {
        // Locked since the PIN was checked: what is sealed couldn't be opened, and would be lost with the lock.
        if (!vault.isOpen) throw LockStillOnException()
        val policy = accounts.sealPolicy
        accounts.sealPolicy = { false }
        try {
            accounts.applySealing()
            // Not with vault.turnOff: the lock goes while the drafts wait, so that none is sealed in between.
            drafts.unsealAll {
                if (!vault.isOpen) throw LockStillOnException()
                vault.disable()
            }
        } catch (e: Exception) {
            // Still on: sealed again at once. What can't be saved now either is sealed at the next unlock.
            accounts.sealPolicy = policy
            runCatching { accounts.applySealing() }
            runCatching { drafts.sealAll() }
            throw e
        }
        accounts.sealPolicy = policy
    }

    /**
     * "Forgot PIN?", after the screen lock linked to the app lock was entered (without it the lock screen only
     * offers to erase everything): turns the app lock off. Drafts and
     * passwords sealed with the forgotten PIN can't be read any more: drafts are removed, and those accounts
     * ask for their password again.
     * With [LockReset.ERASE], MailCtrl starts again and erases all of it first. Runs to the end, also when the screen
     * goes ([LockReset]).
     */
    fun resetLock(what: String) {
        appScope.launch {
            if (what == LockReset.ERASE) {
                if (!LockReset.startErasing(vault) { LockReset.restart(context) }) LockReset.tell(context, R.string.lock_erase_failed)
                return@launch
            }
            val ok = LockReset.run(vault) {
                accounts.dropSealed()
                drafts.dropSealed()
            }
            if (ok) AppLock.markUnlocked() else LockReset.tell(context, R.string.lock_off_failed)
        }
    }

    /** At the start: a reset that was cut off goes on where it was, before anything is shown. Erasing is done by now. */
    fun finishReset() {
        vault.unfinishedReset?.let(::resetLock)
        appScope.launch { LockReset.tellIfFailed(context) }
    }

    /**
     * A phone update can break the hardware key of earlier versions (made in the separate security chip). What was
     * saved with it is saved again with a newer key while the old one still works. What can't be opened stays, and is
     * tried again at every start. The message list's key and the kept messages' key move when they are first used.
     */
    suspend fun renewKeys() {
        val done = context.getSharedPreferences("key_state", Context.MODE_PRIVATE)
        if (done.getBoolean("renewed", false)) return
        val all = listOf<suspend () -> Boolean>(accounts::renewKeys, pgpKeys::renewKeys, smimeCerts::renewKeys, drafts::renewKeys)
            .map { step -> runCatching { step() }.getOrDefault(false) }
        if (all.all { it }) done.edit().putBoolean("renewed", true).apply()
    }

    /** Removes the copies of attachments whose message was sent or thrown away. */
    suspend fun tidyFiles() = withContext(Dispatchers.IO) {
        // The drafts first: one that is being sent is in the outbox before it stops being a draft.
        // A draft that can't be read now, or couldn't once, may still need its files.
        if (runCatching { drafts.complete() }.getOrDefault(false)) runCatching { draftFiles.tidy { drafts.ids() + kotlinx.coroutines.runBlocking { outbox.ids() } } }
        Unit
    }

    /** Locked: wipe the key from memory and close mail connections. */
    fun onLocked() {
        vault.close()
        lastOpened = null
        // OpenPGP passphrases are never remembered past the lock.
        if (pgpService.isInitialized()) pgp.forget()
        // Messages kept in memory to open quickly are forgotten while locked.
        mail.forgetBodies()
        // And attachment files written to open or save (decrypted ones too), apart from the last few minutes'.
        appScope.launch(Dispatchers.IO) {
            com.vknxworks.mailctrl.mail.AttachmentCache.prune(
                com.vknxworks.mailctrl.mail.AttachmentCache.root(context.cacheDir),
                System.currentTimeMillis(),
            )
        }
        if (accounts.anySealed()) mail.closeAll()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
        drafts.reload()
        // What couldn't be sealed before is now. Passwords only when it's known whether background checks need them.
        appScope.launch {
            if (!vault.enabled) return@launch
            runCatching { drafts.sealAll() }
            if (settings.real.value) runCatching { accounts.applySealing() }
        }
        // Messages that were due while the passwords were sealed go out now.
        appScope.launch {
            runCatching {
                val now = System.currentTimeMillis()
                // Only the ones that were waiting for the unlock: anything else that failed waits for "Send now".
                val locked = str(R.string.later_locked)
                outbox.load().filter { it.sendAt <= now && it.error == locked }.forEach { item ->
                    outbox.reschedule(item.id, now)
                    LaterWork.send(context, item.id, now)
                }
                sendDue()
            }
        }
    }

    /** After a message really went out: the message it answers is marked, and its recipients are remembered. */
    suspend fun afterSent(draft: Draft) {
        val folder = draft.replyFolder
        val uid = draft.replyUid
        if (folder != null && uid != null) actions.markAnswered(draft.accountId, folder, uid)
        // Remembered for suggestions the next time you write (only addresses you mailed yourself).
        if (settings.current().suggestRecipients) runCatching { mailed.record(draft.to + draft.cc + draft.bcc) }
    }

    /**
     * Undo, or Cancel in "Scheduled and snoozed": takes a waiting message back and makes it a draft again.
     * Returns the draft, or null when it was already being sent.
     */
    suspend fun takeBack(id: String): Draft? {
        if (pendingUndo.value?.id == id) pendingUndo.value = null
        val waiting = outbox.load().firstOrNull { it.id == id } ?: return null
        // It went out, only its copy in the Sent folder isn't there: nothing to send again.
        if (waiting.sentAt != null) {
            if (outbox.cancel(id) != null) LaterWork.cancelSend(context, id)
            return null
        }
        draftFiles.hold(id)
        try {
            // A draft first: a message that can't be kept as one goes on waiting.
            if (!drafts.save(waiting.draft)) {
                runCatching { drafts.delete(id) }
                error(str(R.string.error_generic))
            }
            if (outbox.cancel(id) == null) {
                runCatching { drafts.delete(id) }
                return null
            }
        } finally {
            draftFiles.release(id)
        }
        LaterWork.cancelSend(context, id)
        return waiting.draft
    }

    /**
     * Sends the waiting message [id] right now, and says how that went. WorkManager takes over when it has to be tried
     * again, or when MailCtrl is ended meanwhile.
     */
    private suspend fun sendWaiting(id: String) {
        LaterWork.send(context, id, System.currentTimeMillis() + TAKE_OVER_MS)
        val r = Sending.send(context, this, id, tries = 0)
        if (r.end == SendEnd.LATER || r.end == SendEnd.COPY_LATER) LaterWork.send(context, id, System.currentTimeMillis()) else LaterWork.cancelSend(context, id)
        // It certainly didn't go out: a draft again, to change what is wrong.
        val back = r.end == SendEnd.FAILED && runCatching { takeBack(id) }.getOrNull() != null
        val say = when (r.end) {
            SendEnd.SENT -> str(R.string.sent)
            SendEnd.SENT_NO_COPY -> str(R.string.sent_no_copy)
            SendEnd.COPY_LATER -> str(R.string.sent_copy_later)
            SendEnd.LATER -> str(R.string.send_waiting)
            else -> r.error?.let { if (back) str(R.string.send_failed, it) else it } ?: return
        }
        withContext(Dispatchers.Main) { say(say, short = r.end == SendEnd.SENT) }
    }

    /**
     * MailCtrl is opened: what is due goes now, rather than after WorkManager's next pause. One that is being sent
     * already is left alone.
     */
    suspend fun sendDue() {
        runCatching { drafts.retry() }
        if (backgroundBlocked()) return
        val now = System.currentTimeMillis()
        outbox.load().filter { it.sendAt <= now && it.error == null }.forEach { item ->
            val r = runCatching { Sending.send(context, this, item.id, tries = 0) }.getOrNull()
            // WorkManager may have found it busy meanwhile and be done with it.
            if (r?.end == SendEnd.LATER || r?.end == SendEnd.COPY_LATER) LaterWork.send(context, item.id, now)
        }
    }

    /** Sends a waiting message now instead of at its time. */
    suspend fun sendNow(id: String) {
        val now = System.currentTimeMillis()
        outbox.reschedule(id, now)
        LaterWork.send(context, id, now)
    }

    /** Hides [headers] from the lists on this phone until [until]; a notification brings them back. */
    suspend fun snooze(headers: Collection<MessageHeader>, until: Long) {
        if (headers.isEmpty()) return
        snoozes.snooze(headers, until)
        notifier.cancelKeys(headers)
        scheduleSnoozeWake()
    }

    /** Sets the wake-up for the snoozed message that is due first. */
    suspend fun scheduleSnoozeWake() {
        val next = snoozes.load().minOfOrNull { it.until } ?: return
        LaterWork.snooze(context, next)
    }

    /** Shows the snoozed messages whose time has come again, notifies about them, and sets the next wake-up. */
    suspend fun wakeSnoozed() {
        val due = snoozes.takeDue(System.currentTimeMillis())
        if (due.isNotEmpty()) {
            val s = settings.current()
            val all = accounts.accounts.value
            if (s.notifyEnabled) {
                due.forEach { z ->
                    val account = all.firstOrNull { it.id == z.accountId } ?: return@forEach
                    // Deleted or moved meanwhile: nothing to bring back.
                    val h = cache.header(z.accountId, z.folder, z.uid) ?: return@forEach
                    notifier.snoozedBack(account, h, s.notificationContentFor(vault.enabled), all.size > 1)
                }
            }
        }
        scheduleSnoozeWake()
    }

    /**
     * Sends a message in the background, so leaving the screen doesn't stop it. Until it's gone it stays a draft;
     * if it fails, the draft is kept and you're told why.
     */
    fun send(
        draft: Draft,
        attachments: suspend () -> List<OutgoingAttachment>,
        /** Your OpenPGP key, opened just now to sign this message (when its passphrase isn't remembered). */
        signer: UnlockedKey? = null,
        /** "Send later": when to send it. Null: now (after the Undo seconds, when those are set). */
        sendAt: Long? = null,
        onDone: (Boolean) -> Unit = {},
    ) {
        // Its attachments stay until it's in the outbox, sent, or a draft again.
        draftFiles.hold(draft.id)
        appScope.launch {
            val account = accounts.get(draft.accountId)
            // Until it's gone it's a draft: also when MailCtrl is ended halfway.
            runCatching { drafts.save(draft) }
            val ok = try {
                if (account == null) throw IllegalStateException(str(R.string.error_no_account))
                if (draft.encrypt || draft.sign || account.autocrypt) pgpKeys.load()
                if (draft.smime) smimeCerts.load()
                // Checked before the attachments are read: a missing key or certificate stops it straight away.
                val protection = if (draft.smime) null else pgp.outgoing(account, draft, signer)
                val smimeProtection = smime.outgoing(account, draft)
                val files = attachments()
                val options = settings.current()
                val out =
                    OutgoingMessage(
                        to = draft.to,
                        cc = draft.cc,
                        bcc = draft.bcc,
                        subject = draft.subject,
                        body = draft.body,
                        attachments = files,
                        inReplyTo = draft.inReplyTo,
                        references = draft.references,
                        pgp = protection,
                        smime = smimeProtection,
                        // The key in an Autocrypt header is for the account's own address, not for an identity.
                        autocrypt = if (account.sender(draft.from).email.equals(account.email, ignoreCase = true)) pgp.autocryptHeader(account) else null,
                        from = draft.from,
                        protectSubject = options.encryptSubject,
                    )
                // Put together now (signed or encrypted now) and kept encrypted on the phone until it's gone. Sent
                // later, or held for the Undo seconds: Android's WorkManager sends it at its time.
                val now = System.currentTimeMillis()
                val at = sendAt ?: (now + options.undoSend * 1000L)
                val raw = mail.prepare(draft.accountId, out)
                // It can't be kept on this phone: then nothing could tell whether it went out when MailCtrl is ended.
                if (!outbox.add(OutboxItem(draft.id, draft.accountId, draft, at, now, undo = sendAt == null), raw)) {
                    throw IllegalStateException(str(if (sendAt != null) R.string.later_cant_keep else R.string.send_cant_keep))
                }
                // It waits to be sent from here on: a draft that can't be removed doesn't change that.
                runCatching { drafts.delete(draft.id) }
                if (sendAt == null && options.undoSend == 0) {
                    sendWaiting(draft.id)
                } else {
                    LaterWork.send(context, draft.id, at)
                    if (sendAt == null) {
                        pendingUndo.value = PendingUndo(draft.id, draft.accountId, at)
                    } else {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(context, str(R.string.later_scheduled, fullTime(context, at)), Toast.LENGTH_LONG).show()
                        }
                    }
                }
                true
            } catch (e: Throwable) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val reason = e.friendlyMessage()
                val kept = runCatching { drafts.save(draft) }.getOrDefault(false)
                if (account != null) notifier.sendFailed(account, draft.subject, reason, settings.current().notificationContentFor(vault.enabled))
                withContext(Dispatchers.Main) {
                    say(str(if (kept) R.string.send_failed else R.string.send_failed_unsaved, reason))
                }
                false
            } finally {
                draftFiles.release(draft.id)
            }
            tidyFiles()
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    private companion object {
        /** After this, a message that was being sent when MailCtrl was ended is looked at by WorkManager. */
        const val TAKE_OVER_MS = 60_000L
    }
}

val Context.container: AppContainer
    get() = (applicationContext as MailCtrlApp).container
