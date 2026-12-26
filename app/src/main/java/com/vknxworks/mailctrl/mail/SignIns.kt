package com.vknxworks.mailctrl.mail

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Which saved sign-ins the server refused. Many servers block somebody after a few wrong tries, so no timer, tab or
 * background check sends a refused one again by itself: it fails here, with the same error, without a request. That ends
 * with a sign-in saved anew ([savedAnew]), and one request may ask again after a tap on Retry ([tryAgain]) or when the app
 * is opened ([newStart]). Everything else waits for the answer to that one.
 *
 * Kept on the phone (only the app's own IDs), because Android starts the background checks in a new process each time.
 */
class SignIns(
    private val load: () -> Set<String> = { emptySet() },
    private val save: (Set<String>) -> Unit = {},
) {
    private val refused by lazy { load().toMutableSet() }
    private val tries = mutableSetOf<String>()
    private val changes = mutableMapOf<String, Int>()
    private val gates = mutableMapOf<String, Mutex>()

    /** A sign-in that had been refused works after all; with the ID it was saved under. */
    @Volatile
    var onAccepted: (String) -> Unit = {}

    /** The next request may send the refused sign-in once more. */
    @Synchronized
    fun tryAgain(id: String) {
        if (id in refused) tries += id
    }

    /** The app was opened: each refused sign-in may be sent once more. */
    @Synchronized
    fun newStart() {
        tries += refused
    }

    /** Another sign-in was saved, or the server was removed. */
    @Synchronized
    fun savedAnew(id: String) {
        changes[id] = changesOf(id) + 1
        tries -= id
        if (refused.remove(id)) save(refused.toSet())
    }

    /** The sign-in saved for [id] now, for one client. What an older client hears about an older sign-in doesn't count. */
    fun of(id: String) = SignIn(id, synchronized(this) { changesOf(id) })

    private fun changesOf(id: String) = changes[id] ?: 0

    @Synchronized
    private fun takeTry(id: String) = tries.remove(id)

    @Synchronized
    private fun gate(id: String) = gates.getOrPut(id) { Mutex() }

    inner class SignIn internal constructor(private val id: String, private val madeAt: Int) {
        /** Whether it was refused and nothing may send it now. */
        val isRefused: Boolean get() = synchronized(this@SignIns) { marked() && id !in tries }

        /** The same for something that must not be the one that asks again, such as the connection that waits for new mail. */
        val waits: Boolean get() = marked()

        /**
         * Runs [request], which sends the sign-in. Refused before: throws [refusal] without running it, unless this is the
         * one that may ask again. Never something that [writes]: that waits for the answer to a request that only reads.
         */
        suspend fun <T> send(refusal: () -> Exception, isRefusal: (Exception) -> Boolean, writes: Boolean = false, request: suspend () -> T): T {
            if (!marked()) return judged(isRefusal, again = false, request)
            gate(id).withLock {
                if (marked()) {
                    if (writes || !takeTry(id)) throw refusal()
                    // To its end, also when the page that asked is left: its answer decides for all the others.
                    return withContext(NonCancellable) { judged(isRefusal, again = true, request) }
                }
            }
            return judged(isRefusal, again = false, request)
        }

        private fun marked() = synchronized(this@SignIns) { madeAt == changesOf(id) && id in refused }

        private suspend fun <T> judged(isRefusal: (Exception) -> Boolean, again: Boolean, request: suspend () -> T): T {
            val answer = try {
                request()
            } catch (e: Exception) {
                if (isRefusal(e)) refused() else if (again) tryAgain(id) // No answer about the sign-in: it may still ask.
                throw e
            }
            if (again) accepted()
            return answer
        }

        /** The server said no to it. */
        fun refused() = synchronized(this@SignIns) {
            if (madeAt == changesOf(id) && refused.add(id)) save(refused.toSet())
        }

        private fun accepted() {
            val was = synchronized(this@SignIns) {
                (madeAt == changesOf(id) && refused.remove(id)).also { if (it) save(refused.toSet()) }
            }
            if (was) onAccepted(id)
        }
    }

    companion object {
        const val PREFS = "refused_sign_ins"
        const val KEY = "ids"
    }
}
