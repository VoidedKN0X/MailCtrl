package com.vknxworks.mailctrl.data.local

import com.vknxworks.mailctrl.data.accounts.Account
import com.vknxworks.mailctrl.data.accounts.AccountStore
import com.vknxworks.mailctrl.data.drafts.Draft
import com.vknxworks.mailctrl.data.drafts.DraftStore
import com.vknxworks.mailctrl.mail.Security
import com.vknxworks.mailctrl.mail.ServerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Accounts and drafts with the app lock, and when their file can't be read or written. */
class SealedStoresTest {
    private val phone = PretendPhone()
    private val crypto = PretendPhone.Crypto()
    private val vault = PretendPhone.Vault()
    private val scope = CoroutineScope(Dispatchers.IO)

    private fun accounts(seal: Boolean = true) = AccountStore(AccountStore.record { phone.open("accounts") }, vault, crypto).also { it.sealPolicy = { seal } }
    private fun drafts() = DraftStore(KeptRecord { phone.open("drafts") }, vault, scope, crypto)
    private val server = ServerConfig("mail.example.org", 993, Security.SSL, "alice")
    private fun account(id: String) = Account(id = id, email = "$id@example.org", imap = server, smtp = server)
    private fun draft(id: String) = Draft(id = id, accountId = "a", body = "text of $id")
    private fun saved(name: String) = phone.open(name).all.values.joinToString()
    private suspend fun fails(block: suspend () -> Unit) = assertTrue(runCatching { block() }.exceptionOrNull() is NotSavedException)
    private fun lock() { vault.pin = "1"; vault.isOpen = true }

    @After fun clean() {
        scope.cancel()
        phone.clean()
    }

    // ---------------------------------------------------------------- accounts

    @Test fun `accounts that can't be read aren't no accounts`() = runBlocking {
        accounts().put(account("a"), "pw")
        val good = phone.copy("accounts").readText()
        phone.damage("accounts")
        val s = accounts()
        assertTrue(s.areUnreadable())
        assertTrue(s.accounts.value.isEmpty())
        fails { s.put(account("b"), "pw") }
        s.dropSealed()
        assertFalse(s.tryAgain())
        phone.copy("accounts").writeText(good)
        assertTrue(s.tryAgain())
        assertEquals(listOf("a"), s.accounts.value.map { it.id })
        assertFalse(s.unreadable.value)
    }

    @Test fun `a list that makes no sense is kept too, until an account is removed`() = runBlocking {
        accounts().put(account("a"), "pw")
        phone.open("accounts").edit().putString("accounts_v1", "[{\"id\":\"a\", pw").commit()
        val s = accounts()
        assertTrue(s.areUnreadable())
        fails { s.put(account("b"), "pw") }
        s.startOver()
        assertFalse(s.areUnreadable())
        s.put(account("b"), "pw2")
        assertTrue("a\", pw" in saved("accounts").replace("\\", ""))
        s.remove("b")
        assertEquals("[]", saved("accounts"))
    }

    @Test fun `a removed account's sign-in isn't left in a damaged copy`() = runBlocking {
        accounts().put(account("a"), "pw")
        phone.damage("accounts")
        accounts().run { startOver(); put(account("b"), "pw2"); assertTrue(phone.asides().isNotEmpty()); assertTrue(hasKept()); remove("b"); assertFalse(hasKept()) }
        assertTrue(phone.asides().isEmpty())
    }

    @Test fun `what can't be saved isn't shown as if it was`() = runBlocking {
        val s = accounts()
        s.put(account("a"), "pw")
        phone.full(true)
        fails { s.remove("a") }
        fails { s.put(account("b"), "pw") }
        assertEquals(listOf("a"), s.accounts.value.map { it.id })
        phone.full(false)
        assertEquals(listOf("a"), accounts().accounts.value.map { it.id })
    }

    @Test fun `turning the lock off never leaves a password behind it`() = runBlocking {
        lock()
        accounts().put(account("a"), "pw")
        assertTrue(accounts().anySealed())
        // The secure storage is busy, then MailCtrl locks, then the storage is full.
        crypto.busy = true
        fails { accounts(seal = false).applySealing() }
        crypto.busy = false
        vault.isOpen = false
        fails { accounts(seal = false).applySealing() }
        vault.isOpen = true
        phone.full(true)
        accounts(seal = false).let { s -> s.areUnreadable(); fails { s.applySealing() } }
        phone.full(false)
        assertTrue(accounts().anySealed())
        accounts(seal = false).applySealing()
        assertFalse(accounts().anySealed())
        assertEquals("pw", accounts().run { password(get("a")!!) })
    }

