package com.vknxworks.mailctrl.data.lock

import java.security.GeneralSecurityException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerKeyTest {
    /** A phone whose keys belong to its screen lock and go away with it, as Android's do. */
    private class Phone(var screenLock: String? = null) : OwnerKeystore {
        val keys = mutableMapOf<String, SecretKey>()
        var made = 0
        var broken = false

        fun removeScreenLock() { screenLock = null; keys.clear() }
        /** Android asks for the old one first, and keeps the keys. */
        fun changeScreenLock(new: String) { checkNotNull(screenLock); screenLock = new }

        override fun hasScreenLock() = screenLock != null
        override fun create(alias: String) {
            check(screenLock != null) { "Secure lock screen must be enabled" }
            keys[alias] = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()
            made++
        }
        override fun cipher(alias: String): Cipher? {
            if (broken) throw GeneralSecurityException("key storage is busy")
            return keys[alias]?.let { key -> Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) } }
        }
        override fun delete(alias: String) { keys.remove(alias) }
    }

    private fun owner(phone: Phone) = OwnerKey("app_lock_owner", phone)

    @Test fun `a screen lock that was there proves the owner`() {
        val phone = Phone("1111")
        owner(phone).link()
        assertTrue(OwnerKey.proves(owner(phone).cipher()))
    }

    @Test fun `a screen lock set afterwards proves nothing`() {
        val phone = Phone(null)
        owner(phone).link()
        phone.screenLock = "set by somebody else"
        assertNull(owner(phone).cipher())
    }

    @Test fun `removing the screen lock and setting another proves nothing`() {
        val phone = Phone("1111")
        owner(phone).link()
        phone.removeScreenLock()
        phone.screenLock = "set by somebody else"
        assertNull(owner(phone).cipher())
    }

    @Test fun `changing the screen lock keeps the link`() {
        val phone = Phone("1111")
        owner(phone).link()
        phone.changeScreenLock("2222")
        assertNotNull(owner(phone).cipher())
    }

    @Test fun `an update makes the link at the next PIN and keeps it after that`() {
        val phone = Phone("1111")
        assertNull(owner(phone).cipher())
        owner(phone).link()
        val key = phone.keys.values.single()
        owner(phone).link()
        assertSame(key, phone.keys.values.single())
        assertEquals(1, phone.made)
    }

    @Test fun `the PIN links a new screen lock again`() {
        val phone = Phone("1111")
        owner(phone).link()
        phone.removeScreenLock()
        phone.screenLock = "2222"
        owner(phone).link()
        assertNotNull(owner(phone).cipher())
    }

    @Test fun `files copied to another phone bring no key`() {
        owner(Phone("1111")).link()
        assertNull(owner(Phone("1111")).cipher())
    }

    @Test fun `trouble with the key storage never replaces the key or crashes`() {
        val phone = Phone("1111")
        owner(phone).link()
        phone.broken = true
        owner(phone).link()
        assertNull(owner(phone).cipher())
        assertEquals(1, phone.made)
        phone.broken = false
        assertNotNull(owner(phone).cipher())
    }

    @Test fun `turning the lock off forgets the key`() {
        val phone = Phone("1111")
        owner(phone).link()
        owner(phone).forget()
        assertNull(owner(phone).cipher())
    }

    @Test fun `a success without a cipher that works is no proof`() {
        assertFalse(OwnerKey.proves(null))
        assertFalse(OwnerKey.proves(Cipher.getInstance("AES/GCM/NoPadding")))
    }
}
