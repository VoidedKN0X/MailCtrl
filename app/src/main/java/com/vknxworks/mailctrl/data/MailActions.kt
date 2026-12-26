package com.vknxworks.mailctrl.data

import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.str
import com.vknxworks.mailctrl.data.accounts.AccountStore
import com.vknxworks.mailctrl.data.cache.MailCache
import com.vknxworks.mailctrl.data.local.Change
import com.vknxworks.mailctrl.data.local.PendingChanges
import com.vknxworks.mailctrl.mail.AuthException
import com.vknxworks.mailctrl.mail.FolderInfo
import com.vknxworks.mailctrl.mail.FolderRules
import com.vknxworks.mailctrl.mail.Handover
import com.vknxworks.mailctrl.mail.IncompleteException
import com.vknxworks.mailctrl.mail.LockedException
import com.vknxworks.mailctrl.mail.MailClient
import com.vknxworks.mailctrl.mail.MailException
import com.vknxworks.mailctrl.mail.MessageHeader
import com.vknxworks.mailctrl.mail.NoTrashException
import com.vknxworks.mailctrl.mail.PasswordNeededException
import com.vknxworks.mailctrl.mail.RenumberedException
import com.vknxworks.mailctrl.mail.UntrustedCertificateException
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import javax.mail.Flags

/**
 * Everything you do to mail, on the server and in the list on the phone. Changes show straight away; when the
 * server refuses, the folder is read again so the list shows the truth.
 */
