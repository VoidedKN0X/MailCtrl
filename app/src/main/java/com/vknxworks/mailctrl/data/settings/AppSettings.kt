package com.vknxworks.mailctrl.data.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vknxworks.mailctrl.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File

private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "mailctrl")

/** When the app lock asks again after you leave the app. */
enum class LockTimeout(@StringRes val label: Int, val millis: Long) {
    IMMEDIATELY(R.string.lock_again_immediately, 0L),
    MINUTE_1(R.string.lock_again_1m, 60_000L),
    MINUTES_5(R.string.lock_again_5m, 5 * 60_000L),
    MINUTES_15(R.string.lock_again_15m, 15 * 60_000L),
    HOUR_1(R.string.lock_again_1h, 60 * 60_000L),
    RESTART(R.string.lock_again_restart, -1L),
}

/** What a new-mail notification shows. */
enum class NotificationContent(@StringRes val label: Int) {
    SENDER_AND_SUBJECT(R.string.notify_content_all),
    SENDER_ONLY(R.string.notify_content_sender),
    NOTHING(R.string.notify_content_nothing),
}

/** Pictures and other content from the internet in messages. */
enum class RemoteContent(@StringRes val label: Int) {
    /** Blocked; a button loads them for one message. */
    ASK(R.string.remote_ask),
    /** Loaded straight away (senders can see that you opened their mail). */
    ALWAYS(R.string.remote_always),
}

/** How long an OpenPGP key's passphrase is remembered (in memory only) after you type it. */
enum class PassphraseMemory(@StringRes val label: Int, val millis: Long) {
    /** Asked for every message you open or send. */
    NEVER(R.string.pgp_remember_never, 0L),
    MINUTE_1(R.string.pgp_remember_1m, 60_000L),
    MINUTES_5(R.string.pgp_remember_5m, 5 * 60_000L),
    MINUTES_15(R.string.pgp_remember_15m, 15 * 60_000L),
    HOUR_1(R.string.pgp_remember_1h, 60 * 60_000L),
    /** Until MailCtrl locks or closes. */
    UNTIL_LOCKED(R.string.pgp_remember_lock, -1L),
}

/** What swiping a message in a list does. */
enum class SwipeAction(@StringRes val label: Int) {
    NONE(R.string.swipe_none),
    ARCHIVE(R.string.archive),
    DELETE(R.string.delete),
    READ(R.string.swipe_read),
    FLAG(R.string.swipe_flag),
}

data class AppSettings(
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    /** "Hide in screenshots": FLAG_SECURE on every window (also blanks the recent-apps preview). */
    val hideScreenshots: Boolean = false,
    /** "Hide in recent apps": the recent-apps view shows a blank card. Screenshots still work. */
    val hideRecents: Boolean = false,
    val notifyEnabled: Boolean = true,
    /** Minutes between background checks; 0 = only when ntfy wakes MailCtrl. */
    val notifyInterval: Int = 15,
    /**
     * What new-mail notifications show, as the user chose it; null when they never picked one. Use
     * [notificationContentFor]: without a choice, notifications only say "New mail" while the app lock is on.
     */
    val notificationContent: NotificationContent? = null,
    /** Wake-ups through ntfy (UnifiedPush). */
    val pushEnabled: Boolean = false,
    /** The push address ntfy gave MailCtrl. */
    val pushEndpoint: String? = null,
    val remoteContent: RemoteContent = RemoteContent.ASK,
    /** Opening a message marks it read. */
    val markReadOnOpen: Boolean = true,
    /** Messages are downloaded ahead and kept on the phone (encrypted), so they open without waiting. */
    val keepMessages: Boolean = true,
    /** The Inbox tab shows every account's inbox together. */
    val unifiedInbox: Boolean = true,
    val swipeRight: SwipeAction = SwipeAction.READ,
    val swipeLeft: SwipeAction = SwipeAction.ARCHIVE,
    /** Ask before deleting from a message (lists use Undo instead). */
    val confirmDelete: Boolean = false,
    /** The account new messages are written from (id), or empty for the first one. */
    val defaultAccount: String = "",
    /** How long a key passphrase is remembered. */
    val pgpPassphrase: PassphraseMemory = PassphraseMemory.MINUTES_5,
    /** "Look up key" (Web Key Directory) is offered; it asks the recipient's domain, only when you tap it. */
    val wkdLookup: Boolean = true,
    /** HTML messages are shown dark while MailCtrl is dark. */
    val darkMessages: Boolean = true,
    /** Addresses you have mailed are suggested while you type a recipient. */
    val suggestRecipients: Boolean = true,
    /** Lists show a conversation (a message and its answers) as one row. */
    val conversations: Boolean = true,
    /** Seconds a message waits before it's really sent, so you can still stop it; 0 = sent at once. */
    val undoSend: Int = 0,
    /** With OpenPGP encryption, the subject is encrypted too (the outside only shows "..."). */
    val encryptSubject: Boolean = true,
    /** A connection to each inbox stays open in the background, so new mail is told at once (IMAP IDLE). */
    val idle: Boolean = false,
) {
    /** The notification content in effect: the user's own choice, or the default for the app lock's state. */
    fun notificationContentFor(lockOn: Boolean): NotificationContent =
        notificationContent ?: if (lockOn) NotificationContent.NOTHING else NotificationContent.SENDER_AND_SUBJECT
}

