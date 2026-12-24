package com.vknxworks.mailctrl.mail

import com.vknxworks.mailctrl.mail.FolderRules.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which folders can be renamed or deleted, and which names are fine. */
class FolderRulesTest {
    private fun f(full: String, sep: Char = '/', role: FolderRole? = null): FolderInfo {
        val name = full.substringAfterLast(sep)
        return FolderInfo(full, name, role ?: FolderRules.roleOfName(name), full.count { it == sep }, 0, 0, true)
    }

    private val all = listOf("INBOX", "Sent", "Trash", "Work", "Work/Bills", "Work/Bills/2026", "Workshop", "Workshop/Tools", "Old", "Old/Sent").map { f(it) }

    private fun named(n: String) = all.first { it.fullName == n }

    @Test
    fun standardFoldersStayAsTheyAre() {
        for (n in listOf("INBOX", "Sent", "Trash", "Old/Sent")) {
            assertFalse(n, FolderRules.mayRename(named(n), all))
            assertFalse(n, FolderRules.mayDelete(named(n), all))
        }
        // The server says it's the Sent folder, whatever its name.
        assertFalse(FolderRules.mayDelete(f("Post", role = FolderRole.SENT), all))
        // A standard folder is in it.
        assertFalse(FolderRules.mayRename(named("Old"), all))
    }

    @Test
    fun aFolderWithFoldersInItIsNotDeleted() {
        assertFalse(FolderRules.mayDelete(named("Work"), all))
        assertTrue(FolderRules.mayRename(named("Work"), all))
        assertTrue(FolderRules.mayDelete(named("Work/Bills/2026"), all))
        // "Workshop" is not in "Work".
        assertFalse(FolderRules.isIn(named("Workshop/Tools"), named("Work")))
        assertTrue(FolderRules.isIn(named("Work/Bills/2026"), named("Work")))
        assertEquals(listOf("Bills"), FolderRules.inside(named("Work"), all))
        assertEquals(listOf("INBOX", "Sent", "Trash", "Work", "Workshop", "Old"), FolderRules.inside(null, all))
        // Another separator.
        assertTrue(FolderRules.isIn(f("INBOX.Work.Bills", '.'), f("INBOX.Work", '.')))
    }

    @Test
    fun namesOfFolders() {
        fun p(n: String) = FolderRules.problem(n, listOf("Work", "Été"))
        assertEquals(Problem.EMPTY, p("  "))
        for (n in listOf("a/b", "a.b", "a*", "a%", "a\\b", "a\"b", "a\nb")) assertEquals(n, Problem.CHARACTER, p(n))
        for (n in listOf("inbox", "Trash", "Verzonden", " sent ")) assertEquals(n, Problem.STANDARD, p(n))
        for (n in listOf("work", " Work", "été")) assertEquals(n, Problem.EXISTS, p(n))
        for (n in listOf("Workshop", "Größe & Maß", "日本")) assertEquals(n, null, p(n))
    }
}
