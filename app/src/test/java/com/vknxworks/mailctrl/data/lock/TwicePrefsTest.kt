package com.vknxworks.mailctrl.data.lock

import android.content.SharedPreferences
import java.io.File
import java.util.Base64
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TwicePrefsTest {
    private val dir = File.createTempFile("twice", "").also { it.delete(); it.mkdirs() }
    private val file = File(dir, "shared_prefs/lock.xml").also { it.parentFile!!.mkdirs() }
    private val copy = File(dir, "no_backup/lock.copy")

    @After fun clean() { dir.deleteRecursively() }

    /** As Android's: the file is read once, and one that can't be read gives nothing and says nothing. */
    private class FakePrefs(private val file: File) : SharedPreferences {
        var full = false
        private var now: Map<String, Any> = read()

        private fun read(): Map<String, Any> = runCatching {
            val text = file.readText().trim()
            if (text.endsWith("<map />")) return emptyMap()
            check("<map>" in text && text.endsWith("</map>"))
            fun plain(s: String) = Regex("&#(\\d+);").replace(s) { it.groupValues[1].toInt().toChar().toString() }
                .replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")
            val single = Regex("<(int|long|boolean|float) name=\"([^\"]*)\" value=\"([^\"]*)\" />|<string name=\"([^\"]*)\">([^<]*)</string>|<set name=\"([^\"]*)\">(.*?)</set>", RegexOption.DOT_MATCHES_ALL)
            single.findAll(text).associate { m ->
                val g = m.groupValues
                when {
                    g[1] == "int" -> g[2] to g[3].toInt()
                    g[1] == "long" -> g[2] to g[3].toLong()
                    g[1] == "boolean" -> g[2] to g[3].toBoolean()
                    g[1] == "float" -> g[2] to g[3].toFloat()
                    g[6] != "" -> g[6] to Regex("<string>([^<]*)</string>").findAll(g[7]).map { plain(it.groupValues[1]) }.toSet()
                    else -> g[4] to plain(g[5])
                }
            }
        }.getOrDefault(emptyMap())

        private fun xml(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
            .replace("\n", "&#10;")

        override fun getAll(): Map<String, *> = now
        override fun edit() = object : SharedPreferences.Editor {
            private val next = now.toMutableMap()
            private fun put(k: String, v: Any?) = apply { if (v == null) next.remove(k) else next[k] = v }
            override fun putString(k: String, v: String?) = put(k, v)
            override fun putInt(k: String, v: Int) = put(k, v)
            override fun putLong(k: String, v: Long) = put(k, v)
            override fun putBoolean(k: String, v: Boolean) = put(k, v)
            override fun putFloat(k: String, v: Float) = put(k, v)
            override fun putStringSet(k: String, v: Set<String>?) = put(k, v)
            override fun remove(k: String) = put(k, null)
            override fun clear() = apply { next.clear() }
            override fun apply() { commit() }
            override fun commit(): Boolean {
                now = next.toMap()
                if (full) return false
                file.writeText("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n" + if (now.isEmpty()) "<map />\n" else now.entries.joinToString("\n    ", "<map>\n    ", "\n</map>\n") { (k, v) ->
                    when (v) {
                        is String -> "<string name=\"$k\">${xml(v)}</string>"
                        is Set<*> -> v.joinToString("", "<set name=\"$k\">\n", "    </set>") { "        <string>${xml("$it")}</string>\n" }
                        is Int -> "<int name=\"$k\" value=\"$v\" />"
                        is Long -> "<long name=\"$k\" value=\"$v\" />"
                        is Boolean -> "<boolean name=\"$k\" value=\"$v\" />"
                        else -> "<float name=\"$k\" value=\"$v\" />"
                    }
                })
                return true
            }
        }
        override fun contains(k: String) = k in now
        override fun getString(k: String, d: String?) = now[k] as? String ?: d
        override fun getInt(k: String, d: Int) = now[k] as? Int ?: d
        override fun getLong(k: String, d: Long) = now[k] as? Long ?: d
        override fun getBoolean(k: String, d: Boolean) = now[k] as? Boolean ?: d
        override fun getFloat(k: String, d: Float) = now[k] as? Float ?: d
        override fun getStringSet(k: String, d: Set<String>?): Set<String>? = null
        override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
        override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    }

    private lateinit var under: FakePrefs
    private val waiting = ArrayDeque<Runnable>()
    /** The app starts: everything is read from the disk again. */
    private fun start(pin: String? = PIN): TwicePrefs { under = FakePrefs(file); waiting.clear(); return TwicePrefs(under, file, copy, pin, waiting::add) }
    private val TwicePrefs.on get() = contains(PIN)
    private fun TwicePrefs.set(pin: String) = edit().putString(PIN, pin).putString("salt", "s").remove("failed").commit()
    private fun TwicePrefs.fail(n: Int) = edit().putInt("failed", n).commit()

    /** Every way to lose the preferences that an app can meet. */
    private val losses = listOf<Pair<String, () -> Unit>>(
        "empty file" to { file.writeText("") },
        "gone" to { file.delete() },
        "zeros" to { file.writeBytes(ByteArray(300)) },
        "cut off" to { file.writeBytes(file.readBytes().let { it.copyOf(it.size / 2) }) },
        "really empty" to { file.writeText("<map />\n") },
        "one value changed" to { file.writeText(file.readText().replace(Regex("(\"$PIN\">)[^<]*")) { it.groupValues[1] + "zzz" }) },
        "the number is missing" to { file.writeText("<map>\n    <int name=\"failed\" value=\"1\" />\n</map>") },
    )

    @Test fun firstStartWithoutALockIsOpenAndSaysSoFromThenOn() {
        assertFalse(start().on)
        for (f in listOf(file, copy)) assertTrue(f.path, f.exists())
        // One of the two is enough to know that there was no lock.
        file.writeText(""); assertFalse(start().on)
        copy.writeText(""); assertFalse(start().on)
        file.delete(); assertFalse(start().on)
        copy.delete(); assertFalse(start().on)
    }

    @Test fun lockOffInAnOlderVersionIsOpen() {
        file.writeText("<map />\n")
        assertFalse(start().on)
    }

    @Test fun aNoteWithoutALockFromAnOlderVersionStays() {
        FakePrefs(file).edit().putString("reset", "erase").commit()
        for (again in 1..2) start().let { assertFalse(it.on); assertEquals("erase", it.getString("reset", null)) }
    }

    @Test fun aLockFromAnOlderVersionHoldsAndIsCopied() {
        FakePrefs(file).edit().putString(PIN, "old").putString("salt", "s").putInt("failed", 2).commit()
        val p = start()
        assertEquals("old", p.getString(PIN, null))
        assertEquals(2, p.getInt("failed", 0))
        file.delete()
        assertEquals("old", start().getString(PIN, null))
    }

    @Test fun anOlderVersionsPinHoldsOverTheCopy() {
        start().set("new")
        FakePrefs(file).edit().clear().putString(PIN, "older version").commit()
        assertEquals("older version", start().getString(PIN, null))
        file.delete()
        assertEquals("older version", start().getString(PIN, null))
    }

    @Test fun withDamagedPreferencesTheCopyHoldsUntilTheLockIsOpened() {
        for ((what, lose) in losses) {
            start().run { edit().clear().commit(); set("one"); fail(1) }
            lose()
            val lost = runCatching { file.readBytes() }.getOrNull()
            var p = start()
            assertEquals(what, "one", p.getString(PIN, null))
            assertEquals(what, 1, p.getInt("failed", 0))
            // Wrong ones are counted, through a restart, and the preferences stay as they were.
            assertTrue(p.fail(2)); p = start(); assertTrue(p.fail(3)); p = start()
            assertEquals(what, 3, p.getInt("failed", 0))
            p.edit().putLong("used", 5).apply()
            assertArrayEquals(what, lost, runCatching { file.readBytes() }.getOrNull())
            p.opened()
            copy.delete()
            p = start()
            assertEquals(what, "one", p.getString(PIN, null))
            assertEquals(what, 3, p.getInt("failed", 0))
        }
    }

    @Test fun withBothDamagedTheLockStaysOnAndHasNothingToOpen() {
        for ((what, lose) in losses) for (cut in listOf(0, 1, 40, -1)) {
            start().run { edit().clear().commit(); set("one") }
            lose()
            copy.writeBytes(copy.readBytes().let { if (cut < 0) it.copyOf(it.size - 1) else it.copyOf(cut) })
            for (again in 1..2) start().let {
                assertTrue(what, it.on)
                assertEquals(what, "", it.getString(PIN, null))
                assertEquals(what, null, it.getString("salt", null))
                // Counting and what doesn't wait for the disk don't open it either.
                it.edit().putLong("busy", 1).apply(); it.fail(1)
            }
            // The reset with the phone's screen lock: a new PIN.
            assertTrue(start().set("after the reset"))
            assertEquals(what, "after the reset", start().getString(PIN, null))
        }
    }

    @Test fun damagedPreferencesFromAnOlderVersionAreALock() {
        file.writeText("<map>\ns $PIN")
        assertTrue(start().on)
    }

    @Test fun aDamagedCopyAloneIsMadeAgain() {
        start().set("one")
        copy.writeText("x")
        assertEquals("one", start().getString(PIN, null))
        file.delete()
        assertEquals("one", start().getString(PIN, null))
    }

    @Test fun offIsKeptAndNeverComesBackOn() {
        start().run { set("one"); assertTrue(edit().clear().commit()) }
        assertFalse(start().on)
        for ((what, lose) in losses.filter { it.first != "one value changed" }) { lose(); assertFalse(what, start().on) }
    }

    @Test fun offWhileOnlyTheCopyIsGoodIsOff() {
        start().set("one"); file.writeText("")
        start().edit().clear().commit()
        assertFalse(start().on)
        copy.delete()
        assertFalse(start().on)
    }

    @Test fun endedBetweenTheTwoTheNewerOneHolds() {
        val before = start().run { set("one"); file.readBytes() }
        start().set("two")
        file.writeBytes(before)
        assertEquals("two", start().getString(PIN, null))
        // Turned off, and only the copy was written.
        val on = file.readBytes()
        start().edit().clear().commit()
        file.writeBytes(on)
        assertFalse(start().on)
    }

    @Test fun whatDoesNotWaitForTheDiskIsNotLostToTheCopy() {
        start().run { set("one"); edit().putLong("used", 7).apply() }
        assertEquals(7L, start().getLong("used", 0))
    }

    @Test fun withoutRoomTheAnswerIsTrueOnlyForWhatHolds() {
        // Only the preferences fail: the copy is newer.
        start().let { it.set("one"); under.full = true; assertTrue(it.set("two")) }
        assertEquals("two", start().getString(PIN, null))
        // Preferences from an older version, not written: they hold, so nothing was saved.
        file.writeText(""); copy.delete(); file.delete()
        FakePrefs(file).edit().putString(PIN, "old").commit()
        under = FakePrefs(file).also { it.full = true }
        assertFalse(TwicePrefs(under, file, copy, PIN, waiting::add).set("two"))
        assertEquals("old", start().getString(PIN, null))
        // The copy can't be written: it goes, and the preferences do it alone.
        start().let { p ->
            val tmp = File(copy.path + ".tmp").also { it.mkdirs(); File(it, "x").writeText("x") }
            assertTrue(p.set("three"))
            assertFalse(copy.exists())
            tmp.deleteRecursively()
        }
        assertEquals("three", start().getString(PIN, null))
        assertTrue(copy.exists())
    }

    @Test fun aResetThatWasInterruptedGoesOn() {
        for (lose in listOf(losses[0].second, {})) {
            start().run { edit().clear().commit(); set("one") }
            lose()
            assertTrue(start().edit().putString("reset", "erase").commit())
            start().let {
                assertEquals("erase", it.getString("reset", null))
                assertTrue(it.on)
                it.edit().clear().commit()
            }
            start().let { assertFalse(it.on); assertFalse(it.contains("reset")) }
        }
        // Also from a lock that nothing opens.
        start().set("one"); file.writeText(""); copy.writeText("")
        start().edit().putString("reset", "erase").commit()
        start().let { assertEquals("erase", it.getString("reset", null)); assertTrue(it.on) }
    }

    @Test fun thePinIsCheckedAgainstTheCopy() {
        val hardware = object : HardwareKeys {
            val keys = HashMap<String, SecretKey>()
            override fun find(name: String) = keys[name]
            override fun make() = "key${keys.size}".also { keys[it] = SecretKeySpec(ByteArray(32) { i -> (i + keys.size).toByte() }, "HmacSHA256") }
            override fun isBusy(error: Throwable) = false
        }
        val seal = PinSeal(hardware, rounds = 10, pause = {})
        fun b(v: ByteArray) = Base64.getEncoder().encodeToString(v)
        fun keeper(p: TwicePrefs) = PinKeeper(
            seal,
            load = {
                fun saved(k: String) = p.getString(k, null)?.let { Base64.getDecoder().decode(it) }
                SavedPin(p.getString("pepper_name", null) ?: "old", saved("pin_salt"), saved(PIN), saved("pepper_check"))
            },
            save = { s, n, new -> check(LockVault.writePin(p, s, n, new, ::b)) },
            cleanUp = { keep -> hardware.keys.keys.retainAll { it == keep } },
        )
        val key = ByteArray(32) { 9 }
        keeper(start()).store("258036", key, newLock = true)
        file.writeText("")
        val p = start()
        assertEquals(PinSeal.Opened.WrongPin, keeper(p).open("111111") {})
        assertEquals(PinSeal.Health.Good, keeper(p).health { it })
        assertArrayEquals(key, (keeper(p).open("258036") {} as PinSeal.Opened.Ok).key)
        p.opened()
        copy.writeText("")
        assertNotNull(keeper(start()).open("258036") {} as? PinSeal.Opened.Ok)
        // Both gone: the PIN can't be tried, and the key counts as lost.
        file.writeText(""); copy.writeText("")
        start().let {
            assertEquals(PinSeal.Opened.NotTried, keeper(it).open("258036") {})
            assertEquals(PinSeal.Health.Gone, keeper(it).health { h -> h })
        }
    }

    // ---------------------------------------------------------------- not the lock

    @Test fun otherPreferencesAreRepairedFromTheCopyAtOnce() {
        val all = mapOf("t" to "a b\n\u00e9", "i" to 1, "l" to 2L, "b" to true, "f" to 1.5f, "S" to setOf("x", "y"), "e" to "")
        FakePrefs(file).edit().putString("t", "a b\n\u00e9").putInt("i", 1).putLong("l", 2).putBoolean("b", true).putFloat("f", 1.5f).putStringSet("S", setOf("x", "y")).putString("e", "").commit()
        assertEquals(all, start(null).all)
        file.writeText("")
        assertEquals(all, start(null).all)
        copy.delete()
        start(null).let { assertEquals(all, it.all); assertFalse(it.unreadable) }
    }

    @Test fun otherPreferencesThatCannotBeReadAreNotEmptyOnes() {
        assertFalse(start(null).unreadable)
        start(null).edit().putString("current", "two").commit()
        file.writeText("zz"); copy.writeText("zz")
        start(null).let {
            assertTrue(it.unreadable)
            assertFalse(it.edit().putString("current", "one").commit())
            it.edit().putString("current", "one").apply()
        }
        assertEquals("zz", file.readText()); assertEquals("zz", copy.readText())
        start(null).let { assertTrue(it.unreadable); assertTrue(it.startNew()); assertFalse(it.unreadable); assertTrue(it.edit().putString("current", "one").commit()) }
        assertEquals("one", start(null).getString("current", null))
        assertEquals(2, copy.parentFile!!.list()!!.count { ".unreadable-" in it })
    }

    @Test fun whatDidNotWaitForTheDiskGetsIntoTheCopyToo() {
        // A moment later, once for several changes.
        start(null).run { for (i in 1..3) edit().putString("list", "$i").apply() }
        assertEquals(1, waiting.size)
        waiting.removeFirst().run()
        file.writeText("")
        assertEquals("3", start(null).getString("list", null))
        // Or, when the app ended before that, at the next start.
        start(null).edit().putString("list", "4").apply()
        start(null)
        file.writeText("")
        assertEquals("4", start(null).getString("list", null))
    }

    private fun asides() = copy.parentFile!!.listFiles()!!.filter { ".unreadable-" in it.name || ".replaced-" in it.name }

    @Test fun whatCouldNotBeReadForAMomentIsNeverWrittenOver() {
        val change = listOf<Pair<String, (TwicePrefs) -> Boolean>>(
            "a wrong PIN" to { it.fail(1) }, "a reset starts" to { it.edit().putString("reset", "erase").commit() }, "a new PIN" to { it.set("other") },
        )
        for ((what, does) in change) {
            start().run { edit().clear().commit(); set("one") }
            val (a, b) = file.readBytes() to copy.readBytes()
            file.writeText("zz"); copy.writeText("zz")
            val p = start()
            // Readable again, but this start didn't see it.
            file.writeBytes(a); copy.writeBytes(b)
            assertTrue(what, does(p))
            assertTrue(what, asides().any { it.readBytes().contentEquals(b) })
            assertTrue(what, file.readBytes().contentEquals(a) || asides().any { it.readBytes().contentEquals(a) })
            assertTrue(what, start().on)
            if (what != "a new PIN") assertEquals(what, "one", start().getString(PIN, null))
        }
    }

    @Test fun aLockThatWasUnreadableForAMomentIsBackAtTheNextStart() {
        start().set("one")
        val (a, b) = file.readBytes() to copy.readBytes()
        file.writeText(""); copy.writeText("")
        start().run { assertEquals("", getString(PIN, null)); edit().putLong("busy", 1).apply(); opened() }
        assertEquals("", file.readText()); assertEquals("", copy.readText())
        file.writeBytes(a); copy.writeBytes(b)
        assertEquals("one", start().getString(PIN, null))
    }

    @Test fun otherPreferencesUnreadableForAMomentArePutAsideAsTheyAre() {
        start(null).edit().putString("list", "all of it").commit()
        val (a, b) = file.readBytes() to copy.readBytes()
        file.writeText("zz"); copy.writeText("zz")
        val p = start(null)
        file.writeBytes(a); copy.writeBytes(b)
        assertFalse(p.edit().putString("list", "one").commit())
        assertArrayEquals(a, file.readBytes()); assertArrayEquals(b, copy.readBytes())
        assertTrue(p.startNew()); assertTrue(p.hasAside)
        assertTrue(p.edit().putString("list", "one").commit())
        for (x in listOf(a, b)) assertTrue(asides().any { it.readBytes().contentEquals(x) })
    }

    @Test fun preferencesThatOnlyTheCopySavedAreKeptAsWell() {
        start().set("one")
        val good = file.readBytes()
        file.writeText("zz")
        val p = start()
        file.writeBytes(good)
        p.opened()
        assertArrayEquals(good, asides().single().readBytes())
        // Turned off: nothing of it stays.
        p.edit().clear().commit()
        assertTrue(asides().isEmpty())
    }

    @Test fun withOnlySomethingPutAsideLeftNothingIsOpen() {
        start().set("one")
        copy.renameTo(File(copy.path + ".unreadable-1")); file.delete()
        assertTrue(start().on)
        assertTrue(start(null).unreadable)
    }

    @Test fun theOnlyGoodCopyIsNeverDeletedForLackOfRoom() {
        for (pin in listOf(PIN, null)) {
            start(pin).set("one")
            file.writeText("zz")
            under = FakePrefs(file).also { it.full = true }
            val tmp = File(copy.path + ".tmp").also { it.mkdirs(); File(it, "x").writeText("x") }
            val p = TwicePrefs(under, file, copy, pin, waiting::add)
            p.opened()
            assertFalse(p.set("two"))
            assertTrue(copy.exists())
            tmp.deleteRecursively()
            assertEquals("one", start(pin).getString(PIN, null))
            start(pin).edit().clear().commit()
        }
    }

    @Test fun leftoversWithoutAPinDoNotLock() {
        for (left in listOf("failed", "lockout_remaining", "pin_length")) {
            copy.delete()
            FakePrefs(file).edit().clear().putInt(left, 3).commit()
            for (again in 1..2) start().let { assertFalse(left, it.on); assertEquals(3, it.getInt(left, 0)) }
        }
    }

    @Test fun whatCannotBePutAsideIsNotWrittenOver() {
        start().set("one")
        file.writeText("zz"); copy.writeText("zz")
        val p = start()
        // The folder takes no new names.
        copy.parentFile!!.setWritable(false)
        try { assertFalse(p.set("two")) } finally { copy.parentFile!!.setWritable(true) }
        assertEquals("zz", copy.readText()); assertEquals("zz", file.readText())
    }

    /** Both files unreadable while the app starts, and as they were again after that. */
    private fun badMoment(pin: String?, then: (TwicePrefs) -> Unit) {
        val (a, b) = file.readBytes() to copy.readBytes()
        file.writeText("zz"); copy.writeText("zz")
        val p = start(pin)
        file.writeBytes(a); copy.writeBytes(b)
        then(p)
    }

    @Test fun tryAgainReadsBothFilesWithoutARestart() {
        val all = mapOf("t" to "a <b> & \"c\"\n\u00e9 \ud83d\udd12", "i" to -1, "l" to 2L, "b" to true, "f" to 1.5f, "S" to setOf("x", "<y>"), "e" to "")
        start(null).edit().putString("t", all["t"] as String).putInt("i", -1).putLong("l", 2).putBoolean("b", true)
            .putFloat("f", 1.5f).putStringSet("S", setOf("x", "<y>")).putString("e", "").commit()
        for (only in listOf(file, copy)) {
            badMoment(null) { p ->
                if (only == file) copy.writeText("zz") else file.writeText("zz")
                assertTrue(p.unreadable)
                assertTrue(only.name, p.reload())
                assertFalse(p.unreadable)
                assertEquals(all, p.all)
                assertTrue(p.edit().putInt("i", 7).commit())
                p.edit().putInt("i", -1).commit()
            }
            assertEquals(all, start(null).all)
        }
    }

    @Test fun tryAgainThatStillFindsNothingChangesNothing() {
        start(null).edit().putString("list", "x").commit()
        file.writeText("zz"); copy.writeText("zz")
        start(null).let { p ->
            for (again in 1..2) { assertFalse(p.reload()); assertTrue(p.unreadable); assertFalse(p.edit().putString("list", "y").commit()) }
            assertEquals("zz", file.readText()); assertEquals("zz", copy.readText())
            // Gone altogether meanwhile: still not "nothing was saved".
            file.delete(); copy.delete()
            assertFalse(p.reload()); assertTrue(p.unreadable); assertFalse(file.exists())
            assertTrue(p.startNew()); assertTrue(p.edit().putString("list", "y").commit())
            // From here on there is nothing to try again.
            assertFalse(p.reload()); assertEquals("y", p.getString("list", null))
        }
    }

    @Test fun afterTryAgainThatWorksNothingIsMissing() {
        start(null).edit().putString("list", "x").commit()
        val good = copy.readBytes()
        file.writeText("zz"); copy.writeText("zz")
        start(null).let { p ->
            assertFalse(p.reload()); assertTrue(p.unreadable)
            copy.writeBytes(good)
            assertTrue(p.reload()); assertEquals("x", p.getString("list", null))
            assertFalse(p.hasAside)
            asides().single().let { assertTrue(it.name, ".replaced-" in it.name); assertEquals("zz", it.readText()) }
        }
        // One that doesn't work: what is put aside after it may hold something that is nowhere else.
        file.writeText("zz"); copy.writeText("zz")
        start(null).let { p -> assertFalse(p.reload()); assertTrue(p.unreadable); assertTrue(p.startNew()); assertTrue(p.hasAside) }
    }

    @Test fun afterTryAgainWhatWasNotGivenOutIsStillPutAside() {
        start(null).edit().putString("list", "x").commit()
        badMoment(null) { p ->
            file.writeText("still bad")
            assertTrue(p.reload()); assertEquals("x", p.getString("list", null))
        }
        assertEquals("still bad", asides().single().readText())
    }

    @Test fun tryAgainNeverDropsAChange() {
        start(null).let { p ->
            p.edit().putString("list", "x").commit()
            p.edit().putString("list", "y").apply()
            file.writeText("zz"); copy.writeText("zz")
            assertFalse(p.reload()); assertEquals("y", p.getString("list", null))
        }
        // The lock: what was written since the bad start counts, also when the files are back.
        copy.delete(); file.delete()
        start().set("one")
        badMoment(PIN) { p -> assertTrue(p.set("two")); assertFalse(p.reload()); assertEquals("two", p.getString(PIN, null)) }
        assertEquals("two", start().getString(PIN, null))
    }

    @Test fun tryAgainBringsTheLockBackAndNeverOpensIt() {
        start().run { set("one"); fail(3) }
        badMoment(PIN) { p ->
            assertEquals("", p.getString(PIN, null))
            assertTrue(p.reload())
            assertEquals("one", p.getString(PIN, null)); assertEquals(3, p.getInt("failed", 0))
        }
        file.writeText("zz"); copy.writeText("zz")
        start().let { p ->
            p.edit().putLong("busy", 1).apply()
            assertFalse(p.reload()); assertTrue(p.on); assertEquals(1L, p.getLong("busy", 0))
            file.delete(); copy.delete()
            assertFalse(p.reload()); assertTrue(p.on)
            // A file that Android writes for "nothing in it" is no reason to open either.
            file.writeText("<map />"); assertFalse(p.reload()); assertTrue(p.on)
        }
    }

    @Test fun preferencesFromAnOlderVersionAreFoundByTryAgain() {
        FakePrefs(file).edit().putString(PIN, "old").putInt("failed", 2).commit()
        val a = file.readBytes()
        file.writeText("zz")
        val p = start()
        assertEquals("", p.getString(PIN, null))
        file.writeBytes(a)
        assertTrue(p.reload()); assertEquals("old", p.getString(PIN, null))
        file.writeText(""); assertEquals("old", start().getString(PIN, null))
    }

    @Test fun forgettingAlsoRemovesWhatWasKeptAside() {
        start(null); file.writeText("zz"); copy.writeText("zz")
        start(null).run { assertFalse(hasAside); startNew(); assertTrue(hasAside); assertTrue(forget()); assertFalse(hasAside) }
        file.writeText("zz"); copy.writeText("zz")
        start(null).run { assertTrue(unreadable); assertTrue(forget()); assertFalse(unreadable) }
        start(null).run { assertFalse(unreadable); assertTrue(all.isEmpty()) }
    }

    @Test fun deletedForGoodLeavesNothingAndIsNeverWrittenAgain() {
        for (pin in listOf(PIN, null)) for (damaged in listOf(false, true)) {
            start(pin).set("one")
            if (damaged) { file.writeText("zz"); copy.writeText("zz") }
            val p = start(pin)
            p.edit().putString("list", "x").apply()
            assertTrue(p.deleteAll { file.delete() })
            waiting.forEach { it.run() }
            assertFalse(p.set("two"))
            p.edit().putString("list", "y").apply(); p.opened(); p.reload(); p.startNew()
            assertEquals(emptyList<String>(), copy.parentFile!!.list()!!.toList() + file.parentFile!!.list()!!)
            assertTrue(p.all.isEmpty())
            start(pin).run { assertFalse(on); assertFalse(unreadable) }
        }
    }

    @Test fun aNewerCopyIsNotDeletedByTheNextFailedSave() {
        for (restart in listOf(false, true)) {
            start().run { edit().clear().commit(); set("A") }
            var p = start()
            under.full = true
            assertTrue("saved, in the copy", p.set("B"))
            if (restart) { p = start(); under.full = true }
            val tmp = File(copy.path + ".tmp").also { it.mkdirs(); File(it, "x").writeText("x") }
            assertFalse(p.fail(1))
            tmp.deleteRecursively()
            assertEquals("B", start().getString(PIN, null))
        }
    }

    @Test fun aFullRescueIsNothingMissing() {
        for (bad in listOf(file, copy)) {
            start(null).edit().putString("a", "1").commit()
            bad.writeText("broken")
            start(null).run {
                assertEquals("1", getString("a", null))
                assertFalse(bad.name, hasAside)
                assertEquals("broken", asides().single().readText())
                assertTrue(dropAsides())
                assertTrue(asides().isEmpty()); assertEquals("1", getString("a", null))
            }
        }
        file.writeText("zz"); copy.writeText("zz")
        start(null).run { startNew(); assertTrue(hasAside); assertEquals(2, asides().count { ".unreadable-" in it.name }) }
        assertTrue(start(null).hasAside)
    }

    private companion object { const val PIN = "pin_wrapped_key" }
}