class MailActions(
    private val mail: MailClient,
    private val cache: MailCache,
    private val accounts: AccountStore,
    /** For reading ahead, which outlives the screen that started it. */
    private val scope: CoroutineScope,
    private val pending: PendingChanges,
    /** Something waits for a connection ([catchUpAll] does it). */
    private val onWaiting: () -> Unit,
    /** The server refused something that was done without a connection. */
    private val onRefused: () -> Unit = {},
    /** So many messages you deleted are back in their list: the account has no Trash. */
    private val onCameBack: (Int) -> Unit = {},
) {
    /** When each folder (and each account's folder list) was last brought up to date, on the phone's clock. */
    private val refreshed = ConcurrentHashMap<String, Long>()

    private fun stamp(key: String) {
        refreshed[key] = SystemClock.elapsedRealtime()
    }

    /** Whether [key] was brought up to date less than [maxAgeMs] ago. */
    private fun fresh(key: String, maxAgeMs: Long): Boolean =
        refreshed[key]?.let { SystemClock.elapsedRealtime() - it < maxAgeMs } == true

    /** Whether a folder's list was refreshed less than [maxAgeMs] ago (switching back to a tab doesn't refresh again). */
    fun isFresh(accountId: String, folder: String, maxAgeMs: Long = RECENT_MS): Boolean = fresh("$accountId|$folder", maxAgeMs)

    fun foldersFresh(accountId: String, maxAgeMs: Long = FOLDERS_RECENT_MS): Boolean = fresh("$accountId|folders", maxAgeMs)

    /** Brings a folder's list up to date with the server, downloading only what changed. */
    suspend fun refresh(accountId: String, folder: String) {
        catchUp(accountId)
        val known = if (cache.hasUnreadable(accountId, folder)) null else cache.known(accountId, folder, SYNC_WINDOW)
        val sync = mail.sync(accountId, folder, known, PAGE)
        // What was done meanwhile without the server knowing yet isn't undone in the list.
        val leaving = pending.leaving(accountId, folder)
        cache.applySync(accountId, folder, if (leaving.isEmpty()) sync else sync.copy(fresh = sync.fresh.filterNot { it.uid in leaving }))
        stamp("$accountId|$folder")
        if (mail.keepsCopies || folder == INBOX) readAhead(accountId, folder)
    }

    /**
     * Downloads messages ahead in the background, so they open without waiting. With copies kept on the phone:
     * the newest [AHEAD] of the folder (as Thunderbird does with every folder it syncs). Otherwise only the newest
     * few unread ones of the inbox, into memory. They stay unread, and nothing from the internet is loaded.
     */
    private fun readAhead(accountId: String, folder: String) {
        scope.launch {
            runCatching {
                // Only the few that are wanted are read from the list, not the whole folder.
                val wanted = if (mail.keepsCopies) cache.newest(accountId, folder, AHEAD) else cache.newest(accountId, folder, READ_AHEAD, unreadOnly = true)
                mail.prefetch(accountId, folder, wanted)
            }
        }
    }

    /**
     * Refreshes the inboxes of [accountIds] at once, skipping those refreshed less than [maxAgeMs] ago (0: all of
     * them). Returns the problems, per account.
     */
    suspend fun refreshInboxes(accountIds: List<String>, maxAgeMs: Long = 0): Map<String, Throwable> = coroutineScope {
        accountIds.filter { maxAgeMs <= 0 || !isFresh(it, INBOX, maxAgeMs) }
            .map { id -> async { id to runCatching { refresh(id, INBOX) }.exceptionOrNull() } }
            .awaitAll()
            .mapNotNull { (id, e) -> e?.let { id to it } }
            .toMap()
    }

    /** Older messages below what's shown. Returns whether there are more still. */
    suspend fun loadMore(accountId: String, folder: String): Boolean {
        val oldest = cache.oldestUid(accountId, folder) ?: run {
            refresh(accountId, folder)
            return true
        }
        val page = mail.messages(accountId, folder, count = PAGE, beforeUid = oldest)
        cache.putOlder(page.headers)
        if (mail.keepsCopies) scope.launch { runCatching { mail.prefetch(accountId, folder, page.headers) } }
        return page.hasMore
    }

    suspend fun refreshFolders(accountId: String): List<FolderInfo> {
        val list = mail.folders(accountId)
        cache.putFolders(accountId, list)
        stamp("$accountId|folders")
        return list
    }

    suspend fun createFolder(accountId: String, parent: String?, name: String) {
        mail.createFolder(accountId, parent, name)
        refreshFolders(accountId)
    }

    /** What still waits for the server is done first: it's about the folder under the name it has now. */
    suspend fun renameFolder(accountId: String, folder: String, name: String) {
        catchUp(accountId)
        val under = cache.folders(accountId).let { all -> all.filter { f -> f.fullName == folder || all.any { it.fullName == folder && FolderRules.isIn(f, it) } } }
        mail.renameFolder(accountId, folder, name)
        under.forEach { cache.clearFolder(accountId, it.fullName) }
        refreshFolders(accountId)
    }

    suspend fun deleteFolder(accountId: String, folder: String, expected: Int) {
        catchUp(accountId)
        mail.deleteFolder(accountId, folder, expected)
        cache.clearFolder(accountId, folder)
        refreshFolders(accountId)
    }

    private inline fun groups(headers: Collection<MessageHeader>, block: (String, String, List<Long>, List<MessageHeader>) -> Unit) {
        headers.groupBy { it.accountId to it.folder }.forEach { (key, list) -> block(key.first, key.second, list.map { it.uid }, list) }
    }

    private suspend fun onServer(accountId: String, folder: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            runCatching { refresh(accountId, folder) }
            throw e
        }
    }

    private suspend fun validity(accountId: String, folder: String): Long = cache.known(accountId, folder, 1)?.uidValidity ?: 0L

    /** Does [c] on the server. [again]: it may have been (half) done before. */
    private suspend fun onServer(c: Change, again: Boolean) {
        when (c.what) {
            Change.What.SEEN, Change.What.UNSEEN -> mail.setFlag(c.accountId, c.folder, c.uids, Flags.Flag.SEEN, c.what == Change.What.SEEN, c.validity)
            Change.What.FLAGGED, Change.What.UNFLAGGED -> mail.setFlag(c.accountId, c.folder, c.uids, Flags.Flag.FLAGGED, c.what == Change.What.FLAGGED, c.validity)
            Change.What.ANSWERED -> mail.setFlag(c.accountId, c.folder, c.uids, Flags.Flag.ANSWERED, true, c.validity)
            Change.What.MOVE -> mail.move(c.accountId, c.folder, c.uids, c.target ?: return, c.validity, again)
            Change.What.DELETE -> mail.delete(c.accountId, c.folder, c.uids, c.validity, again)
            Change.What.DELETE_FOR_GOOD -> mail.deleteForGood(c.accountId, c.folder, c.uids, c.validity)
        }
    }

    private val catching = ConcurrentHashMap<String, Mutex>()

    /** Folders with something back in them that you had taken out: the server refused that. */
    private val lookAgain: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /**
     * Does what was done without a connection, in the order it was done. Throws when the server still can't be
     * reached. What it refuses goes back in the list as it is on the server, and you're told; so does what you deleted
     * when the account has no Trash. When only part of an answer came, that one waits and the others go on.
     */
    private suspend fun catchUp(accountId: String) {
        if (pending.of(accountId).isEmpty()) return
        catching.getOrPut(accountId) { Mutex() }.withLock {
            var back = 0
            try {
                for (c in pending.of(accountId)) {
                    try {
                        onServer(c, again = true)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (later(e)) throw e
                        if (e is IncompleteException) continue
                        if (e !is RenumberedException) {
                            // Only dropped after that: MailCtrl ended now, it's asked (and refused) again at the next start.
                            val no = runCatching { putBack(c) }.exceptionOrNull()
                            if (no is IncompleteException) continue
                            if (no != null && (no is CancellationException || later(no))) throw no
                            lookAgain += c.accountId + "|" + c.folder
                            if (e is NoTrashException) back += c.uids.size else onRefused()
                        }
                    }
                    pending.done(c)
                }
            } finally {
                if (back > 0) onCameBack(back)
            }
        }
    }

    private suspend fun putBack(c: Change) {
        // Unless something done later takes them away all the same.
        val leaving = pending.of(c.accountId).filter { it != c && it.folder == c.folder && it.leaves }.flatMap { it.uids }.toSet()
        val oldest = cache.oldestUid(c.accountId, c.folder) ?: return
        cache.putOlder(mail.headersAgain(c.accountId, c.folder, c.uids, oldest, c.validity).filterNot { it.uid in leaving })
    }

    /** The server can't be reached, or MailCtrl can't sign in right now: not a refusal of what was asked. */
    private fun later(e: Throwable): Boolean =
        Handover.unreachable(e) || e is LockedException || e is PasswordNeededException || e is AuthException || e is UntrustedCertificateException

    /**
     * Does what waits for every account, for as far as possible. False when it's worth trying again soon: not after a
     * refused sign-in, which is only repeated when you refresh (servers lock an account after too many).
     */
    suspend fun catchUpAll(): Boolean = pending.all().map { it.accountId }.distinct()
        .mapNotNull { runCatching { catchUp(it) }.exceptionOrNull() }.none(Handover::unreachable)

    /** On the server now, or, without a connection, as soon as there is one. The list on the phone shows it already. */
    private suspend fun change(
        accountId: String,
        folder: String,
        uids: List<Long>,
        what: Change.What,
        target: String? = null,
        /** The messages as they were in the list, for when it is refused. */
        before: List<MessageHeader> = emptyList(),
    ) {
        val c = Change(accountId, folder, validity(accountId, folder), uids, what, target)
        try {
            // First what still waits, so everything happens in the order you did it.
            catchUp(accountId)
            onServer(c, again = false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Part of the answer is missing: no reason to say no, or to delete anything. It waits as well.
            if ((Handover.unreachable(e) || e is IncompleteException) && pending.add(c)) {
                onWaiting()
                return
            }
            // Still as it was on the server: shown like that, also when it can't be asked. A refresh corrects the rest.
            runCatching { cache.putOlder(before) }
            // A star or a read mark far down the list isn't compared by a refresh.
            if (!later(e) && !c.leaves) runCatching { putBack(c) }
            runCatching { refresh(accountId, folder) }
            throw e
        }
    }

    suspend fun setSeen(headers: Collection<MessageHeader>, seen: Boolean) = groups(headers) { acc, folder, uids, _ ->
        cache.setFlags(acc, folder, uids, seen = seen)
        change(acc, folder, uids, if (seen) Change.What.SEEN else Change.What.UNSEEN)
    }

    suspend fun setFlagged(headers: Collection<MessageHeader>, flagged: Boolean) = groups(headers) { acc, folder, uids, _ ->
        cache.setFlags(acc, folder, uids, flagged = flagged)
        change(acc, folder, uids, if (flagged) Change.What.FLAGGED else Change.What.UNFLAGGED)
    }

    suspend fun markAnswered(accountId: String, folder: String, uid: Long) {
        cache.setFlags(accountId, folder, listOf(uid), answered = true)
        runCatching { change(accountId, folder, listOf(uid), Change.What.ANSWERED) }
    }

    suspend fun markAllRead(accountId: String, folder: String) {
        val unread = cache.unreadUids(accountId, folder)
        cache.markFolderRead(accountId, folder)
        try {
            catchUp(accountId)
            mail.markAllRead(accountId, folder)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Without a connection: the ones on the phone, which are the ones you saw.
            if (Handover.unreachable(e) && (unread.isEmpty() || pending.add(Change(accountId, folder, validity(accountId, folder), unread, Change.What.SEEN)))) {
                onWaiting()
                return
            }
            runCatching { refresh(accountId, folder) }
            throw e
        }
    }

    /** Hides messages from the list before the server is asked (for Undo). */
    suspend fun hide(headers: Collection<MessageHeader>) = groups(headers) { acc, folder, uids, _ -> cache.remove(acc, folder, uids) }

    /** Puts hidden messages back (Undo). */
    suspend fun unhide(headers: Collection<MessageHeader>) = cache.putOlder(headers.toList())

    /**
     * Deletes messages: to Trash, or for good when you do it in Trash. Returns those that weren't deleted because their
     * account has no Trash: they're back in their list, and only [deleteForGood] (after asking) deletes them.
     */
    suspend fun delete(headers: Collection<MessageHeader>): List<MessageHeader> {
        val left = mutableListOf<MessageHeader>()
        try {
            groups(headers) { acc, folder, uids, list ->
                cache.remove(acc, folder, uids)
                val inTrash = accounts.get(acc)?.trashFolder == folder
                try {
                    change(acc, folder, uids, if (inTrash) Change.What.DELETE_FOR_GOOD else Change.What.DELETE, before = list)
                } catch (_: NoTrashException) {
                    left += list
                }
            }
        } catch (e: Exception) {
            if (left.isNotEmpty()) onCameBack(left.size)
            throw e
        }
        return left
    }

    /** Deletes messages for good, after you were asked about exactly these. */
    suspend fun deleteForGood(headers: Collection<MessageHeader>) = groups(headers) { acc, folder, uids, list ->
        cache.remove(acc, folder, uids)
        change(acc, folder, uids, Change.What.DELETE_FOR_GOOD, before = list)
    }

    /** Whether messages of this account can be archived (it has an Archive or All Mail folder). */
    fun canArchive(accountId: String, folder: String): Boolean {
        val target = accounts.get(accountId)?.archiveFolder ?: return false
        return target != folder
    }

    suspend fun archive(headers: Collection<MessageHeader>) = groups(headers) { acc, folder, uids, list ->
        val target = accounts.get(acc)?.archiveFolder ?: return@groups
        if (target == folder) return@groups
        cache.remove(acc, folder, uids)
        change(acc, folder, uids, Change.What.MOVE, target, list)
    }

    suspend fun move(headers: Collection<MessageHeader>, target: String) = groups(headers) { acc, folder, uids, list ->
        if (target == folder) return@groups
        cache.remove(acc, folder, uids)
        change(acc, folder, uids, Change.What.MOVE, target, list)
    }

    /** Moves to the account's Junk folder. */
    suspend fun junk(headers: Collection<MessageHeader>) = groups(headers) { acc, folder, uids, list ->
        val target = accounts.get(acc)?.junkFolder ?: return@groups
        if (target == folder) return@groups
        cache.remove(acc, folder, uids)
        change(acc, folder, uids, Change.What.MOVE, target, list)
    }

    suspend fun emptyFolder(accountId: String, folder: String) {
        // The server first: until it has agreed, nothing is gone. What you took out of it without a connection goes out
        // before that; when that was refused (also a moment ago, in the background) it's still in there, so you look again.
        onServer(accountId, folder) {
            catchUp(accountId)
            if (lookAgain.remove("$accountId|$folder")) throw MailException(str(R.string.folder_changed))
            mail.emptyFolder(accountId, folder)
        }
        cache.clearFolder(accountId, folder)
        // Mail that came in meanwhile is still there.
        runCatching { refresh(accountId, folder) }
    }

    companion object {
        const val INBOX = "INBOX"
        const val PAGE = 50

        /** How many of a folder's newest messages on the phone are compared in full on every refresh (older ones: still there or not). */
        private const val SYNC_WINDOW = 300

        /** Unread messages read ahead after an inbox refresh. */
        private const val READ_AHEAD = 5

        /** Messages of a folder downloaded ahead and kept on the phone, newest first (Thunderbird keeps 25). */
        private const val AHEAD = 50

        /** Opening a tab again within this time shows what's there without asking the server again. */
        const val RECENT_MS = 30_000L
        const val FOLDERS_RECENT_MS = 120_000L
    }
}
