package com.vknxworks.mailctrl.mail

import com.sun.mail.iap.Argument
import com.sun.mail.iap.CommandFailedException
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import com.sun.mail.imap.protocol.BASE64MailboxEncoder
import com.sun.mail.imap.protocol.IMAPProtocol
import com.sun.mail.imap.protocol.IMAPResponse
import javax.mail.MessagingException

/**
 * Deleting for good, and moving on a server that can only copy and delete: exactly the messages it was asked for, by
 * number (UID), also when it's done again after a broken connection. No Android code, so it's tested on the computer.
 */
object Removal {
    /** The folder isn't the one it was: made anew, so the numbers mean other messages. */
    class ChangedException : Exception("folder made anew")

    /** Another app marked other messages as deleted, and this server can't leave those out. */
    class OthersMarkedException : Exception("others are marked as deleted")

    /** The numbering that message numbers belong to (0: not known until the first try). */
    class Numbers(private var known: Long) {
        fun check(f: IMAPFolder) {
            val now = numbering(f, known)
            if (known != 0L && now != known) throw ChangedException()
            known = now
        }
    }

    /**
     * The numbering of [f]. Missing from the server's answer although it was given before ([known]): that says nothing
     * about the folder, and isn't taken for a new numbering.
     */
    fun numbering(f: IMAPFolder, known: Long): Long = f.uidValidity.also { if (it <= 0 && known > 0) throw IncompleteException() }

    /**
     * The Trash that messages deleted in [folder] go to, as [look] finds it. Without one (or when they turn out to be in it)
     * this throws: deleting never becomes deleting for good by itself, whatever the server's list says or leaves out.
     */
    suspend fun trashFor(folder: String, look: suspend () -> String?): String = look()?.takeIf { it != folder } ?: throw NoTrashException()

    /** Every folder. An account always has an inbox: a list without it isn't whole, and what else is missing means nothing. */
    fun list(store: IMAPStore): List<IMAPFolder> = store.defaultFolder.list("*").filterIsInstance<IMAPFolder>()
        .also { all -> if (all.none { it.fullName.equals("INBOX", ignoreCase = true) }) throw IncompleteException() }

    /** Whether the server has [folder], asked by its name. No folder may be open. Throws when it can't be asked. */
    fun there(store: IMAPStore, folder: String): Boolean {
        val st = try {
            (store.getFolder(folder) as IMAPFolder).doCommand(IMAPFolder.ProtocolCommand { p -> p.status(folder, arrayOf("MESSAGES")) })
        } catch (e: MessagingException) {
            if (e.nextException is CommandFailedException) return false
            throw e
        }
        if (st == null) throw IncompleteException()
        return true
    }

    /**
     * The folder that has a role after the server's list was read: [listed], or else the one that was [known], when the
     * server still has it by name ([there]) and only the list leaves it out.
     */
    fun role(listed: String?, known: String?, there: (String) -> Boolean): String? = listed ?: known?.takeIf(there)

    /** Which of [uids] the server still has: asked by number before messages missing from an answer count as gone. */
    fun present(f: IMAPFolder, uids: Collection<Long>): Set<Long> =
        if (uids.isEmpty()) emptySet() else f.ask { p -> sets(uids).flatMap { p.uidSearch("UID $it") }.toSet() }

    /** What was in a folder when it was asked to be emptied. */
    class Noted {
        internal val numbers = Numbers(0)
        internal var uids: List<Long>? = null
    }

    /**
     * Deletes what is in [f] for good. What that is, is noted the first time; a second try, on a new connection, deletes
     * only those, so mail that came in meanwhile stays.
     */
    fun empty(f: IMAPFolder, noted: Noted) {
        noted.numbers.check(f)
        val uids = noted.uids ?: f.ask { p ->
            p.noop()
            p.uidSearch("ALL")
        }.also { noted.uids = it }
        remove(f, uids)
    }

    /** Deletes [uids] from [f] for good, and nothing else. */
    fun remove(f: IMAPFolder, uids: Collection<Long>) {
        if (uids.isEmpty()) return
        f.ask { p -> remove(p, uids) }
    }

