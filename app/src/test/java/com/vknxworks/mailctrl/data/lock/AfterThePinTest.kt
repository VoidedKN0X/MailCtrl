package com.vknxworks.mailctrl.data.lock

import com.vknxworks.mailctrl.data.lock.PretendPhone.Companion.PIN
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Turning the fingerprint on or the lock off: only right after the PIN, and never past a lock. LockVault sees to it, whatever a page does. */
class AfterThePinTest {
    private val phone = PretendPhone()

    @After fun stop() = phone.stop()

    private fun LockVault.goesOn() = phone.makesFingerprintKey(this)

    @Test fun onlyRightAfterThePinAndOnce() {
        val vault = phone.lock()
        assertFalse("locked", vault.goesOn())
        assertEquals(LockVault.PinResult.Ok, vault.unlockWithPin(PIN))
        assertFalse("open, but the PIN was only for unlocking", vault.goesOn())
        assertEquals(LockVault.PinResult.Ok, vault.allowFingerprint(PIN))
        assertTrue(vault.goesOn())
        assertFalse("a second time", vault.goesOn())
    }

    @Test fun aWrongPinAllowsNothingAndCounts() {
        val vault = phone.lock()
        vault.unlockWithPin(PIN)
        vault.allowFingerprint(PIN)
        assertEquals(LockVault.PinResult.Wrong, vault.allowFingerprint("135791"))
        assertFalse("the one before is void too", vault.goesOn())
        assertEquals(1, phone.prefs.getInt("pin_failed", 0))
        assertTrue("the app stays open", vault.isOpen)
    }

    @Test fun lockingEndsIt() {
        val vault = phone.lock()
        vault.unlockWithPin(PIN)
        vault.allowFingerprint(PIN)
        vault.close()
        assertFalse(vault.goesOn())
        vault.unlockWithPin(PIN)
        assertFalse("not after unlocking again either", vault.goesOn())
    }

    /** The app locks while the PIN is being checked once more: the right PIN then doesn't open it behind the lock page. */
    @Test fun lockedDuringTheCheckStaysLocked() {
        val vault = phone.lock()
        vault.unlockWithPin(PIN)
        PretendPhone.atKey = { PretendPhone.atKey = {}; vault.close() }
        assertEquals(LockVault.PinResult.Ok, vault.allowFingerprint(PIN))
        assertFalse(vault.isOpen)
        assertFalse(vault.goesOn())
        assertEquals("opening a closed one goes as ever", LockVault.PinResult.Ok, vault.unlockWithPin(PIN))
        assertTrue(vault.isOpen)
        assertFalse(vault.goesOn())
    }

    @Test fun afterHalfAMinuteThePinIsAskedAgain() {
        val vault = phone.lock()
        vault.unlockWithPin(PIN)
        vault.allowFingerprint(PIN)
        phone.now += 30_001
        assertFalse(vault.goesOn())
    }

    @Test fun aPassEndsByItself() {
        var now = 1_000L
        val pass = OncePass(30_000L) { now }
        assertFalse(pass.take())
        pass.give(); now += 30_000
        assertTrue(pass.take())
        assertFalse(pass.take())
        pass.give(); now += 30_001
        assertFalse("too late", pass.take())
        pass.give(); now -= 1
        assertFalse("a clock that went back", pass.take())
        pass.give(); pass.drop()
        assertFalse(pass.take())
    }

    /** The system's fingerprint prompt is still open when the app locks; you unlock with the PIN, and only then it answers. */
    @Test fun aPromptFromBeforeTheLockTurnsNothingOn() {
        val vault = phone.lock()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(ByteArray(32), "AES")) }
        fun ask() { vault.allowFingerprint(PIN); vault.goesOn() }
        vault.unlockWithPin(PIN)
        assertFalse("nothing was asked", vault.finishBiometricEnrol(cipher))
        ask()
        vault.close()
        vault.unlockWithPin(PIN)
        assertFalse(vault.finishBiometricEnrol(cipher))
        assertFalse(vault.biometricEnabled)
        ask()
        assertTrue(vault.finishBiometricEnrol(cipher))
        assertTrue(vault.biometricEnabled)
    }

    @Test fun lockedBeforeTheLockGoesOffItStaysOn() {
        val vault = phone.lock()
        vault.unlockWithPin(PIN)
        val sealed = vault.seal("secret")!!
        var saved = sealed
        vault.close()
        assertThrows(LockStillOnException::class.java) { vault.turnOff { saved = vault.open(saved)!! } }
        assertEquals(sealed, saved)
        assertTrue(vault.enabled)
        assertEquals(LockVault.PinResult.Ok, vault.unlockWithPin(PIN))
        assertEquals("secret", vault.open(saved))
    }

    @Test fun lockedWhileTheLockGoesOffItStaysOn() {
        val vault = phone.lock()
        vault.unlockWithPin(PIN)
        var again = 0
        assertThrows(LockStillOnException::class.java) { vault.turnOff(sealAgain = { again++ }) { vault.close() } }
        assertEquals(1, again)
        assertTrue(vault.enabled && !vault.isOpen)
        assertEquals(LockVault.PinResult.Ok, vault.unlockWithPin(PIN))
        vault.turnOff()
        assertFalse(vault.enabled)
    }
}
