package com.vknxworks.mailctrl.data.local

import com.vknxworks.mailctrl.data.crypto.DataKeyStore
import com.vknxworks.mailctrl.data.crypto.KeyWrapper
import com.vknxworks.mailctrl.data.drafts.Draft
import com.vknxworks.mailctrl.data.drafts.DraftFiles
import com.vknxworks.mailctrl.data.drafts.DraftWork
import com.vknxworks.mailctrl.data.drafts.FileTooBigException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.InputStream
import java.nio.file.Files

/** The attachments of a draft: copies of its own, encrypted, there for as long as the message is. */
class DraftFilesTest {
    private object Wrapper : KeyWrapper {
        override fun wrap(plain: ByteArray) = plain.reversedArray()
        override fun unwrap(wrapped: ByteArray) = wrapped.reversedArray()
    }

    private val dir: File = Files.createTempDirectory("mailctrl-test").toFile()
    private val root = File(dir, "draft-files")
    private val store = DraftFiles(root, max = 1000)
    private val plain = "the made-up plan".toByteArray()

    private fun add(draft: String, s: DraftFiles = store) = s.add(draft, "plan.txt", "text/plain", plain.inputStream())

    @Test
    fun aCopyIsEncryptedAndOnlyItsDraftOpensIt() {
        val f = add("d1")
        assertArrayEquals(plain, DraftFiles(root).read(f))
        assertEquals(plain.size.toLong(), f.size)
        val stored = root.listFiles()!!.single().readBytes()
        assertFalse(String(stored, Charsets.ISO_8859_1).contains("made-up"))
        assertThrows(Exception::class.java) { store.read(f.copy(key = add("d1").key)) }
        // Not out of its folder, whatever a draft says.
        File(dir, "other").writeBytes(stored)
        assertFalse(store.has(f.copy(id = "../other")))
    }

    @Test
    fun nothingIsLeftOfAFileThatCantBeCopied() {
        assertThrows(FileTooBigException::class.java) { store.add("d1", "big", "x/y", ByteArray(1001).inputStream()) }
        val broken = object : InputStream() {
            private var n = 0
            override fun read(): Int = if (n++ < 10) 1 else throw java.io.IOException("gone")
        }
        assertThrows(java.io.IOException::class.java) { store.add("d1", "half", "x/y", broken) }
        assertEquals(0, root.listFiles().orEmpty().size)
        assertEquals(1000L, store.add("d1", "fits", "x/y", ByteArray(1000).inputStream()).size)
    }

    @Test
    fun copiesGoWithTheirMessage() {
        val kept = add("d1")
        val sent = add("d2")
        val writing = add("d3")
        store.hold("d3")
        store.hold("d3")
        store.release("d3")
        store.tidy { setOf("d1") }
        assertTrue(store.has(kept))
        assertFalse(store.has(sent))
        // Being written, not saved yet.
        assertTrue(store.has(writing))
        store.release("d3")
        store.tidy { setOf("d1") }
        assertFalse(store.has(writing))
        // It isn't known what is in use: nothing goes.
        runCatching { store.tidy { throw IllegalStateException() } }
        assertTrue(store.has(kept))
        store.remove(kept)
        assertFalse(store.has(kept))
    }

    /** Waiting to be sent, also when the list of what waits can't be opened. */
    @Test
    fun aWaitingMessageKeepsItsCopies() = runBlocking {
        val f = add("d1")
        fun outbox() = Outbox(dir, DataKeyStore(dir, Wrapper), CoroutineScope(Dispatchers.IO))
        assertTrue(outbox().add(OutboxItem("d1", "a", Draft("d1", "a", files = listOf(f), filesKept = true), sendAt = 1, created = 1), plain))
        store.tidy { runBlocking { outbox().ids() } }
        assertTrue(store.has(f))
        val list = File(dir, "outbox/outbox.bin")
        val good = list.readBytes()
        list.writeBytes(good.copyOf(good.size - 1))
        assertEquals(setOf("d1"), outbox().ids())
        list.writeBytes(good)
        assertArrayEquals(plain, store.read(outbox().cancel("d1")!!.draft.files.single()))
        assertEquals(emptySet<String>(), outbox().ids())
    }

    /** The phone is turned while a file is being copied: the new screen waits for it, and for the draft that is saved then. */
    @Test
    fun aNewScreenWaitsForWhatIsStillBeingDone() = runBlocking {
        val work = DraftWork()
        val done = java.util.Collections.synchronizedList(mutableListOf<String>())
        work.settle("d1")
        work.add("d1", launch(Dispatchers.IO) {
            delay(50)
            done += "copied"
            work.add("d1", launch { delay(50); done += "saved" })
        })
        work.add("d2", launch { delay(5_000) }.also { it.cancel() })
        work.settle("d1")
        assertEquals(listOf("copied", "saved"), done.toList())
        work.settle("d2")
    }
}
