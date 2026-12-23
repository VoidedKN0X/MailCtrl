package com.vknxworks.mailctrl.data.lock

import android.app.ActivityManager
import android.content.Context
import android.widget.Toast
import com.vknxworks.mailctrl.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Where a reset is written down while it runs; [LockVault] on the phone, a pretend one in the tests. */
interface ResetNote {
    /** What the reset that started and didn't finish was doing, or null. */
    val unfinishedReset: String?
    /** On disk when this returns. */
    fun startReset(what: String)
    /** Nothing was erased that the lock can't still protect: the lock stays on. */
    fun cancelReset()
    /** Lock and note go in one write. */
    fun disable()
}

/**
 * "Forgot PIN?" from start to end. It is written down before anything goes, and the lock comes off last, so an app
 * that is killed halfway never leaves something without its lock: the next start finishes the job first and shows
 * nothing until then.
 */
object LockReset {
    /** The phone's owner was confirmed: only what can't stay without the PIN goes. */
    const val KEEP = "keep"
    /** Nobody was confirmed: everything the app keeps goes. */
    const val ERASE = "erase"

    /**
     * Runs the reset, to the end once started. [clear] removes what has to go (for everything but [ERASE]),
     * [eraseAll] has Android clear the app's storage and close it. False when it failed: the lock is still on.
     */
    suspend fun run(note: ResetNote, what: String, eraseAll: () -> Boolean, clear: suspend () -> Unit): Boolean =
        withContext(NonCancellable) {
            try {
                note.startReset(what)
                if (what == ERASE) {
                    if (!eraseAll()) error("not erased")
                    // Android closes the app now; the note stays until its storage is gone.
                } else {
                    clear()
                    note.disable()
                }
                true
            } catch (e: Exception) {
                note.cancelReset()
                false
            }
        }

    /**
     * Has Android clear the app's storage, its keys included, and close it. The system does the erasing, so it
     * can't stop halfway or leave a file behind. False when Android refused; nothing was erased then.
     */
    fun eraseApp(context: Context): Boolean =
        runCatching { context.getSystemService(ActivityManager::class.java)?.clearApplicationUserData() == true }.getOrDefault(false)

    suspend fun tellFailed(context: Context) = withContext(Dispatchers.Main) {
        Toast.makeText(context, R.string.lock_erase_failed, Toast.LENGTH_LONG).show()
    }
}
