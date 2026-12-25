package com.vknxworks.mailctrl.data.local

import android.content.SharedPreferences
import com.vknxworks.mailctrl.data.lock.TwicePrefs
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** It couldn't be written on this phone, and nothing changed. */
class NotSavedException : IOException("Not saved")

/**
 * One of the things that can't be fetched again when they're lost (accounts, drafts, keys, certificates), kept twice
 * ([TwicePrefs]). While it can't be read nothing is written and nothing counts as "there is none": [unreadable] says so,
 * and you choose between [tryAgain] and [startOver].
 *
 * Opened when first needed: that reads two files, so off the main thread.
 */
class KeptRecord(
    /** Whether what is in it can be used. If not, it can't be read either. */
    private val usable: (SharedPreferences) -> Boolean = { true },
    open: () -> TwicePrefs,
) {
    val prefs: TwicePrefs by lazy(open)

    private val _unreadable = MutableStateFlow(false)
    /** Known once the record was opened. */
    val unreadable: StateFlow<Boolean> = _unreadable.asStateFlow()

    /** Looks whether it can be read, and tells [unreadable]. */
    fun readable(): Boolean = (!prefs.unreadable && usable(prefs)).also { _unreadable.value = !it }

    /** Nothing is missing, so what isn't in it can be cleaned up. */
    fun complete(): Boolean = readable() && !prefs.hasAside

    /** On the disk when this returns. Throws [NotSavedException] with nothing changed otherwise. */
    @Synchronized
    fun change(edit: SharedPreferences.Editor.() -> Unit) {
        if (!readable()) throw NotSavedException()
        write(edit)
    }

    /**
     * [keys] are gone from the disk when this returns. Throws [NotSavedException] otherwise; they are still there then.
     * What was put aside because it was damaged stays only while something may be missing here that is in it.
     */
    @Synchronized
    fun remove(keys: Collection<String>) {
        if (!readable()) throw NotSavedException()
        if (!prefs.hasAside && !prefs.dropAsides()) throw NotSavedException()
        write { keys.forEach { remove(it) } }
    }

    private fun write(edit: SharedPreferences.Editor.() -> Unit) {
        val before = prefs.all.toMap()
        if (prefs.edit().apply(edit).commit()) return
        // What wasn't saved may not be shown as if it was, or be saved later on.
        val back = prefs.edit().clear()
        before.forEach { (k, v) -> if (v is String) back.putString(k, v) }
        back.commit()
        throw NotSavedException()
    }

    /** "Try again". True when it is there. */
    @Synchronized
    fun tryAgain(): Boolean {
        prefs.reload()
        return readable()
    }

    /**
     * "Start over", your own choice: goes on with nothing, and what can't be read is kept. When it can be read after all
     * it is used instead. [setAside] puts what is there but no use under another name.
     */
    @Synchronized
    fun startOver(setAside: SharedPreferences.Editor.() -> Unit = {}) {
        if (tryAgain()) return
        if (prefs.unreadable) {
            if (!prefs.startNew()) throw NotSavedException()
        } else {
            write(setAside)
        }
        if (!readable()) throw NotSavedException()
    }
}