    /** Moves [uids] to [target] by copying ([copy]: those that aren't there yet) and deleting. */
    fun move(f: IMAPFolder, uids: Collection<Long>, copy: Collection<Long>, target: String) {
        if (uids.isEmpty()) return
        f.ask { p ->
            mayRemove(p, uids)
            val done = uids.toHashSet().apply { removeAll(copy.toSet()) }
            for (s in sets(copy)) {
                val r = p.command("UID COPY $s", Argument().apply {
                    if (p.supportsUtf8()) writeString(target, Charsets.UTF_8) else writeString(BASE64MailboxEncoder.encode(target))
                })
                p.notifyResponseHandlers(r)
                p.handleResult(r.last())
                val asked = copy.filter { within(s, it) }
                // A server that names what it copied (UIDPLUS): only those go. Without that, its OK is for all of them.
                val named = copied(r.last().toString())
                done += if (named == null) asked else asked.filter { u -> within(named, u) }
            }
            if (done.isNotEmpty()) remove(p, done)
            if (done.size < uids.toSet().size) throw IncompleteException()
        }
    }

    /** The numbers in "[COPYUID 5 3:4,9 100:102]" that were copied, or null when the server doesn't say. */
    internal fun copied(said: String): String? = Regex("\\[COPYUID \\d+ ([\\d:,]+) [\\d:,]+]", RegexOption.IGNORE_CASE).find(said)?.groupValues?.get(1)

    private fun within(set: String, uid: Long): Boolean = set.split(',').any { p ->
        val a = p.substringBefore(':').toLongOrNull() ?: return@any false
        val b = p.substringAfter(':', "$a").toLongOrNull() ?: return@any false
        uid in minOf(a, b)..maxOf(a, b)
    }

    private fun remove(p: IMAPProtocol, uids: Collection<Long>) {
        mayRemove(p, uids)
        val sets = sets(uids)
        for (s in sets) p.simpleCommand("UID STORE $s +FLAGS.SILENT (\\Deleted)", null)
        if (p.hasCapability("UIDPLUS")) {
            for (s in sets) p.simpleCommand("UID EXPUNGE $s", null)
            return
        }
        // Once more, right before: something else may have been marked meanwhile.
        try {
            mayRemove(p, uids)
        } catch (e: Exception) {
            if (e !is OthersMarkedException && e !is IncompleteException) throw e
            for (s in sets) runCatching { p.simpleCommand("UID STORE $s -FLAGS.SILENT (\\Deleted)", null) }
            throw e
        }
        p.simpleCommand("EXPUNGE", null)
    }

    /** Without UIDPLUS a server only knows "delete everything that is marked", so nothing else may be marked. */
    private fun mayRemove(p: IMAPProtocol, uids: Collection<Long>) {
        if (p.hasCapability("UIDPLUS")) return
        // First what changed since the last command.
        p.noop()
        val ours = uids.toHashSet()
        if (p.uidSearch("DELETED", must = true).any { it !in ours }) throw OthersMarkedException()
    }

    /** [must]: an answer without a list isn't taken for "none". */
    private fun IMAPProtocol.uidSearch(what: String, must: Boolean = false): List<Long> {
        val r = command("UID SEARCH $what", null)
        val found = r.filterIsInstance<IMAPResponse>().filter { it.keyEquals("SEARCH") }.flatMap { s ->
            generateSequence { s.readLong().takeIf { it != -1L } }.toList()
        }
        notifyResponseHandlers(r)
        handleResult(r.last())
        if (must && r.none { it is IMAPResponse && it.keyEquals("SEARCH") }) throw IncompleteException()
        return found
    }

    /** [block] on the folder's connection. What isn't a mail error of its own passes through as it is. */
    private fun <T> IMAPFolder.ask(block: (IMAPProtocol) -> T): T {
        var result: Result<T>? = null
        doCommand(IMAPFolder.ProtocolCommand { p ->
            result = try {
                Result.success(block(p))
            } catch (e: OthersMarkedException) {
                Result.failure(e)
            } catch (e: IncompleteException) {
                Result.failure(e)
            }
            null
        })
        return result!!.getOrThrow()
    }

    /** Message numbers as a server takes them ("3:5,9"), in pieces: a command line of about 8000 characters is safe. */
    fun sets(uids: Collection<Long>): List<String> {
        val all = uids.distinct().sorted()
        val done = mutableListOf<String>()
        val now = StringBuilder()
        var i = 0
        while (i < all.size) {
            val start = i
            while (i + 1 < all.size && all[i + 1] == all[i] + 1) i++
            if (now.length > 7000) {
                done += now.toString()
                now.clear()
            }
            if (now.isNotEmpty()) now.append(',')
            now.append(all[start])
            if (i > start) now.append(':').append(all[i])
            i++
        }
        if (now.isNotEmpty()) done += now.toString()
        return done
    }
}
