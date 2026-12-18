package com.vknxworks.mailctrl.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle

/**
 * Copies a secret (a key, a token, an address that works like a password). The copy is marked as sensitive, so
 * Android hides it in the clipboard preview and in keyboards' clipboard suggestions, and it is taken off the
 * clipboard again after a minute, unless something else was copied since.
 */
object SecretClipboard {
    private const val LABEL = "MailCtrl secret"
    const val CLEAR_AFTER_MS = 60_000L
    private val handler = Handler(Looper.getMainLooper())
    private var clearTask: Runnable? = null

    fun copy(context: Context, text: String) {
        val cm = context.applicationContext.getSystemService(ClipboardManager::class.java) ?: return
        val clip = ClipData.newPlainText(LABEL, text)
        clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        runCatching { cm.setPrimaryClip(clip) }
        clearTask?.let(handler::removeCallbacks)
        val task = Runnable {
            clearTask = null
            // When the app isn't on screen Android doesn't let it look at the clipboard: then it's cleared all the
            // same (the secret is the likeliest thing on it).
            runCatching {
                val desc = cm.primaryClipDescription
                if (desc == null || desc.label == LABEL) cm.clearPrimaryClip()
            }
        }
        clearTask = task
        handler.postDelayed(task, CLEAR_AFTER_MS)
    }
}