/** The [SettingsRepository] on the phone. */
fun SettingsRepository(context: Context, scope: CoroutineScope) =
    SettingsRepository(context.appDataStore, File(context.filesDir, "datastore/mailctrl.preferences_pb"), scope)

class SettingsRepository(store: DataStore<Preferences>, file: File, scope: CoroutineScope) {
    private object K {
        val lockTimeout = stringPreferencesKey("lock_timeout")
        val hideScreenshots = booleanPreferencesKey("hide_screenshots")
        val hideRecents = booleanPreferencesKey("hide_recents")
        val notifyEnabled = booleanPreferencesKey("notify_enabled")
        val notifyInterval = intPreferencesKey("notify_interval")
        val notificationContent = stringPreferencesKey("notification_content")
        /** Set once the user picks a notification content themselves (0.1.4 and later). */
        val notificationContentChosen = booleanPreferencesKey("notification_content_chosen")
        val pushEnabled = booleanPreferencesKey("push_enabled")
        val pushEndpoint = stringPreferencesKey("push_endpoint")
        val remoteContent = stringPreferencesKey("remote_content")
        val markReadOnOpen = booleanPreferencesKey("mark_read_on_open")
        val keepMessages = booleanPreferencesKey("keep_messages")
        val unifiedInbox = booleanPreferencesKey("unified_inbox")
        val swipeRight = stringPreferencesKey("swipe_right")
        val swipeLeft = stringPreferencesKey("swipe_left")
        val confirmDelete = booleanPreferencesKey("confirm_delete")
        val defaultAccount = stringPreferencesKey("default_account")
        val pgpPassphrase = stringPreferencesKey("pgp_passphrase")
        val wkdLookup = booleanPreferencesKey("wkd_lookup")
        val darkMessages = booleanPreferencesKey("dark_messages")
        val suggestRecipients = booleanPreferencesKey("suggest_recipients")
        val conversations = booleanPreferencesKey("conversations")
        val undoSend = intPreferencesKey("undo_send")
        val encryptSubject = booleanPreferencesKey("encrypt_subject")
        val idle = booleanPreferencesKey("imap_idle")
    }

    /**
     * The settings file. While it can't be read: hidden in screenshots and recent apps, asking before deleting, nothing
     * deleted or archived by a swipe, notifications that name nobody, pictures blocked, opening doesn't mark as read, no
     * copies of messages added, no addresses remembered or looked up, no passphrase remembered, the subject encrypted
     * too, ten seconds to stop a message, and the app lock (when it's on) asks each time. How new mail is looked for
     * isn't in here: whoever starts or stops that waits for the real settings ([stored], [currentIfReal]).
     */
    val safe = SafePrefs(store, file) {
        it[K.hideScreenshots] = true
        it[K.hideRecents] = true
        it[K.confirmDelete] = true
        it[K.swipeRight] = SwipeAction.NONE.name
        it[K.swipeLeft] = SwipeAction.NONE.name
        it[K.notificationContent] = NotificationContent.NOTHING.name
        it[K.notificationContentChosen] = true
        it[K.remoteContent] = RemoteContent.ASK.name
        it[K.markReadOnOpen] = false
        it[K.keepMessages] = false
        it[K.suggestRecipients] = false
        it[K.wkdLookup] = false
        it[K.pgpPassphrase] = PassphraseMemory.NEVER.name
        it[K.encryptSubject] = true
        it[K.undoSend] = 10
        it[K.lockTimeout] = LockTimeout.IMMEDIATELY.name
    }

    private val now = MutableStateFlow(safe.cautious.toSettings())
    private val _real = MutableStateFlow(false)
    private val _loaded = MutableStateFlow(false)

    /** The settings; the careful ones until yours were read, and while they can't be. */
    val settings: StateFlow<AppSettings> = now

    /** [settings] are your own. Look at this one first and at [settings] after it. */
    val real: StateFlow<Boolean> = _real

    /** It is known what [settings] are: your own, or that those can't be read. */
    val loaded: StateFlow<Boolean> = _loaded

