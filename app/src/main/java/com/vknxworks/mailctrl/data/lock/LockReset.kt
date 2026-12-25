package com.vknxworks.mailctrl.data.lock

import android.app.NotificationManager
import android.app.job.JobScheduler
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.widget.Toast
import com.vknxworks.mailctrl.R
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import java.security.KeyStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** Where a reset is written down while it runs; [LockVault] on the phone, a pretend one in the tests. */
interface ResetNote {
    /** What the reset that started and didn't finish was doing, or null. */
    val unfinishedReset: String?
    /** On disk when this returns; throws when it couldn't be written. */
    fun startReset(what: String)
    /** The reset didn't work out: the lock stays on. */
    fun cancelReset()
    /** Lock and note go in one write; throws when that can't be saved. */
    fun disable()
}

/**
 * "Forgot PIN?" from start to end. It is written down before anything goes, and the lock comes off last, so an app
 * that is killed halfway never leaves something without its lock: the next start finishes the job first and shows
 * nothing until then.
 */
object LockReset {
    /** The names [LockVault] is made with. */
    const val ALIAS = "mailctrl"
    private const val PREFS = "app_lock_vault"

    /** The phone's owner was confirmed: only what can't stay without the PIN goes. */
    const val KEEP = "keep"
    /** Nobody was confirmed: everything the app keeps goes. */
    const val ERASE = "erase"

    /** This start couldn't finish erasing: said once the app is up. */
    @Volatile
    private var failed = false

    /**
     * Runs a [KEEP] reset, to the end once started. [clear] removes what has to go, and throws when it isn't gone from the
     * disk. False when it failed: the lock is still on.
     */
    suspend fun run(note: ResetNote, clear: suspend () -> Unit): Boolean =
        withContext(NonCancellable) {
            try {
                note.startReset(KEEP)
                clear()
                note.disable()
                true
            } catch (e: Exception) {
                note.cancelReset()
                false
            }
        }

    /**
     * Starts an [ERASE]: writes it down and has the app start again with [restart], so nothing that is in memory can
     * write itself back. That start erases, before anything is loaded ([finish]).
     */
    fun startErasing(note: ResetNote, restart: () -> Unit): Boolean {
        try {
            note.startReset(ERASE)
        } catch (e: Exception) {
            note.cancelReset()
            return false
        }
        restart()
        return true
    }

    /** Ends this process and opens the app again. */
    fun restart(context: Context) {
        runCatching {
            val main = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
            if (main != null) context.startActivity(Intent.makeRestartActivityTask(main))
        }
        Runtime.getRuntime().exit(0)
    }

    /** First thing in every start (from the application's `attachBaseContext`): does the erasing that was asked for. */
    fun finish(base: Context) {
        // There is no application yet.
        val context = object : ContextWrapper(base) {
            override fun getApplicationContext(): Context = this
        }
        if (TwicePrefs.lock(context, PREFS, "pin_wrapped_key").getString("reset", null) != ERASE) return
        failed = !finish(LockVault(context, ALIAS)) {
            // What Android keeps for the app outside its folders.
            runCatching { context.getSystemService(JobScheduler::class.java).cancelInAllNamespaces() }
            runCatching { context.getSystemService(NotificationManager::class.java).cancelAll() }
            val outside = runCatching { (context.getExternalFilesDirs(null) + context.externalCacheDirs).filterNotNull() }.getOrDefault(emptyList())
            erase(listOf(context.dataDir) + outside, keep = setOf("lib") + TwicePrefs.places(PREFS)).also { gone -> if (gone) forgetKeys() }
        }
    }

    /** Erased first, and the lock and the note go last. False: the lock is still on. */
    internal fun finish(note: ResetNote, erase: () -> Boolean): Boolean = try {
        if (!erase()) error("not erased")
        note.disable()
        true
    } catch (e: Exception) {
        note.cancelReset()
        false
    }

    /** The keys of what was erased. The lock's own go with the lock. */
    private fun forgetKeys() {
        runCatching {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            store.aliases().toList().filterNot { it.startsWith("${ALIAS}_lock_") }.forEach { runCatching { store.deleteEntry(it) } }
        }
    }

    /** Deletes everything in [roots] except [keep] (paths inside a root). True when nothing else is left. */
    internal fun erase(roots: List<File>, keep: Set<String>): Boolean = roots.all { root ->
        val kept = keep.map { File(root, it) }
        fun clear(dir: File): Boolean = dir.listFiles().orEmpty().map { f ->
            when {
                f in kept -> true
                // A link goes, never what it points to.
                f.isDirectory && !Files.isSymbolicLink(f.toPath()) ->
                    clear(f) && (kept.any { it.startsWith(f) } || f.delete() || !f.exists())
                else -> f.delete() || !Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)
            }
        }.all { it }
        clear(root)
    }

    /** The app is up: says so when something couldn't be erased. */
    suspend fun tellIfFailed(context: Context) {
        if (failed) tell(context, R.string.lock_erase_failed)
        failed = false
    }

    suspend fun tell(context: Context, text: Int) = withContext(Dispatchers.Main) {
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
    }
}
