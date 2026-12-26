package com.vknxworks.mailctrl.ui.lock

import androidx.compose.ui.layout.layout
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import android.widget.Toast
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.container
import com.vknxworks.mailctrl.data.lock.LockReset
import com.vknxworks.mailctrl.data.lock.LockVault
import com.vknxworks.mailctrl.data.lock.OwnerKey
import com.vknxworks.mailctrl.ui.components.CtrlAlertDialog
import com.vknxworks.mailctrl.ui.components.LoadingView
import com.vknxworks.mailctrl.ui.components.PillButton
import com.vknxworks.mailctrl.ui.components.GuardedScreen
import com.vknxworks.mailctrl.ui.theme.CtrlColors
import com.vknxworks.mailctrl.ui.theme.CtrlType
import com.vknxworks.mailctrl.ui.theme.pulseBackground
import javax.crypto.Cipher
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * App lock state: whether the app is unlocked, and when it locks again. The secrets live in [LockVault].
 * Locking wipes the vault key from memory, so drafts can't be read until the next unlock.
 */
object AppLock {
    var unlocked by mutableStateOf(false)
        private set

    /** Goes up every time the app locks, so the lock screen offers the fingerprint once per lock. */
    var lockCount by mutableIntStateOf(0)
        private set

    /** A PIN screen shown on top of the app: turning the lock on or off, or changing the PIN. */
    var request by mutableStateOf<PinRequest?>(null)

    /** Opened with the fingerprint because the PIN's key is lost: a PIN has to be chosen before the app shows anything. */
    var renewing by mutableStateOf(false)

    /** Set by the app: wipes the vault key. */
    var onLocked: () -> Unit = {}

    /** Set by an open chat: keeps the unsent text as a draft before locking closes it. */
    var saveBeforeLock: (() -> Unit)? = null

    /**
     * Goes up every time you come back to the app after really leaving it (not for the fingerprint prompt
     * itself), so the lock screen offers the fingerprint again on every return, not just once per lock.
     */
    var returns by mutableIntStateOf(0)
        private set

    /** The fingerprint or screen lock prompt that is open right now, if any. */
    private var promptSignal: CancellationSignal? = null
    private var promptStartedAt = 0L
    private var promptGeneration = 0

    /**
     * A prompt is open. Some phones drop a prompt without ever answering (for example one asked for while
     * the app was still coming back on screen); such a prompt stops counting after a minute, and asking
     * again always replaces it, so it can never block fingerprint unlock until the app is closed.
     */
    private val authenticating: Boolean
        get() = promptSignal != null && SystemClock.elapsedRealtime() - promptStartedAt < PROMPT_STALE_MS

    private const val PROMPT_STALE_MS = 60_000L

    /**
     * Starts tracking a new prompt, replacing one that is still marked as open (its late answer, if any, is
     * ignored). The returned check is true once, and only for the newest prompt.
     */
    private fun openPrompt(): Pair<CancellationSignal, () -> Boolean> {
        promptSignal?.let { runCatching { it.cancel() } }
        val generation = ++promptGeneration
        val signal = CancellationSignal()
        promptSignal = signal
        promptStartedAt = SystemClock.elapsedRealtime()
        val finish: () -> Boolean = {
            if (generation != promptGeneration || promptSignal !== signal) {
                false
            } else {
                promptSignal = null
                true
            }
        }
        return signal to finish
    }

    private var backgroundAt = 0L
    private var expectReturnAt = 0L

    /**
     * The app itself is opening another app (camera, gallery, file picker, share sheet, a file to
     * view). That trip doesn't count as leaving, so you don't have to unlock again when you come back.
     */
    fun expectReturn() {
        expectReturnAt = SystemClock.elapsedRealtime()
    }

    /** The current trip away was started by the app itself (camera, picker, share sheet …). */
    var exemptTrip = false
        private set

    fun onBackground(enabled: Boolean, timeoutMillis: Long) {
        if (authenticating) return
        // Left without choosing a PIN: closed again, and the fingerprint opens it next time as well.
        if (renewing) lock()
        backgroundAt = SystemClock.elapsedRealtime()
        // Only right after the app opened something itself; leaving later still counts.
        exemptTrip = expectReturnAt > 0 && backgroundAt - expectReturnAt < 5_000
        expectReturnAt = 0L
        // "As soon as you leave" locks right away, so the key is gone while the app is in the background.
        if (enabled && unlocked && timeoutMillis == 0L && !exemptTrip) lock()
    }

