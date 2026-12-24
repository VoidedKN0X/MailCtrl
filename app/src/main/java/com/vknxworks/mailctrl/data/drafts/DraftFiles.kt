package com.vknxworks.mailctrl.data.drafts

import com.vknxworks.mailctrl.data.crypto.SealedFile
import kotlinx.serialization.Serializable
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID

/** An attachment of a draft: a copy of its own in [DraftFiles], called [id], with the [key] that opens it. */
@Serializable
data class DraftFile(val id: String, val key: String, val name: String, val size: Long, val mimeType: String)

/** The file is larger than a message can take. */
class FileTooBigException : Exception()

/**
 * The attachments of drafts, copied the moment you add them: what happens to the file itself afterwards doesn't
 * matter to the draft. Each copy is encrypted ([SealedFile], AES-256-GCM) with a key of its own that is only written
 * down in the draft, so it's protected just like the draft, by the app PIN too when the app lock is on.
 *
 * The name of a copy starts with the id of its draft. A message that waits to be sent has the id of the draft it was
 * written as, so what belongs to neither can go ([tidy]) without opening anything.
 *
 * Reads and writes storage: only call this off the main thread.
 */
class DraftFiles(private val root: File, private val max: Long = MAX) {
    private val random = SecureRandom()
    /** Drafts that are being written or sent right now, and how often: theirs stay, also before the draft is saved. */
    private val held = HashMap<String, Int>()

    private fun prefix(draftId: String) = draftId.filter { it.isLetterOrDigit() || it == '-' }.take(80) + "."

    fun hold(draftId: String) = synchronized(held) { held.merge(draftId, 1, Int::plus); Unit }

    fun release(draftId: String) = synchronized(held) { held.compute(draftId) { _, n -> if (n == null || n <= 1) null else n - 1 }; Unit }

    /** Copies [input] for [draftId]. Throws when it can't be read or kept; nothing is left behind then. */
    fun add(draftId: String, name: String, mimeType: String, input: InputStream): DraftFile {
        val bytes = readAtMost(input)
        val key = ByteArray(32).also(random::nextBytes)
        val sealed = SealedFile.sealChecked(key, bytes) ?: throw IllegalStateException("can't seal")
        val target = File(root, prefix(draftId) + UUID.randomUUID())
        val tmp = File(target.path + ".tmp")
        root.mkdirs()
        try {
            SealedFile.writeAtomic(target, tmp, sealed)
        } catch (e: Exception) {
            tmp.delete()
            throw e
        }
        return DraftFile(target.name, Base64.getEncoder().encodeToString(key), name, bytes.size.toLong(), mimeType)
    }

    private fun readAtMost(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) return out.toByteArray()
            if (out.size() + n > max) throw FileTooBigException()
            out.write(buffer, 0, n)
        }
    }

    // The name is this app's own, but it's never followed out of the folder.
    private fun file(f: DraftFile) = File(root, File(f.id).name)

    /** What was copied. Throws when it's gone or damaged. */
    fun read(f: DraftFile): ByteArray = SealedFile.open(Base64.getDecoder().decode(f.key), file(f).readBytes())

    fun has(f: DraftFile): Boolean = file(f).isFile

    fun remove(f: DraftFile) {
        file(f).delete()
    }

    /** Removes every copy whose draft is not in [inUse] (asked for once it's known which are held). */
    fun tidy(inUse: () -> Set<String>) {
        val all = root.listFiles().orEmpty()
        if (all.isEmpty()) return
        // Held first: one that is let go meanwhile is saved by then, and shows up in what is asked for next.
        val keep = (synchronized(held) { held.keys.toList() } + inUse()).map(::prefix).toSet()
        all.filter { it.name.substringBefore('.') + "." !in keep }.forEach { it.delete() }
    }

    companion object {
        /** All attachments of a message together. */
        const val MAX = 25L * 1024 * 1024
    }
}
