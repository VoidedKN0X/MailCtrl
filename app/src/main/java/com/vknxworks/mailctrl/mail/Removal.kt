package com.vknxworks.mailctrl.mail

import com.sun.mail.iap.Argument
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.protocol.BASE64MailboxEncoder
import com.sun.mail.imap.protocol.IMAPProtocol
import com.sun.mail.imap.protocol.IMAPResponse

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
            val now = f.uidValidity
            if (known != 0L && now != known) throw ChangedException()
            known = now
        }
    }

    /**
     * Where messages deleted in [folder] go: the Trash that [look] finds, or null for good, when they're in it already or
     * the server has none. When it can't be found out now, [look] throws, and so does this: nothing is deleted then.
     */
    suspend fun trashFor(folder: String, look: suspend () -> String?): String? = look()?.takeIf { it != folder }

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
            for (s in sets(copy)) p.simpleCommand("UID COPY $s", Argument().apply {
                if (p.supportsUtf8()) writeString(target, Charsets.UTF_8) else writeString(BASE64MailboxEncoder.encode(target))
            })
            remove(p, uids)
        }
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
        } catch (e: OthersMarkedException) {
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
        if (p.uidSearch("DELETED").any { it !in ours }) throw OthersMarkedException()
    }

    private fun IMAPProtocol.uidSearch(what: String): List<Long> {
        val r = command("UID SEARCH $what", null)
        val found = r.filterIsInstance<IMAPResponse>().filter { it.keyEquals("SEARCH") }.flatMap { s ->
            generateSequence { s.readLong().takeIf { it != -1L } }.toList()
        }
        notifyResponseHandlers(r)
        handleResult(r.last())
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