    fun onForeground(enabled: Boolean, timeoutMillis: Long) {
        val since = backgroundAt
        val exempt = exemptTrip
        backgroundAt = 0L
        expectReturnAt = 0L
        exemptTrip = false
        if (since > 0) returns++
        if (!enabled || !unlocked || since <= 0 || timeoutMillis < 0) return
        // A trip the app started still locks if you stay away long: after 5 minutes, or the chosen time if longer.
        val limit = if (exempt) maxOf(timeoutMillis, EXEMPT_TRIP_MAX) else timeoutMillis
        if (SystemClock.elapsedRealtime() - since >= limit) lock()
    }

    private const val EXEMPT_TRIP_MAX = 5 * 60_000L

    fun lock() {
        unlocked = false
        renewing = false
        lockCount++
        request = null
        saveBeforeLock?.let { runCatching(it) }
        onLocked()
    }

    fun markUnlocked() {
        backgroundAt = 0L
        renewing = false
        unlocked = true
    }

    /** Only class 3 ("strong") biometrics: camera-only face unlock can be fooled by a photo. */
    fun biometricAvailable(context: Context): Boolean = runCatching {
        context.getSystemService(BiometricManager::class.java)
            ?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    }.getOrDefault(false)

    /**
     * Shows the fingerprint prompt for [cipher], a Keystore key that only works after a strong match.
     * [onSuccess] gets the unlocked cipher; [onError] gets a message, or null when cancelled.
     */
    fun biometricPrompt(
        activity: Activity,
        title: String,
        subtitle: String,
        cipher: Cipher,
        onError: (String?) -> Unit = {},
        onSuccess: (Cipher) -> Unit,
    ) {
        // Replaces a prompt that is still marked as open; its late answer (if any) is ignored.
        val (signal, finish) = openPrompt()
        try {
            val prompt = BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
                .setNegativeButton(activity.getString(R.string.lock_use_pin), activity.mainExecutor) { _, _ ->
                    if (finish()) onError(null)
                }
                .build()
            prompt.authenticate(
                BiometricPrompt.CryptoObject(cipher),
                signal,
                activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        if (!finish()) return
                        val c = result.cryptoObject?.cipher
                        if (c != null) onSuccess(c) else onError(activity.getString(R.string.lock_fingerprint_key_failed))
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (!finish()) return
                        val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                            errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        onError(if (cancelled) null else errString.toString())
                    }
                },
            )
        } catch (e: Exception) {
            if (finish()) onError(e.message ?: activity.getString(R.string.lock_fingerprint_prompt_failed))
        }
    }

    /**
     * The phone's own PIN, pattern or password, for "Forgot PIN?". [cipher] comes from [LockVault.ownerCipher]
     * and only works once the screen lock that was linked to this app lock was entered, so that is what decides,
     * not the prompt's word. [onResult] gets null when confirmed, or an error message; cancelling calls
     * [onCancel] instead.
     */
    fun screenLockAuthenticate(activity: Activity, cipher: Cipher, onCancel: () -> Unit, onResult: (String?) -> Unit) {
        // Replaces a prompt that is still marked as open; its late answer (if any) is ignored.
        val (signal, finish) = openPrompt()
        try {
            val prompt = BiometricPrompt.Builder(activity)
                .setTitle(activity.getString(R.string.lock_reset_prompt_title))
                .setSubtitle(activity.getString(R.string.lock_reset_prompt_subtitle))
                .setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(BiometricPrompt.CryptoObject(cipher), signal, activity.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (!finish()) return
                    onResult(if (OwnerKey.proves(result.cryptoObject?.cipher)) null else activity.getString(R.string.lock_prompt_failed))
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (!finish()) return
                    // Cancelled: just back to the lock screen, without an error message.
                    val cancelled = errorCode == BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                    if (cancelled) onCancel() else onResult(errString.toString())
                }
            })
        } catch (e: Exception) {
            if (finish()) onResult(e.message ?: activity.getString(R.string.lock_prompt_failed))
        }
    }
}

/**
 * Waits until the app is really back on screen: resumed, with its window focused. A prompt asked for earlier
 * (while the app is still coming back from the background) is dropped by the system, on some phones without
 * any answer, which used to leave fingerprint unlock not working until the app was closed.
 */
suspend fun awaitOnScreen(lifecycle: Lifecycle, windowInfo: WindowInfo) {
    lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
    snapshotFlow { windowInfo.isWindowFocused }.first { it }
}

