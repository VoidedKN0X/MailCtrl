package com.vknxworks.mailctrl.data.local

import com.vknxworks.mailctrl.data.crypto.DataKeyStore
import com.vknxworks.mailctrl.data.crypto.SealedFile
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * A data key to save something new with. When the one there is no longer opens, a new one is made and the old one is
 * kept ([DataKeyStore.startNew]). Null when the phone's secure storage only doesn't answer right now.
 */
fun DataKeyStore.toSave(): ByteArray? =
    runCatching { get(create = true) ?: if (state == DataKeyStore.State.LOST) startNew() else null }.getOrNull()

/** [bytes] opened with the data key, or one from before; null when none of them fits. */
fun DataKeyStore.open(bytes: ByteArray): ByteArray? {
    val now = runCatching { get(create = false) }.getOrNull()
    if (now != null) runCatching { return SealedFile.open(now, bytes) }
    for (key in runCatching { older() }.getOrDefault(emptyList())) runCatching { return SealedFile.open(key, bytes) }
    return null
}

/**
 * One small file of personal data kept on the phone (the senders whose pictures always load, the addresses you
 * have mailed, snoozed messages), encrypted with the app's data key ([SealedFile], AES-256-GCM).
 *
 * Rules that keep it safe:
 * - a file that exists but can't be opened (the key is gone, or the file is damaged) is never overwritten or
 *   deleted: [unreadable] is set, reading gives the empty value, and it's tried again at every later use. When there
 *   is something new to save, the file moves aside under a name of its own (`<name>.unreadable-<time>`) first;
 * - what is aside is tried again at every start and joins the rest once it opens, with [merge]; without [merge] it
 *   just stays there;
 * - without a data key nothing is written at all (the value then lives in memory only), so nothing personal
 *   ever lands on storage unencrypted;
 * - a write replaces the file in one step, after the sealed copy was checked by opening it again. An earlier version
 *   could be left with only the copy it was writing (`<name>.tmp`): that takes the file's place when it opens, and is
 *   never written over when it doesn't.
 *
 * Reading and writing ask the secure hardware for the key the first time: only call this off the main thread.
 */
class SealedJsonFile<T>(
    private val file: File,
    private val key: DataKeyStore,
    private val serializer: KSerializer<T>,
    private val empty: T,
    /** Whether what was moved aside joins again when it opens; without it, [merge] is only for this file itself. */
    private val rejoin: Boolean = true,
    private val merge: ((now: T, older: T) -> T)? = null,
) {
    private val tmp = File(file.path + ".tmp")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private var loaded = false
    private var value: T = empty

    /** The file is there but can't be read (now). */
    @Volatile
    var unreadable: Boolean = false
        private set

    /** Something of before can't be read: this file, or one that was moved aside. */
    val missing: Boolean get() = unreadable || aside().isNotEmpty()

    @Synchronized
    fun read(): T {
        ensureLoaded()
        return value
    }

    /** Changes the value and saves it. Returns the new value, which only lives in memory when it can't be saved. */
    @Synchronized
    fun update(transform: (T) -> T): T {
        ensureLoaded()
        val next = transform(value)
        if (next == value) return value
        value = next
        runCatching { persist() }
        return value
    }

    /** As [update], but false, and nothing changes, when it can't be saved. */
    @Synchronized
    fun save(transform: (T) -> T): Boolean {
        ensureLoaded()
        val before = value
        value = transform(before)
        if (value == before && file.exists() && !unreadable) return true
        return (runCatching { persist() }.getOrDefault(false)).also { if (!it) value = before }
    }

    /** Back to the empty value because you asked for it, what was moved aside included. */
    @Synchronized
    fun clear(): T {
        aside().forEach { it.delete() }
        // Copies an earlier version left behind would come back otherwise.
        file.parentFile?.listFiles().orEmpty().filter { it.name == tmp.name || it.name.startsWith(tmp.name + LEFT) }.forEach { it.delete() }
        file.delete()
        loaded = true
        unreadable = false
        value = empty
        return empty
    }

    private fun aside(): List<File> =
        file.parentFile?.listFiles().orEmpty().filter { it.name.startsWith(file.name + ASIDE) }.sortedByDescending { it.name }

    private fun open(f: File): T? = runCatching {
        key.open(f.readBytes())?.let { json.decodeFromString(serializer, String(it, Charsets.UTF_8)) }
    }.getOrNull()

    private fun ensureLoaded() {
        if (loaded && !unreadable) return
        val first = !loaded
        loaded = true
        val only = if (!file.exists() && tmp.exists()) open(tmp) else null
        if (only != null && !tmp.renameTo(file)) {
            // It can't take the file's place now, but what it holds counts all the same.
            unreadable = false
            value = joined(only)
        } else if (file.exists()) {
            val opened = open(file)
            unreadable = opened == null
            if (opened != null) {
                val now = joined(opened)
                val more = now != opened
                value = now
                // What only lived in memory so far.
                if (more) runCatching { persist() }
            }
        } else {
            unreadable = false
        }
        if (first && !unreadable && rejoin && merge != null) takeBack(merge)
    }

    /** What was in the file, with what only lived in memory so far. */
    private fun joined(older: T): T = if (value == empty) older else merge?.invoke(value, older) ?: older

    private fun takeBack(merge: (T, T) -> T) {
        for (f in aside()) {
            val older = open(f) ?: continue
            val before = value
            value = merge(before, older)
            // The file aside only goes once its contents are saved.
            if (runCatching { persist() }.getOrDefault(false)) f.delete() else value = before
        }
    }

    private fun persist(): Boolean {
        val k = key.toSave() ?: return false
        if (unreadable) {
            // Once more, now that there is a key: it may have been a matter of moments.
            open(file)?.let {
                value = joined(it)
                unreadable = false
            }
        }
        val sealed = SealedFile.sealChecked(k, json.encodeToString(serializer, value).toByteArray(Charsets.UTF_8)) ?: return false
        file.parentFile?.mkdirs()
        if (unreadable) {
            var time = System.currentTimeMillis()
            while (File(file.path + ASIDE + time).exists()) time++
            if (!file.renameTo(File(file.path + ASIDE + time))) return false
            unreadable = false
        }
        if (!file.exists() && tmp.exists()) {
            var time = System.currentTimeMillis()
            while (File(tmp.path + LEFT + time).exists()) time++
            if (!tmp.renameTo(File(tmp.path + LEFT + time))) return false
        }
        try {
            SealedFile.writeAtomic(file, tmp, sealed)
        } catch (e: Exception) {
            // What it holds is still in memory; the file itself is as it was.
            tmp.delete()
            throw e
        }
        return true
    }

    private companion object {
        const val ASIDE = ".unreadable-"
        const val LEFT = ".left-"
    }
}
