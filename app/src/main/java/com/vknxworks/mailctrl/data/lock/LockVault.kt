package com.vknxworks.mailctrl.data.lock

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * The app lock's secrets (the shared Ctrl series lock).
 *
 * - A random 256-bit **vault key** encrypts your unsent drafts. It is only in memory while the app is
 *   unlocked and is wiped when it locks, so a locked app can't read its own drafts.
 * - The vault key is stored twice, encrypted:
 *   - with a key made from your **PIN**: PBKDF2 (600 000 rounds) and then an HMAC with a key that never
 *     leaves the phone's secure hardware. Copying the app's files off the phone isn't enough to guess the
 *     PIN somewhere else. Not in the separate security chip (StrongBox) any more: on some phones the keys
 *     in there stop working after a phone update, and the PIN with them.
 *   - with a Keystore key that only works right after a **strong biometric** match (fingerprint), and
 *     stops working when a new fingerprint is added. Turning it on asks for the PIN first: an app left open must not
 *     let somebody else's finger in for good.
 * - Wrong PINs lock the screen for 30 seconds after 5 tries, doubling up to 15 minutes. The counter
 *   survives restarts and the wait can't be skipped by changing the clock.
 * - "Forgot PIN?" only keeps what the app has with the screen lock the phone had when the PIN was entered
 *   ([OwnerKey]).
 * - The PIN is needed instead of the fingerprint after the phone restarts, and at least every 72 hours. Only when
 *   the phone itself says the key behind the PIN can't be used ([pinKeyLost]) does the fingerprint do, and then a PIN
 *   has to be chosen again right away.
 *
 * Nothing here ever stores the PIN itself.
 */
class LockVault(context: Context, private val aliasPrefix: String, prefsName: String = "app_lock_vault") : ResetNote {
    private val appContext = context.applicationContext
    private val prefs = TwicePrefs.lock(appContext, prefsName, K_PIN_WRAPPED)
    private val random = SecureRandom()
    private val owner = OwnerKey("${aliasPrefix}_lock_owner", PhoneOwnerKeystore(appContext))

    private var _enabled by mutableStateOf(prefs.contains(K_PIN_WRAPPED))
    /** A PIN is set, so the app lock is on. */
    val enabled: Boolean get() = _enabled

    private var _bio by mutableStateOf(prefs.contains(K_BIO_WRAPPED))
    /** Fingerprint unlock is set up. */
    val biometricEnabled: Boolean get() = _enabled && _bio

    private var _reset by mutableStateOf(prefs.getString(K_RESET, null))
    /** A reset ("Forgot PIN?") that started and didn't finish yet: nothing is shown until it has. */
    override val unfinishedReset: String? get() = _reset

    override fun startReset(what: String) {
        if (!prefs.edit().putString(K_RESET, what).commit()) throw java.io.IOException("The reset couldn't be written down")
        _reset = what
    }

    override fun cancelReset() {
        prefs.edit().remove(K_RESET).commit()
        _reset = null
    }

    /** Number of digits in the PIN, so the lock screen can check it as soon as it's complete. */
    val pinLength: Int get() = prefs.getInt(K_PIN_LENGTH, 0)

    private val vaultKey = KeyInMemory()

    /** Goes on in standby, and changing the date or time doesn't touch it. Another one only in tests. */
    internal var clock: () -> Long = SystemClock::elapsedRealtime
    private val fingerprintPass = OncePass(PASS_MS) { clock() }

    /** The fingerprint prompt that turns it on is open. Locking ends that too: its late answer must not count. */
    private val enrolment = OncePass(ENROL_MS) { clock() }

    /** The vault key is in memory: the app is unlocked. */
    val isOpen: Boolean get() = vaultKey.isSet

    // ---------------------------------------------------------------- PIN

    /** Turns the lock on with [pin], making a new vault key. The vault is open afterwards. */
    fun setUp(pin: String) {
        require(pin.length in PIN_MIN..PIN_MAX && pin.all(Char::isDigit))
        close()
        val key = ByteArray(32).also(random::nextBytes)
        // Maybe over a lock that was reset. One write puts the new PIN in the place of everything that opened the old
        // one: a fingerprint copy left behind would open the lock with the old vault key.
        pinKeeper.store(pin, key, newLock = true)
        deleteKey(bioAlias)
        _bio = false
        _enabled = true
        vaultKey.set(key)
        key.fill(0)
        markPinUsed()
        owner.forget()
        owner.link()
    }

