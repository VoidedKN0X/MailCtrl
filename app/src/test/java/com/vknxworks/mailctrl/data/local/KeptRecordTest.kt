package com.vknxworks.mailctrl.data.local

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class KeptRecordTest {
    private val phone = PretendPhone()
    private fun start() = KeptRecord { phone.open("r") }
    private fun files() = phone.dir.walk().filter { it.isFile }.associate { it.name to it.readText() }

    @After fun clean() = phone.clean()

    @Test fun `what can't be read is never taken for nothing and never written over`() {
        start().change { putString("a", "1") }
        val good = phone.copy("r").readText()
        phone.damage("r")
        val before = files()
        val r = start()
        assertFalse(r.readable())
        assertTrue(r.unreadable.value)
        assertThrows(NotSavedException::class.java) { r.change { putString("b", "2") } }
        assertThrows(NotSavedException::class.java) { r.remove(listOf("a")) }
        assertFalse(r.tryAgain())
        assertEquals(before, files())
        // It was only for a moment.
        phone.copy("r").writeText(good)
        assertTrue(r.tryAgain())
        assertFalse(r.unreadable.value)
        assertEquals("1", r.prefs.getString("a", null))
    }

    @Test fun `one damaged file is put right from the other`() {
        start().change { putString("a", "1") }
        phone.file("r").writeText("")
        assertEquals("1", start().prefs.getString("a", null))
        phone.copy("r").writeText("x")
        assertEquals("1", start().prefs.getString("a", null))
    }

    @Test fun `starting over is a choice and keeps the damaged file`() {
        start().change { putString("a", "1") }
        phone.damage("r")
        val r = start()
        r.startOver()
        assertTrue(r.readable())
        assertFalse("something may be missing", r.complete())
        r.change { putString("b", "2") }
        assertEquals(mapOf("b" to "2"), start().prefs.all)
        assertTrue(phone.asides().isNotEmpty())
        // Removing one thing doesn't take what is only in the damaged file.
        r.remove(listOf("b"))
        assertTrue(phone.asides().isNotEmpty())
    }

    @Test fun `starting over uses what can be read after all`() {
        start().change { putString("a", "1") }
        val good = phone.copy("r").readText()
        phone.damage("r")
        val r = start()
        r.readable()
        phone.copy("r").writeText(good)
        r.startOver()
        assertEquals("1", r.prefs.getString("a", null))
    }

    @Test fun `what is removed isn't left in a copy that was put aside`() {
        start().change { putString("a", "secret") }
        phone.copy("r").writeText("Ctrl twice 1 secret, damaged")
        val r = start()
        r.change { putString("b", "2") }
        r.remove(listOf("a"))
        assertFalse(files().toString(), files().values.any { "secret" in it })
    }

    @Test fun `a full storage changes nothing, also not in memory`() {
        val r = start()
        r.change { putString("a", "1") }
        phone.full(true)
        assertThrows(NotSavedException::class.java) { r.change { putString("a", "2"); putString("b", "2") } }
        assertThrows(NotSavedException::class.java) { r.remove(listOf("a")) }
        assertEquals(mapOf("a" to "1"), r.prefs.all)
        phone.full(false)
        assertEquals(mapOf("a" to "1"), start().prefs.all)
        r.change { putString("c", "3") }
        assertEquals(mapOf("a" to "1", "c" to "3"), start().prefs.all)
    }
}
