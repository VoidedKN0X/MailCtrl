package com.vknxworks.mailctrl.data.local

import com.vknxworks.mailctrl.data.crypto.DataKeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/** Something done to messages of a folder. */
@Serializable
data class Change(
    val accountId: String,
    val folder: String,
    /** The folder's numbering the numbers belong to. Renumbered since: they mean other messages now. */
    val validity: Long,
    val uids: List<Long>,
    val what: What,
    /** Where to, for [What.MOVE]. */
    val target: String? = null,
) {
    /** [DELETE]: to Trash, never anything else. [DELETE_FOR_GOOD]: from Trash, or after you were asked about these. */
    enum class What { SEEN, UNSEEN, FLAGGED, UNFLAGGED, ANSWERED, MOVE, DELETE, DELETE_FOR_GOOD }

    /** The messages are gone from their folder once it's done. */
    val leaves: Boolean get() = what == What.MOVE || what == What.DELETE || what == What.DELETE_FOR_GOOD

    /** What this undoes or repeats: of read and unread (starred and not) only the last one done counts. */
    private val same: List<What> get() = when (what) {
        What.SEEN, What.UNSEEN -> listOf(What.SEEN, What.UNSEEN)
        What.FLAGGED, What.UNFLAGGED -> listOf(What.FLAGGED, What.UNFLAGGED)
        else -> emptyList()
    }

    /** [list] with this done after it. */
    fun after(list: List<Change>): List<Change> = list.mapNotNull { c ->
        when {
            c == this -> null
            c.what !in same || c.accountId != accountId || c.folder != folder || c.validity != validity -> c
            else -> c.copy(uids = c.uids - uids.toSet()).takeIf { it.uids.isNotEmpty() }
        }
    } + this
}

/**
 * What you did to mail without a connection: kept encrypted on the phone ([SealedJsonFile]) and done on the server as
 * soon as it can be reached, before a list is brought up to date. Every one of these can be done twice without harm
 * (message numbers are never used again), so one whose answer never came is simply done again.
 *
 * A list that can't be opened stays on storage and isn't used again when it opens later: by then you have seen the mail
 * as it is on the server.
 */
class PendingChanges(private val dir: File, private val key: DataKeyStore) {
    private fun open() = SealedJsonFile(File(dir, "pending.bin"), key, ListSerializer(Change.serializer()), emptyList())

    private val file = open()

    suspend fun all(): List<Change> = withContext(Dispatchers.IO) { file.read() }

    suspend fun of(accountId: String): List<Change> = all().filter { it.accountId == accountId }

    /** Keeps [c] for later. False when that isn't possible on this phone, or the folder's numbering isn't known. */
    suspend fun add(c: Change): Boolean = withContext(Dispatchers.IO) {
        if (c.validity == 0L || c.uids.isEmpty()) return@withContext false
        // Only counts when it's really on storage now.
        file.save { list -> c.after(list).takeLast(MAX) } && c in open().read()
    }

    suspend fun done(c: Change) = withContext(Dispatchers.IO) { file.update { it - c }; Unit }

    suspend fun forgetAccount(accountId: String) = withContext(Dispatchers.IO) {
        file.update { list -> list.filterNot { it.accountId == accountId } }
        Unit
    }

    /** The messages of a folder that are gone from it once the changes are done. */
    suspend fun leaving(accountId: String, folder: String): Set<Long> =
        of(accountId).filter { it.folder == folder && it.leaves }.flatMap { it.uids }.toSet()

    private companion object {
        /** Changes kept at most; without a connection for that long, the oldest are forgotten. */
        const val MAX = 1000
    }
}