    /** Changes the PIN while unlocked. The vault key stays the same, so nothing has to be encrypted again. */
    fun changePin(newPin: String): Boolean {
        require(newPin.length in PIN_MIN..PIN_MAX && newPin.all(Char::isDigit))
        vaultKey.use { storePin(newPin, it) } ?: return false
        failedAttempts = 0
        clearLockout()
        markPinUsed()
        return true
    }

    /**
     * Saves [key] behind [pin] and a new hardware key. What was saved before stays as it is until the new copy has
     * been opened again; then one write switches over, and only after that the old hardware key goes. Stopped
     * anywhere in between, the old PIN or the new one works, and the fingerprint copy isn't touched at all.
     */
    private fun storePin(pin: String, key: ByteArray) = pinKeeper.store(pin, key)

    private fun savePin(sealed: PinSeal.Sealed, length: Int, newLock: Boolean) {
        check(writePin(prefs, sealed, length, newLock, ::b64)) { "PIN not saved" }
        replacedKeySeen = false
        pinKeyLost = false
    }

    /**
     * Checks [pin] (slow on purpose; call it off the main thread). Every try is counted before it's
     * checked, so killing the app mid-check doesn't give a free try. When the hardware key can't be used,
     * the PIN wasn't tried and nothing is counted.
     */
    fun unlockWithPin(pin: String): PinResult {
        fingerprintPass.drop()
        if (lockoutRemaining() > 0) return PinResult.LockedOut
        val wasOpen = isOpen
        val fails = failedAttempts + 1
        return when (val opened = pinKeeper.open(pin) { failedAttempts = fails }) {
            is PinSeal.Opened.Ok -> {
                failedAttempts = 0
                // Open already and only asked again: the key is there. If the app locked meanwhile, it stays locked.
                if (!wasOpen) vaultKey.set(opened.key)
                prefs.opened()
                markPinUsed()
                // A key from before, maybe in the security chip: move to a new one while this one still works.
                if (pepperName == oldPepperAlias) runCatching { storePin(pin, opened.key) }
                opened.key.fill(0)
                dropFingerprintsChanged()
                // Also for a lock set up before the link existed, or a phone that got a screen lock later.
                owner.link()
                PinResult.Ok
            }
            PinSeal.Opened.WrongPin -> {
                if (saved(K_PEPPER_CHECK) == null && madeAfterFingerprint()) replacedKeySeen = true
                if (fails >= MAX_TRIES) {
                    // 30 s, doubling for every further batch of wrong PINs, capped at 15 minutes.
                    startLockout((30_000L shl ((fails - MAX_TRIES) / MAX_TRIES).coerceAtMost(5)).coerceAtMost(900_000L))
                }
                PinResult.Wrong
            }
            PinSeal.Opened.NotTried -> PinResult.NotTried
        }
    }

    /** The same check with the same count, before fingerprint unlock is turned on: once right, [biometricEnrolCipher] works once. */
    fun allowFingerprint(pin: String): PinResult = unlockWithPin(pin).also {
        if (it == PinResult.Ok) fingerprintPass.give()
        // Asked after giving: a lock in between must not leave it behind.
        if (!isOpen) fingerprintPass.drop()
    }

    enum class PinResult {
        Ok, Wrong, LockedOut,

        /** The key behind the PIN couldn't be used; the PIN may well be right. See [checkPinKey]. */
        NotTried,
    }

    /**
     * For "Forgot PIN?": a cipher that only the phone's screen lock can unlock, or null when no screen lock was
     * linked to this app lock or it was removed since ([OwnerKey]). Asks the secure hardware: off the main thread.
     */
    fun ownerCipher(): Cipher? = owner.cipher()

    /**
     * The phone can't use the key behind the PIN any more, so no PIN opens this lock. Set by [checkPinKey] only, which
     * asks the secure hardware: typing wrong PINs can't bring this about. The one thing a wrong PIN is needed for is to
     * look at when the keys were made ([madeAfterFingerprint]), so a right PIN always goes first.
     */
    @Volatile var pinKeyLost = false
        private set

    /** A wrong PIN showed that the key was replaced by a version before this one ([madeAfterFingerprint]). */
    private var replacedKeySeen = false