/** What a PIN screen on top of the app is for. */
enum class PinRequest { ENABLE, CHANGE, DISABLE, FINGERPRINT }

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Shows [content] only while the app is unlocked (or the lock is off). */
@Composable
fun AppLockGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val texts = LocalResources.current
    val c = context.container
    // "Forgot PIN?" is erasing, or was cut off and goes on first: nothing to see until it's done.
    if (c.vault.unfinishedReset != null) {
        Box(Modifier.fillMaxSize())
        return
    }
    // Also when they can't be read: the careful ones count then, and the app says so once it's unlocked.
    val loaded by c.settings.loaded.collectAsState()
    if (!loaded) {
        LoadingView()
        return
    }
    val vault = c.vault
    val activity = context.findActivity()
    when {
        // Locking while the screen is closing (Back on the first screen, swiped from Recents): nothing new
        // is shown on a window that's going away; the app is locked and opens locked next time.
        vault.enabled && !AppLock.unlocked && (activity?.isFinishing == true || activity?.isDestroyed == true) ->
            Box(Modifier.fillMaxSize().pulseBackground())
        vault.enabled && !AppLock.unlocked && AppLock.renewing -> PinSetupScreen(
            vault = vault,
            title = stringResource(R.string.lock_renew_title),
            intro = stringResource(R.string.lock_renew_intro, LockVault.PIN_MIN),
            verifyCurrent = false,
            cancellable = false,
            onDone = { pin ->
                check(withContext(Dispatchers.Default) { vault.changePin(pin) }) { "locked" }
                // Locked while the PIN was being saved: the new PIN counts, and it is asked for now.
                if (vault.isOpen) c.onUnlocked() else AppLock.lock()
            },
            onCancel = {},
        )
        vault.enabled && !AppLock.unlocked -> PinLockScreen()
        else -> Box(Modifier.fillMaxSize()) {
            content()
            when (AppLock.request) {
                PinRequest.ENABLE -> PinSetupScreen(
                    vault = vault,
                    title = stringResource(R.string.lock_choose_title),
                    intro = stringResource(R.string.lock_choose_intro, LockVault.PIN_MIN),
                    verifyCurrent = false,
                    cancellable = true,
                    onDone = { pin -> c.enableLock(pin); AppLock.request = null },
                    onCancel = { AppLock.request = null },
                )
                PinRequest.CHANGE -> PinSetupScreen(
                    vault = vault,
                    title = stringResource(R.string.lock_change_title),
                    intro = stringResource(R.string.lock_change_intro, LockVault.PIN_MIN),
                    verifyCurrent = true,
                    cancellable = true,
                    onDone = { pin ->
                        // Locked meanwhile: the old PIN stays, and saying nothing would look as if the new one counts.
                        check(withContext(Dispatchers.Default) { vault.changePin(pin) }) { "locked" }
                        AppLock.request = null
                    },
                    onCancel = { AppLock.request = null },
                )
                PinRequest.DISABLE -> PinSetupScreen(
                    vault = vault,
                    title = stringResource(R.string.lock_disable_title),
                    intro = stringResource(R.string.lock_disable_intro),
                    verifyCurrent = true,
                    verifyOnly = true,
                    cancellable = true,
                    onDone = { withContext(Dispatchers.Default) { c.disableLock() }; AppLock.request = null },
                    onCancel = { AppLock.request = null },
                )
                // With the PIN first: an app left open must not let somebody else's finger in for good.
                PinRequest.FINGERPRINT -> PinSetupScreen(
                    vault = vault,
                    title = stringResource(R.string.lock_fingerprint_enable_title),
                    intro = "",
                    verifyCurrent = true,
                    verifyOnly = true,
                    cancellable = true,
                    checkPin = vault::allowFingerprint,
                    failed = R.string.lock_fingerprint_setup_failed,
                    onDone = {
                        // A fresh key each time, bound to the fingerprints the phone knows now.
                        val cipher = checkNotNull(withContext(Dispatchers.Default) { vault.biometricEnrolCipher() })
                        AppLock.biometricPrompt(
                            checkNotNull(activity), texts.getString(R.string.lock_fingerprint_enable_title), texts.getString(R.string.lock_fingerprint_enable_subtitle), cipher,
                            onError = { if (it != null) Toast.makeText(context, it, Toast.LENGTH_LONG).show() },
                        ) { unlocked ->
                            if (!vault.finishBiometricEnrol(unlocked)) Toast.makeText(context, R.string.lock_fingerprint_setup_failed, Toast.LENGTH_SHORT).show()
                        }
                        AppLock.request = null
                    },
                    onCancel = { AppLock.request = null },
                )
                null -> Unit
            }
        }
    }
}