    @Test fun `accounts that can't be read may hold sealed passwords, so the lock stays`() = runBlocking {
        lock()
        accounts().put(account("a"), "pw")
        val good = phone.copy("accounts").readText()
        phone.damage("accounts")
        accounts(seal = false).run { fails { applySealing() }; assertFalse("tried again at the next start", renewKeys()) }
        phone.copy("accounts").writeText(good)
        accounts(seal = false).run { applySealing(); assertTrue(renewKeys()) }
        assertFalse(accounts().anySealed())
    }

    @Test fun `a password sealed with another PIN doesn't hold the lock`() = runBlocking {
        lock()
        accounts().put(account("a"), "pw")
        vault.pin = "2"
        accounts(seal = false).applySealing()
    }

    @Test fun `forgot PIN takes the sealed passwords from the disk, or fails`() = runBlocking {
        lock()
        accounts().put(account("a"), "pw")
        accounts(seal = false).put(account("b"), "pw2")
        vault.isOpen = false
        val s = accounts()
        s.areUnreadable()
        phone.full(true)
        fails { s.dropSealed() }
        phone.full(false)
        s.dropSealed()
        assertTrue(accounts().run { needsPassword(get("a")!!) })
        assertEquals("pw2", accounts().run { password(get("b")!!) })
    }

    // ---------------------------------------------------------------- drafts

    @Test fun `drafts that can't be read keep their attachments`() = runBlocking {
        drafts().save(draft("one"))
        assertTrue(drafts().complete())
        phone.damage("drafts")
        val s = drafts()
        assertTrue(s.drafts.value.isEmpty())
        assertFalse(s.complete())
        // What is written now stays in memory, and is saved once that is possible.
        assertFalse(s.save(draft("two")))
        assertEquals(listOf("two"), s.drafts.value.map { it.id })
        s.startOver()
        assertFalse(s.complete())
        assertEquals(listOf("two"), drafts().drafts.value.map { it.id })
    }

    @Test fun `the lock only goes when every draft is open`() = runBlocking {
        lock()
        drafts().save(draft("one"))
        assertTrue(PretendPhone.PREFIX in saved("drafts"))
        var off = 0
        crypto.busy = true
        fails { drafts().unsealAll { off++ } }
        crypto.busy = false
        vault.isOpen = false
        fails { drafts().unsealAll { off++ } }
        vault.isOpen = true
        val s = drafts()
        phone.full(true)
        fails { s.unsealAll { off++ } }
        phone.full(false)
        assertEquals(0, off)
        assertTrue(PretendPhone.PREFIX in saved("drafts"))
        phone.copy("drafts").readText().let { good ->
            phone.damage("drafts")
            fails { drafts().unsealAll { off++ } }
            phone.copy("drafts").writeText(good)
        }
        assertEquals(0, off)
        drafts().unsealAll { assertFalse(PretendPhone.PREFIX in saved("drafts")); vault.pin = null; vault.isOpen = false; off++ }
        assertEquals(1, off)
        assertEquals("text of one", drafts().get("one")!!.body)
    }

    @Test fun `a lock that stays on seals the drafts again`() = runBlocking {
        lock()
        val s = drafts()
        s.save(draft("one"))
        assertTrue(runCatching { s.unsealAll { throw IllegalStateException("still on") } }.isFailure)
        assertFalse(PretendPhone.PREFIX in saved("drafts"))
        s.sealAll()
        assertTrue(PretendPhone.PREFIX in saved("drafts"))
        assertEquals("text of one", s.get("one")!!.body)
    }

    @Test fun `a draft that isn't gone from the disk is still there`() = runBlocking {
        val s = drafts()
        s.save(draft("one"))
        phone.full(true)
        fails { s.delete("one") }
        fails { s.deleteForAccount("a") }
        assertEquals(listOf("one"), s.drafts.value.map { it.id })
        phone.full(false)
        s.delete("one")
        assertNull(drafts().get("one"))
    }

    @Test fun `forgot PIN takes the sealed drafts from the disk, or fails`() = runBlocking {
        drafts().save(draft("open"))
        lock()
        drafts().save(draft("sealed"))
        vault.isOpen = false
        val s = drafts()
        phone.full(true)
        fails { s.dropSealed() }
        phone.full(false)
        s.dropSealed()
        assertEquals(setOf("open"), phone.open("drafts").all.keys)
    }
}