    /** Asks the secure hardware whether the key behind the PIN still works. Off the main thread; deletes nothing. */
    fun checkPinKey(): PinKey {
        if (prefs.reload()) readAgain()
        if (!enabled) return PinKey.Good
        return pinKeeper.health { now ->
            val state = when (now) {
                PinSeal.Health.Good -> if (replacedKeySeen) PinKey.Lost else PinKey.Good
                PinSeal.Health.Unusable, PinSeal.Health.Gone -> PinKey.Lost
                PinSeal.Health.Busy -> if (busyForLong()) PinKey.Lost else PinKey.Busy
            }
            if (now != PinSeal.Health.Busy) prefs.edit().remove(K_PEPPER_BUSY_AT).remove(K_PEPPER_BUSY_BOOT).apply()
            pinKeyLost = state == PinKey.Lost
            state
        }
    }

    enum class PinKey { Good, Busy, Lost }

    /** The record couldn't be read when the app started, and now it can. The lock comes last: nothing opens in between. */
    private fun readAgain() {
        _reset = prefs.getString(K_RESET, null)
        _bio = prefs.contains(K_BIO_WRAPPED)
        val on = prefs.contains(K_PIN_WRAPPED)
        // No lock, or a reset to finish: both belong to a start.
        if (!on || _reset != null) StartAgain.now(appContext)
        _enabled = on
    }

    /**
     * Versions before this one made a new key when the old one was missing, and the PIN never worked again. The key is
     * made before fingerprint unlock can be turned on, so one that is younger than the fingerprint's is such a new one.
     */
    private fun madeAfterFingerprint(): Boolean = runCatching {
        if (!biometricEnabled) return false
        val ks = keyStore()
        val pepper = ks.getCreationDate(pepperName)?.time ?: return false
        val bio = ks.getCreationDate(bioAlias)?.time ?: return false
        pepper > bio
    }.getOrDefault(false)

    /** "Busy" since at least ten minutes, or since before the phone restarted: it isn't going to pass by itself. */
    private fun busyForLong(): Boolean {
        val now = clock()
        val since = prefs.getLong(K_PEPPER_BUSY_AT, -1L)
        if (since < 0) {
            prefs.edit().putLong(K_PEPPER_BUSY_AT, now).putInt(K_PEPPER_BUSY_BOOT, bootCount()).commit()
            return false
        }
        return prefs.getInt(K_PEPPER_BUSY_BOOT, -1) != bootCount() || now - since >= BUSY_TOO_LONG_MS
    }

    private val pinKeeper = PinKeeper(
        PinSeal(PhoneKeys()),
        load = { SavedPin(pepperName, saved(K_PIN_SALT), saved(K_PIN_WRAPPED), saved(K_PEPPER_CHECK)) },
        save = ::savePin,
        cleanUp = { deletePeppers(except = it) },
    )