@Composable
private fun LockFrame(title: String, message: String, error: String?, actions: @Composable () -> Unit) {
    val activity = LocalContext.current.findActivity()
    BackHandler { activity?.moveTaskToBack(true) }
    // No other app's floating window over the lock screen, and no reading it by apps that aren't accessibility tools.
    com.vknxworks.mailctrl.ui.components.GuardedScreen(sensitive = true)
    Surface(Modifier.fillMaxSize().pulseBackground(), color = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground) {
        // Scrolls when it doesn't fit (the phone on its side, large text): the way back in may not be below the edge.
        Box(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(32.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier.widthIn(max = 360.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                LockBadge()
                Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center) }
                actions()
            }
        }
    }
}

@Composable
private fun LockBadge() {
    Box(
        Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(CtrlColors.Accent),
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.Outlined.Lock, null, Modifier.size(30.dp), tint = CtrlColors.OnAccent) }
}

/** The lock screen: PIN pad, fingerprint, and "Forgot PIN?". */
@Composable
private fun PinLockScreen() {
    val context = LocalContext.current
    val texts = LocalResources.current
    val resources = LocalResources.current
    val c = context.container
    val vault = c.vault
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val shake = remember { Animatable(0f) }
    var pin by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var lockout by remember { mutableLongStateOf(vault.lockoutRemaining()) }
    var forgetting by rememberSaveable { mutableStateOf(ForgotStep.NONE) }
    // The key behind the PIN can't be used, so no PIN opens this lock; what it protects is still there.
    var keyLost by remember { mutableStateOf(vault.pinKeyLost) }
    var tryPin by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    // The fingerprint was asked for and can't open it either.
    var fingerprintFailed by remember { mutableStateOf(false) }
    val bioAvailable = remember(AppLock.lockCount, AppLock.returns) {
        vault.biometricEnabled && AppLock.biometricAvailable(context) && !vault.pinRequired()
    }

    LaunchedEffect(lockout > 0) {
        while (lockout > 0) {
            delay(500)
            lockout = vault.lockoutRemaining()
        }
    }

    fun askFingerprint() {
        val a = activity ?: return
        // Locked while leaving (Back on the first screen, swiped away): no prompt for a closing screen.
        if (a.isFinishing || a.isDestroyed) return
        val cipher = vault.biometricUnlockCipher() ?: run {
            message = when {
                vault.fingerprintsChanged -> resources.getString(if (vault.pinKeyLost) R.string.lock_lost_fingerprint_changed else R.string.lock_fingerprint_changed)
                vault.pinKeyLost -> resources.getString(R.string.lock_lost_fingerprint_failed)
                else -> null
            }
            if (vault.pinKeyLost) fingerprintFailed = true
            return
        }
        AppLock.biometricPrompt(a, resources.getString(R.string.lock_fingerprint_title), resources.getString(R.string.lock_fingerprint_subtitle), cipher, onError = { message = it }) { unlocked ->
            when {
                !vault.unlockWithBiometric(unlocked) -> {
                    message = resources.getString(if (vault.pinKeyLost) R.string.lock_lost_fingerprint_failed else R.string.lock_fingerprint_failed)
                    if (vault.pinKeyLost) fingerprintFailed = true
                }
                vault.pinKeyLost -> AppLock.renewing = true
                else -> c.onUnlocked()
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val windowInfo = LocalWindowInfo.current
    // Offered on every lock and every time you come back to the lock screen, once the app is really on screen.
    LaunchedEffect(AppLock.lockCount, AppLock.returns) {
        // Asked of the secure hardware itself, before any PIN: a phone update can make the key behind it useless.
        keyLost = withContext(Dispatchers.Default) { vault.checkPinKey() } == LockVault.PinKey.Lost
        if (keyLost || !bioAvailable) return@LaunchedEffect
        awaitOnScreen(lifecycle, windowInfo)
        askFingerprint()
    }

    fun submit() {
        if (checking || lockout > 0 || pin.length < LockVault.PIN_MIN) return
        val entered = pin
        checking = true
        scope.launch {
            // Slow on purpose (it makes guessing slow too), so off the main thread.
            val result = withContext(Dispatchers.Default) { vault.unlockWithPin(entered) }
            checking = false
            pin = ""
            when (result) {
                LockVault.PinResult.Ok -> c.onUnlocked()
                LockVault.PinResult.NotTried -> {
                    keyLost = withContext(Dispatchers.Default) { vault.checkPinKey() } == LockVault.PinKey.Lost
                    tryPin = false
                    message = if (keyLost) null else resources.getString(R.string.lock_no_answer)
                }
                LockVault.PinResult.Wrong, LockVault.PinResult.LockedOut -> {
                    keyLost = withContext(Dispatchers.Default) { vault.checkPinKey() } == LockVault.PinKey.Lost
                    if (keyLost) tryPin = false
                    lockout = vault.lockoutRemaining()
                    message = if (keyLost) null else resources.getString(R.string.lock_wrong_pin)
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    for (x in listOf(18f, -14f, 10f, -6f, 0f)) shake.animateTo(x, tween(45))
                }
            }
        }
    }

    val activityForBack = activity
    BackHandler { activityForBack?.moveTaskToBack(true) }
    if (keyLost && !tryPin) {
        val fingerprint = vault.biometricEnabled && AppLock.biometricAvailable(context)
        LockFrame(
            title = stringResource(R.string.lock_locked),
            message = stringResource(R.string.lock_key_lost) + " " +
                stringResource(if (fingerprint && !fingerprintFailed) R.string.lock_key_lost_fingerprint else R.string.lock_key_lost_forgot),
            error = message,
        ) {
            if (fingerprint) PillButton(
                stringResource(R.string.lock_use_fingerprint),
                onClick = { message = null; askFingerprint() },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Outlined.Fingerprint,
            )
            TextButton(
                enabled = !asking,
                onClick = {
                    asking = true
                    message = null
                    scope.launch {
                        keyLost = withContext(Dispatchers.Default) { vault.checkPinKey() } == LockVault.PinKey.Lost
                        asking = false
                        if (keyLost) message = resources.getString(R.string.lock_key_still_lost)
                    }
                },
            ) { Text(stringResource(R.string.lock_try_again), color = CtrlColors.AccentText) }
            TextButton(onClick = { message = null; tryPin = true }) { Text(stringResource(R.string.lock_try_pin), color = CtrlColors.AccentText) }
            // Only when the fingerprint doesn't do: this loses something.
            if (!fingerprint || fingerprintFailed) {
                TextButton(onClick = { scope.launch { forgetting = firstForgotStep(vault) } }) { Text(stringResource(R.string.lock_forgot), color = CtrlColors.Muted) }
            }
        }
    } else PinPadScreen(
        title = stringResource(R.string.lock_locked),
        message = when {
            lockout > 0 -> stringResource(R.string.lock_too_many, ((lockout + 999) / 1000).toInt())
            message != null -> message!!
            vault.biometricEnabled && vault.pinRequired() -> stringResource(R.string.lock_pin_due)
            else -> stringResource(R.string.lock_enter_pin)
        },
        isError = lockout > 0 || message != null,
        pin = pin,
        shake = shake.value,
        checking = checking,
        enabled = lockout == 0L && !checking,
        onDigit = { d ->
            if (pin.length < LockVault.PIN_MAX) {
                message = null
                pin += d
                if (pin.length == vault.pinLength) submit()
            }
        },
        onBackspace = { pin = pin.dropLast(1) },
        onConfirm = ::submit,
        showConfirm = pin.length >= LockVault.PIN_MIN && pin.length != vault.pinLength,
        onBiometric = if (bioAvailable) ({ askFingerprint() }) else null,
        bottom = {
            // With the PIN's key lost, this would delete what can still be saved.
            if (keyLost) TextButton(onClick = { message = null; tryPin = false }) { Text(stringResource(R.string.lock_cancel), color = CtrlColors.Muted) }
            else TextButton(onClick = { scope.launch { forgetting = firstForgotStep(vault) } }) { Text(stringResource(R.string.lock_forgot)) }
        },
    )
    ForgotPinDialogs(
        step = forgetting,
        onStep = { forgetting = it },
        vault = vault,
        title = stringResource(R.string.lock_forgot_title),
        confirmBody = stringResource(R.string.lock_forgot_body),
        eraseBody = stringResource(R.string.lock_erase_body),
        onError = { message = it },
        onErase = { c.resetLock(LockReset.ERASE) },
    ) {
        c.resetLock(LockReset.KEEP)
    }
}

/** Which "Forgot PIN?" question is showing. */
enum class ForgotStep { NONE, CONFIRM, ERASE, ERASE_SURE }

/** The first question: confirming with the screen lock when it can prove something, otherwise erasing. */
suspend fun firstForgotStep(vault: LockVault): ForgotStep =
    if (withContext(Dispatchers.IO) { vault.ownerCipher() } != null) ForgotStep.CONFIRM else ForgotStep.ERASE

/**
 * "Forgot PIN?". With the screen lock that was linked to the app lock, [onConfirmed] keeps what the app has.
 * Without it, whoever holds the phone could be anybody: then the lock only goes together with everything the
 * app keeps, after saying what that is and asking twice.
 */
@Composable
fun ForgotPinDialogs(
    step: ForgotStep,
    onStep: (ForgotStep) -> Unit,
    vault: LockVault,
    title: String,
    confirmBody: String,
    eraseBody: String,
    onError: (String) -> Unit,
    onErase: () -> Unit,
    onConfirmed: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    if (step == ForgotStep.NONE) return
    CtrlAlertDialog(
        onDismissRequest = { onStep(ForgotStep.NONE) },
        title = { Text(if (step == ForgotStep.ERASE_SURE) stringResource(R.string.lock_erase_sure_title) else title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                GuardedScreen()
                Text(
                    when (step) {
                        ForgotStep.CONFIRM -> confirmBody
                        ForgotStep.ERASE -> eraseBody
                        else -> stringResource(R.string.lock_erase_sure_body)
                    },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when (step) {
                    ForgotStep.ERASE -> onStep(ForgotStep.ERASE_SURE)
                    ForgotStep.ERASE_SURE -> {
                        onStep(ForgotStep.NONE)
                        onErase()
                    }
                    else -> scope.launch {
                        val cipher = withContext(Dispatchers.IO) { vault.ownerCipher() }
                        if (cipher == null) {
                            // The screen lock was removed while the question was open.
                            onStep(ForgotStep.ERASE)
                            return@launch
                        }
                        onStep(ForgotStep.NONE)
                        val a = context.findActivity() ?: return@launch
                        if (a.isFinishing || a.isDestroyed) return@launch
                        AppLock.screenLockAuthenticate(a, cipher, onCancel = {}) { error -> if (error == null) onConfirmed() else onError(error) }
                    }
                }
            }) {
                Text(
                    stringResource(
                        when (step) {
                            ForgotStep.CONFIRM -> R.string.lock_forgot_confirm
                            ForgotStep.ERASE -> R.string.lock_erase_continue
                            else -> R.string.lock_erase_confirm
                        },
                    ),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        },
        dismissButton = { TextButton(onClick = { onStep(ForgotStep.NONE) }) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * Choosing a PIN (twice), changing it (current, then new twice) or confirming it, to turn the lock off or the fingerprint
 * on. [onDone] runs in a coroutine; when it fails, the page stays and says [failed]. While a PIN is checked or saved, Back
 * and Cancel do nothing: it would go on underneath, and count.
 */
@Composable
private fun PinSetupScreen(
    vault: LockVault,
    title: String,
    intro: String,
    verifyCurrent: Boolean,
    cancellable: Boolean,
    onDone: suspend (String) -> Unit,
    onCancel: () -> Unit,
    verifyOnly: Boolean = false,
    checkPin: (String) -> LockVault.PinResult = vault::unlockWithPin,
    failed: Int = if (verifyOnly) R.string.lock_off_failed else R.string.lock_save_failed,
) {
    val context = LocalContext.current
    val texts = LocalResources.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val shake = remember { Animatable(0f) }
    // 0 = current PIN, 1 = new PIN, 2 = repeat new PIN
    var step by remember { mutableIntStateOf(if (verifyCurrent) 0 else 1) }
    var pin by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // Only checking the current PIN waits; choosing a new one after the fingerprint opened the lock does not.
    var lockout by remember { mutableLongStateOf(if (verifyCurrent) vault.lockoutRemaining() else 0L) }

    LaunchedEffect(lockout > 0) {
        while (lockout > 0) {
            delay(500)
            lockout = vault.lockoutRemaining()
        }
    }

    BackHandler {
        if (busy) return@BackHandler
        if (cancellable) onCancel() else activity?.moveTaskToBack(true)
    }

    fun wrong(text: String) {
        message = text
        pin = ""
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch { for (x in listOf(18f, -14f, 10f, -6f, 0f)) shake.animateTo(x, tween(45)) }
    }

    fun finish(newPin: String) {
        busy = true
        saving = true
        scope.launch {
            runCatching { onDone(newPin) }.onFailure {
                busy = false
                saving = false
                wrong(texts.getString(failed))
            }
        }
    }

    fun next() {
        if (busy || lockout > 0) return
        when (step) {
            0 -> {
                if (pin.length < LockVault.PIN_MIN) return
                val entered = pin
                busy = true
                scope.launch {
                    val result = withContext(Dispatchers.Default) { checkPin(entered) }
                    busy = false
                    if (result == LockVault.PinResult.Ok) {
                        pin = ""
                        message = null
                        if (verifyOnly) finish(entered) else step = 1
                    } else {
                        lockout = vault.lockoutRemaining()
                        wrong(texts.getString(if (result == LockVault.PinResult.NotTried) R.string.lock_no_answer else R.string.lock_wrong_pin))
                    }
                }
            }
            1 -> {
                if (pin.length < LockVault.PIN_MIN) return
                if (pin.toSet().size == 1 || "0123456789012".contains(pin) || "9876543210987".contains(pin)) {
                    wrong(texts.getString(R.string.lock_too_easy))
                    return
                }
                first = pin
                pin = ""
                message = null
                step = 2
            }
            else -> {
                if (pin != first) {
                    first = ""
                    step = 1
                    wrong(texts.getString(R.string.lock_mismatch))
                    return
                }
                finish(pin)
            }
        }
    }

    PinPadScreen(
        title = title,
        message = when {
            saving -> stringResource(R.string.lock_saving)
            lockout > 0 -> stringResource(R.string.lock_too_many, ((lockout + 999) / 1000).toInt())
            message != null -> message!!
            step == 0 -> stringResource(R.string.lock_current_pin)
            step == 1 -> intro
            else -> stringResource(R.string.lock_repeat_pin)
        },
        isError = !saving && (lockout > 0 || message != null),
        pin = pin,
        shake = shake.value,
        checking = busy,
        enabled = !busy && lockout == 0L,
        onDigit = { d -> if (pin.length < LockVault.PIN_MAX) { message = null; pin += d } },
        onBackspace = { pin = pin.dropLast(1) },
        onConfirm = ::next,
        showConfirm = pin.length >= LockVault.PIN_MIN,
        confirmLabel = stringResource(if (step == 2 || (step == 0 && verifyOnly)) R.string.lock_done else R.string.lock_next),
        bottom = { if (cancellable) TextButton(onClick = onCancel, enabled = !busy) { Text(stringResource(R.string.lock_cancel)) } },
    )
}

@Composable
internal fun PinPadScreen(
    title: String,
    message: String,
    isError: Boolean,
    pin: String,
    shake: Float,
    checking: Boolean,
    enabled: Boolean,
    onDigit: (Char) -> Unit,
    onBackspace: () -> Unit,
    onConfirm: () -> Unit,
    showConfirm: Boolean,
    confirmLabel: String = stringResource(R.string.lock_ok),
    /** Shows the fingerprint key (bottom left) while the PIN can't be confirmed yet. */
    onBiometric: (() -> Unit)? = null,
    bottom: @Composable () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    // No other app's floating window over the PIN pad, and no reading it by apps that aren't accessibility tools.
    com.vknxworks.mailctrl.ui.components.GuardedScreen(sensitive = true)
    Surface(Modifier.fillMaxSize().pulseBackground(), color = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground) {
        BoxWithConstraints(Modifier.fillMaxSize().systemBarsPadding()) {
            // Low and wide (the phone on its side): the digits next to the dots, or they would be below the edge.
            val low = maxHeight < 480.dp && maxWidth > maxHeight
            val gap = if (low) 8.dp else 12.dp
            val head: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
                    if (!low) {
                        LockBadge()
                        Spacer(Modifier.height(28.dp))
                    }
                    Text("VKNXWORKS · CTRL", style = CtrlType.Label.copy(letterSpacing = 0.18.em), color = CtrlColors.Muted)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = (-0.035).em),
                        color = CtrlColors.Text,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isError) CtrlColors.Error else CtrlColors.Muted,
                        textAlign = TextAlign.Center,
                        minLines = 2,
                        modifier = Modifier.widthIn(max = 340.dp).keepsHeight(),
                    )
                    Spacer(Modifier.height(28.dp))
                    Box(Modifier.height(20.dp).offset { IntOffset(shake.roundToInt(), 0) }, contentAlignment = Alignment.Center) {
                        if (checking) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = CtrlColors.AccentText)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                repeat(maxOf(pin.length, LockVault.PIN_MIN)) { i ->
                                    val cell = RoundedCornerShape(5.dp)
                                    Box(
                                        Modifier
                                            .size(14.dp)
                                            .clip(cell)
                                            .then(
                                                if (i < pin.length) Modifier.background(CtrlColors.Accent)
                                                else Modifier.border(2.dp, CtrlColors.PinEmpty, cell),
                                            ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            val keys: @Composable (Modifier) -> Unit = { modifier ->
                Column(
                    modifier.widthIn(max = 360.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(gap),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    listOf("123", "456", "789").forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEach { d ->
                                DigitKey(d.toString(), enabled, Modifier.weight(1f)) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onDigit(d)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                        val side = Modifier.weight(1f)
                        val bio = onBiometric
                        when {
                            // Confirm a PIN that isn't checked by itself (choosing one, or one of another length).
                            showConfirm || bio == null -> PadKey(
                                modifier = side,
                                enabled = enabled && showConfirm,
                                fill = if (enabled && showConfirm) CtrlColors.Accent else Color.Transparent,
                                border = if (enabled && showConfirm) null else CtrlColors.Outline,
                                onClick = onConfirm,
                            ) {
                                Text(
                                    confirmLabel,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (enabled && showConfirm) CtrlColors.OnAccent else CtrlColors.Inactive,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = MaterialTheme.typography.labelLarge.fontSize * 0.6f, maxFontSize = MaterialTheme.typography.labelLarge.fontSize, stepSize = 1.sp),
                                )
                            }
                            else -> PadKey(modifier = side, enabled = enabled, fill = Color.Transparent, border = CtrlColors.AccentText, onClick = { bio() }) {
                                Icon(Icons.Outlined.Fingerprint, stringResource(R.string.lock_use_fingerprint), Modifier.size(26.dp), tint = CtrlColors.AccentText)
                            }
                        }
                        DigitKey("0", enabled, Modifier.weight(1f)) {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onDigit('0')
                        }
                        PadKey(modifier = side, enabled = enabled && pin.isNotEmpty(), fill = Color.Transparent, border = null, onClick = onBackspace) {
                            Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.lock_delete), Modifier.size(24.dp), tint = CtrlColors.Muted)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    bottom()
                }
            }
            if (low) {
                Row(
                    Modifier.fillMaxSize().padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), contentAlignment = Alignment.Center) { head(Modifier.fillMaxWidth()) }
                    Box(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        CompositionLocalProvider(LocalKeyHeight provides 56.dp) { keys(Modifier) }
                    }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(start = 32.dp, end = 32.dp, top = 56.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    head(Modifier)
                    Spacer(Modifier.height(32.dp))
                    keys(Modifier)
                }
            }
        }
    }
}

/** As tall as the tallest it was at this width: a long message that goes away at the first digit doesn't move the keys under your finger. */
@Composable
internal fun Modifier.keepsHeight(): Modifier {
    val was = remember { TallestAtWidth() }
    return layout { content, room ->
        val p = content.measure(room)
        layout(p.width, was.with(room.maxWidth, p.height)) { p.place(0, 0) }
    }
}

internal class TallestAtWidth {
    private var width = -1
    private var height = 0

    fun with(atWidth: Int, tall: Int): Int {
        height = if (atWidth == width) maxOf(height, tall) else tall
        width = atWidth
        return height
    }
}

/** How tall the keys are: lower when the phone is on its side. */
private val LocalKeyHeight = compositionLocalOf { 68.dp }

private val KeyShape = RoundedCornerShape(22.dp)

@Composable
private fun PadKey(
    modifier: Modifier,
    enabled: Boolean,
    fill: Color,
    border: Color?,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .height(LocalKeyHeight.current)
            .background(fill, KeyShape)
            .then(if (border != null) Modifier.border(1.dp, border, KeyShape) else Modifier)
            // After the background: drawn inside the clip, it was gone once a pressed key had been disabled and enabled again.
            .clip(KeyShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun DigitKey(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    PadKey(modifier, enabled, CtrlColors.Surface, CtrlColors.Outline, onClick) {
        Text(label, style = CtrlType.Key, color = if (enabled) CtrlColors.Text else CtrlColors.Inactive)
    }
}
