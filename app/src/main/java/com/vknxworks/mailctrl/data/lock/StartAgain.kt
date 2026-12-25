package com.vknxworks.mailctrl.data.lock

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import java.io.File

/**
 * For [LockVault], when the lock's record could only be read after the app had started (see [TwicePrefs.reload]) and says
 * something that has to be known at a start: there is no lock, or a reset was cut off and must be finished. The app ends
 * and opens again, so there is only the one way of starting. Nothing was open or shown until then. Not while the app has a
 * service in the foreground: an alarm that rings, a call or a mail on its way would end with it.
 * (The same file in every Ctrl app: only the package name differs.)
 */
internal object StartAgain {
    private const val MARK = "lock_started_again"
    private const val PAUSE_MS = 60_000L

    /** False: it wasn't done, because it was done just before or something is running. Otherwise it doesn't return. Replaced in the tests. */
    var now: (Context) -> Boolean = { context ->
        may(File(context.noBackupFilesDir, MARK), System.currentTimeMillis(), running(context)).also { if (it) end(context) }
    }

    /** Not twice in a minute: a phone that can never read the record at the start would go round in circles. */
    fun may(mark: File, now: Long, running: Boolean): Boolean {
        if (running) return false
        val last = runCatching { mark.readText().toLong() }.getOrNull()
        if (last != null && now - last in 0 until PAUSE_MS) return false
        return runCatching { mark.parentFile?.mkdirs(); mark.writeText("$now") }.isSuccess
    }

    /** Android only tells an app about its own services. When it doesn't answer, something may be running. */
    private fun running(context: Context): Boolean = runCatching {
        @Suppress("DEPRECATION")
        context.getSystemService(ActivityManager::class.java).getRunningServices(Int.MAX_VALUE).any { it.foreground }
    }.getOrDefault(true)

    private fun end(context: Context) {
        runCatching {
            val main = context.packageManager.getLaunchIntentForPackage(context.packageName)?.component
            if (main != null) context.startActivity(Intent.makeRestartActivityTask(main))
        }
        Runtime.getRuntime().exit(0)
    }
}