    private inner class PhoneKeys : HardwareKeys {
        override fun find(name: String): SecretKey? {
            val ks = keyStore()
            (ks.getKey(name, null) as? SecretKey)?.let { return it }
            // Listed but not handed over: that isn't gone.
            check(!ks.containsAlias(name)) { "key not readable" }
            return null
        }

        override fun make(): String {
            val name = "${oldPepperAlias}_" + ByteArray(6).also(random::nextBytes).joinToString("") { "%02x".format(it) }
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, KEYSTORE)
            gen.init(KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_SIGN).build())
            gen.generateKey()
            return name
        }

        override fun isBusy(error: Throwable): Boolean = keystoreIsBusy(error)
    }

    // ---------------------------------------------------------------- fingerprint

    /** Whether the fingerprint may be used now, or the PIN is needed (after a restart or 72 hours). */
    fun pinRequired(): Boolean {
        val at = prefs.getLong(K_PIN_AT, -1L)
        val now = clock()
        return at < 0 || prefs.getInt(K_PIN_BOOT, -2) != bootCount() || now < at || now - at > PIN_EVERY_MS
    }

    private fun markPinUsed() {
        prefs.edit().putLong(K_PIN_AT, clock()).putInt(K_PIN_BOOT, bootCount()).apply()
    }

    /** A cipher for the fingerprint prompt that turns fingerprint unlock on. Only while unlocked and right after [allowFingerprint]. */
    fun biometricEnrolCipher(): Cipher? {
        if (!fingerprintPass.take() || !isOpen) return null
        enrolment.give()
        return runCatching {
            deleteKey(bioAlias)
            val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
            gen.init(
                KeyGenParameterSpec.Builder(bioAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setUserAuthenticationRequired(true)
                    // 0 = a fresh fingerprint match for every single use.
                    .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                    .setInvalidatedByBiometricEnrollment(true)
                    .build()
            )
            val key = gen.generateKey()
            Cipher.getInstance(AES_GCM).apply { init(Cipher.ENCRYPT_MODE, key) }
        }.getOrNull()
    }

    /** Finishes turning fingerprint unlock on with the cipher the prompt unlocked. */
    fun finishBiometricEnrol(cipher: Cipher): Boolean {
        if (!enrolment.take()) return false
        return runCatching {
            val ct = vaultKey.use { cipher.doFinal(it) } ?: return false
            check(prefs.edit().putString(K_BIO_WRAPPED, b64(cipher.iv + ct)).commit())
            _bio = true
        }.isSuccess
    }

    fun disableBiometric() {
        deleteKey(bioAlias)
        prefs.edit().remove(K_BIO_WRAPPED).commit()
        _bio = false
    }

    /**
     * A cipher for the unlock prompt, or null when fingerprint unlock is off, the PIN is due or the key can't be used.
     * With [pinKeyLost] the fingerprint is the only way in, so then neither a PIN that is due nor a wait after wrong
     * PINs stands in its way. Never deletes anything: the fingerprint copy may be the last one.
     */
    fun biometricUnlockCipher(): Cipher? {
        if (!biometricEnabled || (!pinKeyLost && (pinRequired() || lockoutRemaining() > 0))) return null
        val data = saved(K_BIO_WRAPPED) ?: return null
        fingerprintsChanged = false
        return try {
            val key = keyStore().getKey(bioAlias, null) as? SecretKey ?: return null
            Cipher.getInstance(AES_GCM).apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, IV_LEN)) }
        } catch (e: KeyPermanentlyInvalidatedException) {
            fingerprintsChanged = true
            null
        } catch (e: Exception) {
            null
        }
    }

    /**
     * The PIN just opened the vault, so the fingerprint copy isn't the last way in. If a fingerprint was added on the
     * phone, its key never works again: fingerprint unlock goes off, and can be turned on again in Settings.
     */
    private fun dropFingerprintsChanged() {
        if (!biometricEnabled) return
        try {
            val data = saved(K_BIO_WRAPPED) ?: return
            val key = keyStore().getKey(bioAlias, null) as? SecretKey ?: return
            Cipher.getInstance(AES_GCM).init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, data, 0, IV_LEN))
        } catch (e: KeyPermanentlyInvalidatedException) {
            disableBiometric()
        } catch (_: Exception) {
            // Busy, or something else that may pass: leave it.
        }
    }

    /** The last [biometricUnlockCipher] gave nothing because a fingerprint was added or removed on the phone. */
    var fingerprintsChanged = false
        private set

    /** Opens the vault with the cipher a strong fingerprint match unlocked. A faked "success" can't do this. */
    fun unlockWithBiometric(cipher: Cipher): Boolean {
        val data = saved(K_BIO_WRAPPED) ?: return false
        val key = runCatching { cipher.doFinal(data, IV_LEN, data.size - IV_LEN) }.getOrNull() ?: return false
        if (key.size != 32) return false
        if (!pinKeyLost) failedAttempts = 0
        fingerprintPass.drop()
        vaultKey.set(key)
        prefs.opened()
        key.fill(0)
        return true
    }

    // ---------------------------------------------------------------- vault

    /** Wipes the vault key from memory: the app is locked. */
    fun close() {
        fingerprintPass.drop()
        enrolment.drop()
        vaultKey.wipe()
    }

    /**
     * Turns the lock off and forgets every key. Decrypt what you need with [open] first, and save it. Throws when "off"
     * can't be saved: the lock is still on then, its PIN and its fingerprint go on working, and an open vault stays open,
     * so what was decrypted for this can be sealed again.
     */
    override fun disable(): Unit = pinKeeper.alone {
        // On the disk before any key goes: a lock that comes back without its keys would refuse every PIN.
        if (!prefs.edit().clear().putBoolean(K_KEYS_LEFT, true).commit()) throw LockStillOnException()
        close()
        replacedKeySeen = false
        pinKeyLost = false
        _reset = null
        _enabled = false
        _bio = false
        // The lock is off now, whatever becomes of its keys: only [LockStillOnException] may say that it is still on.
        runCatching { forgetKeys() }
    }

    /**
     * Turns the lock off after its PIN was confirmed. [unseal] first saves without the lock everything it sealed, and
     * throws when it can't. Refused when the app locked since the PIN was checked: what is still sealed couldn't be opened,
     * and would be lost with the lock. After any failure the lock is still on, and [sealAgain] runs; what that can't do
     * while locked belongs to the next unlock. Inline, so that both may suspend.
     */
    inline fun turnOff(sealAgain: () -> Unit = {}, unseal: () -> Unit = {}) {
        if (!isOpen) throw LockStillOnException()
        try {
            unseal()
            if (!isOpen) throw LockStillOnException()
            disable()
        } catch (e: Exception) {
            runCatching { sealAgain() }
            throw e
        }
    }

    /** The keys of a lock that is off. What can't be done now, or was cut off, is done at the next start. */
    private fun forgetKeys() = pinKeeper.alone {
        // A new PIN was chosen meanwhile.
        if (prefs.contains(K_PIN_WRAPPED)) return@alone
        // Only the copy says "off" so far. If that got lost, the old lock would be back: it has to open then.
        if (!prefs.inBoth && !(prefs.edit().putBoolean(K_KEYS_LEFT, true).commit() && prefs.inBoth)) return@alone
        deleteKey(bioAlias)
        deletePeppers(except = null)
        val left = runCatching { keyStore().aliases().toList().any { it == bioAlias || isPepper(it) } }.getOrDefault(true)
        if (!left) prefs.edit().remove(K_KEYS_LEFT).commit()
    }

    /** Encrypts [plain] with the vault key. Only while unlocked. */
    fun seal(plain: String): String? {
        return vaultKey.use { SEALED_PREFIX + b64(PinSeal.aesEncrypt(it, plain.toByteArray(Charsets.UTF_8))) }
    }

    /** Decrypts what [seal] made, or null while locked. */
    fun open(sealed: String): String? {
        if (!isSealed(sealed)) return null
        return vaultKey.use { key ->
            runCatching { String(PinSeal.aesDecrypt(key, unb64(sealed.removePrefix(SEALED_PREFIX))), Charsets.UTF_8) }.getOrNull()
        }
    }

    // ---------------------------------------------------------------- lockout

    private var failedAttempts: Int
        get() = prefs.getInt(K_FAILED, 0)
        set(v) { prefs.edit().putInt(K_FAILED, v).commit() }

    /**
     * Measured with the monotonic clock so changing the date or time can't end it. After a reboot the
     * remaining time continues from the last checkpoint.
     */
    private fun startLockout(durationMs: Long) {
        prefs.edit()
            .putLong(K_LOCKOUT_REMAINING, durationMs)
            .putLong(K_LOCKOUT_BASE, clock())
            .putInt(K_LOCKOUT_BOOT, bootCount())
            .commit()
    }

    private fun clearLockout() {
        prefs.edit().remove(K_LOCKOUT_REMAINING).remove(K_LOCKOUT_BASE).remove(K_LOCKOUT_BOOT).commit()
    }

    /** Milliseconds of wrong-PIN wait left (0 when none). */
    fun lockoutRemaining(): Long {
        val remaining = prefs.getLong(K_LOCKOUT_REMAINING, 0L)
        if (remaining <= 0L) return 0L
        val now = clock()
        val base = prefs.getLong(K_LOCKOUT_BASE, now)
        val rebooted = prefs.getInt(K_LOCKOUT_BOOT, -1) != bootCount() || now < base
        val left = if (rebooted) remaining else (remaining - (now - base)).coerceAtLeast(0L)
        val edit = prefs.edit()
        if (left <= 0L) edit.remove(K_LOCKOUT_REMAINING).remove(K_LOCKOUT_BASE).remove(K_LOCKOUT_BOOT)
        else edit.putLong(K_LOCKOUT_REMAINING, left).putLong(K_LOCKOUT_BASE, now).putInt(K_LOCKOUT_BOOT, bootCount())
        edit.apply()
        return left
    }

    // ---------------------------------------------------------------- helpers

    /** The name of every version before; later ones are this and something random. */
    private val oldPepperAlias get() = "${aliasPrefix}_lock_pepper"
    private fun isPepper(alias: String) = alias == oldPepperAlias || (alias.startsWith("${oldPepperAlias}_") && RANDOM.matches(alias.removePrefix("${oldPepperAlias}_")))
    private val pepperName: String get() = prefs.getString(K_PEPPER, null) ?: oldPepperAlias
    private val bioAlias get() = "${aliasPrefix}_lock_biometric"

    private fun keyStore() = KeyStore.getInstance(KEYSTORE).apply { load(null) }
    private fun deleteKey(alias: String) { runCatching { keyStore().deleteEntry(alias) } }

    /** Also clears up what a PIN change that was cut off left behind. */
    private fun deletePeppers(except: String?) {
        val names = runCatching { keyStore().aliases().toList() }.getOrDefault(emptyList())
        names.filter { isPepper(it) && it != except }.forEach(::deleteKey)
    }

    private fun saved(name: String): ByteArray? = prefs.getString(name, null)?.let { runCatching { unb64(it) }.getOrNull() }

    private fun bootCount(): Int =
        runCatching { android.provider.Settings.Global.getInt(appContext.contentResolver, android.provider.Settings.Global.BOOT_COUNT) }.getOrDefault(-1)

    private fun b64(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun unb64(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)

    // Last, when everything above is there.
    init {
        if (!_enabled && prefs.contains(K_KEYS_LEFT)) Thread({ runCatching { forgetKeys() } }, KEYS_THREAD).start()
    }

    companion object {
        internal const val KEYS_THREAD = "lock-keys"
        private val RANDOM = Regex("[0-9a-f]{12}")

        /** The one write that switches to a new PIN. With [newLock] the fingerprint copy, the wrong tries and the waits go in it. */
        internal fun writePin(prefs: SharedPreferences, sealed: PinSeal.Sealed, length: Int, newLock: Boolean, text: (ByteArray) -> String): Boolean {
            val edit = prefs.edit()
                .putString(K_PIN_SALT, text(sealed.salt))
                .putString(K_PIN_WRAPPED, text(sealed.wrapped))
                .putInt(K_PIN_LENGTH, length)
                .putString(K_PEPPER, sealed.keyName)
                .putString(K_PEPPER_CHECK, text(sealed.check))
                .remove(K_PEPPER_BUSY_AT).remove(K_PEPPER_BUSY_BOOT)
            if (newLock) for (old in listOf(K_KEYS_LEFT, K_BIO_WRAPPED, K_FAILED, K_LOCKOUT_REMAINING, K_LOCKOUT_BASE, K_LOCKOUT_BOOT)) edit.remove(old)
            return edit.commit()
        }

        const val PIN_MIN = 6
        const val PIN_MAX = 12
        const val SEALED_PREFIX = "vault1:"
        fun isSealed(value: String) = value.startsWith(SEALED_PREFIX)

        private const val KEYSTORE = "AndroidKeyStore"
        private const val AES_GCM = "AES/GCM/NoPadding"
        private const val IV_LEN = PinSeal.IV_LEN
        private const val MAX_TRIES = 5
        private const val BUSY_TOO_LONG_MS = 10L * 60 * 1000
        private const val PIN_EVERY_MS = 72L * 60 * 60 * 1000
        private const val PASS_MS = 30_000L
        private const val ENROL_MS = 5L * 60 * 1000

        private const val K_PIN_SALT = "pin_salt"
        private const val K_PIN_WRAPPED = "pin_wrapped_key"
        private const val K_PIN_LENGTH = "pin_length"
        private const val K_PEPPER = "pepper_name"
        private const val K_PEPPER_CHECK = "pepper_check"
        private const val K_PEPPER_BUSY_AT = "pepper_busy_elapsed"
        private const val K_PEPPER_BUSY_BOOT = "pepper_busy_boot"
        private const val K_BIO_WRAPPED = "bio_wrapped_key"
        /** Turned off, and the keys may still be there. */
        private const val K_KEYS_LEFT = "keys_left"
        private const val K_PIN_AT = "pin_used_elapsed"
        private const val K_PIN_BOOT = "pin_used_boot"
        private const val K_RESET = "reset"
        private const val K_FAILED = "pin_failed"
        private const val K_LOCKOUT_REMAINING = "lockout_remaining"
        private const val K_LOCKOUT_BASE = "lockout_base_elapsed"
        private const val K_LOCKOUT_BOOT = "lockout_boot"
    }
}

/** "Off" couldn't be saved: the lock is still on, and works as before. */
class LockStillOnException : java.io.IOException("The lock couldn't be turned off")

/** Good for one time, and only for [lastsMs] by the clock [now], which has to go on in standby and never back. */
internal class OncePass(private val lastsMs: Long, private val now: () -> Long) {
    private var givenAt: Long? = null

    @Synchronized fun give() { givenAt = now() }
    @Synchronized fun drop() { givenAt = null }

    @Synchronized fun take(): Boolean {
        val at = givenAt ?: return false
        givenAt = null
        return now() - at in 0..lastsMs
    }
}
