package com.vknxworks.mailctrl

import android.content.Intent
import android.graphics.Color
import android.net.MailTo
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.webkit.WebView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.mailctrl.ui.components.ScreenPrivacy
import com.vknxworks.mailctrl.ui.components.SharedByYou
import com.vknxworks.mailctrl.ui.components.WindowPrivacy
import com.vknxworks.mailctrl.ui.components.say
import com.vknxworks.mailctrl.ui.lock.AppLock
import com.vknxworks.mailctrl.ui.lock.AppLockGate
import com.vknxworks.mailctrl.ui.nav.AppRoot
import com.vknxworks.mailctrl.ui.theme.MailCtrlTheme

/**
 * Whether this process has shown the app before. Opened from the recent apps after Android ended it, the app comes back
 * with its saved state: that is opening it too, turning the phone isn't.
 */
private var openedBefore = false

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val c = container
        // The app was opened: a password that a server refused may be sent once more.
        if (savedInstanceState == null || !openedBefore) c.trySignInsAgain()
        openedBefore = true
        handledIntents = savedInstanceState?.getStringArrayList("handled_intents").orEmpty()
        if (savedInstanceState == null || isNewIntent(intent)) {
            markHandled(intent)
            handleIntent(intent)
        }
        setContent {
            val settings by c.settings.settings.collectAsStateWithLifecycle()
            // Follows the device's dark/light setting, with see-through bars over the app's background.
            val dark = isSystemInDarkTheme()
            DisposableEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT)
                else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose { }
            }
            // "Hide in screenshots" (off by default); always on for the lock and PIN screens and password fields.
            val covered = (c.vault.enabled && !AppLock.unlocked) || AppLock.request != null
            val secure = settings.hideScreenshots || covered || ScreenPrivacy.forced > 0
            // "Hide in recent apps" (off by default). With the app lock on, Recents always shows a blank card:
            // a preview there would show your mail without the PIN.
            WindowPrivacy(this, secure, hideRecents = settings.hideRecents || c.vault.enabled)
            MailCtrlTheme(dark) {
                AppLockGate { AppRoot() }
            }
        }
        warmUpViewer()
    }

    /**
     * The message viewer's engine (WebView) takes a moment to start the first time in a run of the app. It's started
     * once while the app is idle after opening, so the first message you open shows straight away. Nothing is loaded.
     */
    private fun warmUpViewer() {
        if (viewerWarm) return
        viewerWarm = true
        window.decorView.postDelayed({
            Looper.myQueue().addIdleHandler {
                runCatching { WebView(this).destroy() }
                false
            }
        }, 1_500)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        markHandled(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    // Intents already taken, kept across process death: a task whose process Android ended in the background comes
    // back with the intent that reopened it (a notification, a shortcut, a link) as its own, and that one must be
    // taken; one taken before the process ended must not be taken twice. Only a hash of each is kept.
    private var handledIntents: List<String> = emptyList()

    private fun intentKey(i: android.content.Intent): String {
        val raw = listOf(i.action, i.dataString, i.type, i.extras?.keySet()?.sorted()?.joinToString(",") { k -> "$k=${i.extras?.get(k)}" })
            .joinToString("|")
        return java.security.MessageDigest.getInstance("SHA-256").digest(raw.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun isNewIntent(i: android.content.Intent?): Boolean =
        i?.action != null && i.action != android.content.Intent.ACTION_MAIN && intentKey(i) !in handledIntents

    private fun markHandled(i: android.content.Intent?) {
        if (i != null) handledIntents = (handledIntents - intentKey(i) + intentKey(i)).takeLast(10)
    }

    override fun onSaveInstanceState(outState: android.os.Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList("handled_intents", ArrayList(handledIntents))
    }

    /** Turns a notification tap, a mailto: link or a share into something to open. */
    private fun handleIntent(intent: Intent?) {
        intent ?: return
        // Other apps start this screen: a malformed intent (bad extras) is ignored instead of crashing.
        val action = runCatching { actionFor(intent) }.getOrNull()
        if (action != null) container.pendingAction.value = action
    }

    private fun actionFor(intent: Intent): PendingAction? = when (intent.action) {
        ACTION_OPEN_MESSAGE -> {
            // Only MailCtrl's own notifications may open a message; anything else just opens the inbox.
            val own = container.notifier.isOwnLink(intent.getStringExtra(EXTRA_SECRET))
            val account = intent.getStringExtra(EXTRA_ACCOUNT)
            val folder = intent.getStringExtra(EXTRA_FOLDER)
            val uid = intent.getLongExtra(EXTRA_UID, -1L)
            if (own && account != null && folder != null && uid > 0) PendingAction.OpenMessage(account, folder, uid) else PendingAction.OpenInbox
        }
        ACTION_OPEN_INBOX -> PendingAction.OpenInbox
        ACTION_COMPOSE -> PendingAction.Compose()
        Intent.ACTION_SENDTO, Intent.ACTION_VIEW -> intent.data?.takeIf { it.scheme.equals("mailto", ignoreCase = true) }?.let { mailto(it, intent) }
        Intent.ACTION_SEND -> {
            val file = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.takeIf(::takeShared)
            PendingAction.Compose(
                to = intent.getStringArrayExtra(Intent.EXTRA_EMAIL)?.toList().orEmpty(),
                cc = intent.getStringArrayExtra(Intent.EXTRA_CC)?.toList().orEmpty(),
                bcc = intent.getStringArrayExtra(Intent.EXTRA_BCC)?.toList().orEmpty(),
                subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(),
                body = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty(),
                attachments = listOfNotNull(file),
            )
        }
        Intent.ACTION_SEND_MULTIPLE -> {
            val files = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            PendingAction.Compose(
                to = intent.getStringArrayExtra(Intent.EXTRA_EMAIL)?.toList().orEmpty(),
                subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(),
                body = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty(),
                attachments = files.filterNotNull().filter(::takeShared).take(MAX_SHARED_FILES),
            )
        }
        else -> null
    }

    private fun mailto(uri: Uri, intent: Intent): PendingAction.Compose {
        val m = MailTo.parse(uri.toString())
        fun split(v: String?) = v?.split(',', ';')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        return PendingAction.Compose(
            to = split(m.to) + intent.getStringArrayExtra(Intent.EXTRA_EMAIL).orEmpty(),
            cc = split(m.cc),
            bcc = split(m.headers["bcc"]),
            subject = m.subject ?: intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty(),
            body = m.body ?: intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty(),
        )
    }

    /**
     * Only content another app actually shares: never a file path, and never a link back to MailCtrl's own files
     * (another app could otherwise make MailCtrl send its own private files). Except a file you just shared from MailCtrl
     * yourself, by exactly that link: its folder's name is random, so only an app you shared it with knows it.
     */
    private fun isShareable(uri: Uri): Boolean {
        if (uri.scheme != "content") return false
        // "content://0@<authority>" still reaches <authority> (the number is a user id), so look past it.
        val authority = uri.authority?.substringAfterLast('@')?.takeIf { it.isNotBlank() } ?: return false
        return !authority.startsWith(packageName) || uri in SharedByYou
    }

    /** [isShareable], and says which file was left out when it isn't. */
    private fun takeShared(uri: Uri): Boolean {
        if (isShareable(uri)) return true
        container.say(getString(R.string.attachment_unreadable, uri.lastPathSegment.orEmpty().substringAfterLast('/').take(80)))
        return false
    }

    companion object {
        /** Whether the message viewer was started once in this run of the app. */
        private var viewerWarm = false

        const val ACTION_OPEN_MESSAGE = "com.vknxworks.mailctrl.OPEN_MESSAGE"
        const val ACTION_OPEN_INBOX = "com.vknxworks.mailctrl.OPEN_INBOX"
        const val ACTION_COMPOSE = "com.vknxworks.mailctrl.COMPOSE"
        const val EXTRA_ACCOUNT = "account"
        const val EXTRA_FOLDER = "folder"
        const val EXTRA_UID = "uid"
        const val EXTRA_SECRET = "secret"
        private const val MAX_SHARED_FILES = 20
    }
}