    init {
        scope.launch {
            safe.dataOrCautious.collect { p ->
                val own = p !== safe.cautious
                if (!own) _real.value = false
                now.value = p.toSettings()
                _real.value = own
                _loaded.value = true
            }
        }
    }

    /** Your own settings, for whoever starts, stops or removes something because of them. Waits while they can't be read, maybe for ever. */
    val stored: Flow<AppSettings> = safe.data.map { it.toSettings() }

    /** The settings now (waits for them to load at start-up): the careful ones while yours can't be read. */
    suspend fun current(): AppSettings = safe.dataOrCautious.first().toSettings()

    /** Your own settings now, or null while they can't be read. */
    suspend fun currentIfReal(): AppSettings? = safe.dataOrCautious.first().takeIf { it !== safe.cautious }?.toSettings()

    private fun Preferences.toSettings() = AppSettings(
        lockTimeout = enumOr(this[K.lockTimeout], LockTimeout.IMMEDIATELY),
        hideScreenshots = this[K.hideScreenshots] ?: false,
        hideRecents = this[K.hideRecents] ?: false,
        notifyEnabled = this[K.notifyEnabled] ?: true,
        notifyInterval = this[K.notifyInterval] ?: 15,
        notificationContent = storedNotificationContent(),
        pushEnabled = this[K.pushEnabled] ?: false,
        pushEndpoint = this[K.pushEndpoint],
        remoteContent = enumOr(this[K.remoteContent], RemoteContent.ASK),
        markReadOnOpen = this[K.markReadOnOpen] ?: true,
        keepMessages = this[K.keepMessages] ?: true,
        unifiedInbox = this[K.unifiedInbox] ?: true,
        swipeRight = enumOr(this[K.swipeRight], SwipeAction.READ),
        swipeLeft = enumOr(this[K.swipeLeft], SwipeAction.ARCHIVE),
        confirmDelete = this[K.confirmDelete] ?: false,
        defaultAccount = this[K.defaultAccount] ?: "",
        pgpPassphrase = enumOr(this[K.pgpPassphrase], PassphraseMemory.MINUTES_5),
        wkdLookup = this[K.wkdLookup] ?: true,
        darkMessages = this[K.darkMessages] ?: true,
        suggestRecipients = this[K.suggestRecipients] ?: true,
        conversations = this[K.conversations] ?: true,
        undoSend = (this[K.undoSend] ?: 0).coerceIn(0, 60),
        encryptSubject = this[K.encryptSubject] ?: true,
        idle = this[K.idle] ?: false,
    )

    /** Throws an IOException, with nothing changed, when it can't be saved. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        safe.edit { p ->
            val s = transform(p.toSettings())
            p[K.lockTimeout] = s.lockTimeout.name
            p[K.hideScreenshots] = s.hideScreenshots
            p[K.hideRecents] = s.hideRecents
            p[K.notifyEnabled] = s.notifyEnabled
            p[K.notifyInterval] = s.notifyInterval
            val content = s.notificationContent
            if (content != null) p[K.notificationContent] = content.name else p.remove(K.notificationContent)
            p[K.notificationContentChosen] = content != null
            p[K.pushEnabled] = s.pushEnabled
            val endpoint = s.pushEndpoint
            if (endpoint != null) p[K.pushEndpoint] = endpoint else p.remove(K.pushEndpoint)
            p[K.remoteContent] = s.remoteContent.name
            p[K.markReadOnOpen] = s.markReadOnOpen
            p[K.keepMessages] = s.keepMessages
            p[K.unifiedInbox] = s.unifiedInbox
            p[K.swipeRight] = s.swipeRight.name
            p[K.swipeLeft] = s.swipeLeft.name
            p[K.confirmDelete] = s.confirmDelete
            p[K.defaultAccount] = s.defaultAccount
            p[K.pgpPassphrase] = s.pgpPassphrase.name
            p[K.wkdLookup] = s.wkdLookup
            p[K.darkMessages] = s.darkMessages
            p[K.suggestRecipients] = s.suggestRecipients
            p[K.conversations] = s.conversations
            p[K.undoSend] = s.undoSend.coerceIn(0, 60)
            p[K.encryptSubject] = s.encryptSubject
            p[K.idle] = s.idle
        }
    }

    /**
     * The user's own choice, or null. Before 0.1.4 every settings change also saved this setting's default
     * ("Sender and subject"), so a stored value without the "chosen" flag only counts as a choice when it
     * differs from that default.
     */
    private fun Preferences.storedNotificationContent(): NotificationContent? {
        val stored = this[K.notificationContent]?.let { n -> NotificationContent.entries.firstOrNull { it.name == n } }
        return when (this[K.notificationContentChosen]) {
            true -> stored
            false -> null
            null -> stored?.takeIf { it != NotificationContent.SENDER_AND_SUBJECT }
        }
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
}
