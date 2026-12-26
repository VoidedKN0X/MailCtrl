package com.vknxworks.mailctrl.data.accounts

import android.content.SharedPreferences
import com.vknxworks.mailctrl.data.crypto.KeystoreCrypto
import com.vknxworks.mailctrl.data.crypto.TextCrypto
import com.vknxworks.mailctrl.data.local.KeptRecord
import com.vknxworks.mailctrl.data.local.NotSavedException
import com.vknxworks.mailctrl.data.lock.LockVault
import com.vknxworks.mailctrl.data.lock.TextVault
import com.vknxworks.mailctrl.data.lock.TwicePrefs
import com.vknxworks.mailctrl.mail.Security
import com.vknxworks.mailctrl.mail.ServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.UUID

/**
 * Another address (and name) you can send from with the same account: an alias, or a "send mail as" address
 * your provider allows for this mailbox. Mail still goes out through the account's own server and sign-in.
 */
@Serializable
data class Identity(
    val email: String,
    /** The name people see; empty for the account's own sender name. */
    val name: String = "",
    /** Its own signature; empty for the account's signature. */
    val signature: String = "",
)

/** One mail account: who you are, where your mail lives, and how to sign in. */
@Serializable
data class Account(
    val id: String = UUID.randomUUID().toString(),
    /** Your address, used as the sender. */
    val email: String,
    /** The name people see next to your address. */
    val senderName: String = "",
    /** Your own name for the account in MailCtrl (optional). */
    val label: String = "",
    val imap: ServerConfig,
    val smtp: ServerConfig,
    /**
     * The password, encrypted with a key in the phone's secure hardware. With the app lock on and
     * notifications off it's also sealed with the app PIN inside that, so it only opens while unlocked.
     */
    val secretEnc: String = "",
    /** SHA-256 fingerprints of server certificates you chose to trust (self-signed, private CA). */
    val trustedCerts: List<String> = emptyList(),
    /**
     * Put a copy of sent mail in the Sent folder. Off for servers that already do it themselves
     * (otherwise every message would show up twice).
     */
    val saveSent: Boolean = true,
    val signature: String = "",
    /** Check this account for new mail and notify. */
    val notify: Boolean = true,
    /** Folders found on the server for these jobs (full names), so actions work without asking again. */
    val sentFolder: String? = null,
    val draftsFolder: String? = null,
    val trashFolder: String? = null,
    val archiveFolder: String? = null,
    val junkFolder: String? = null,
    /** Your own OpenPGP key for this account (fingerprint): it signs, and you encrypt to it too. */
    val pgpKey: String? = null,
    /** Your own S/MIME certificate for this account (SHA-256 fingerprint): it signs, and you encrypt to it too. */
    val smimeCert: String? = null,
    /** Send your public key in an Autocrypt header with every message (off until you turn it on). */
    val autocrypt: Boolean = false,
    /** The account's colour in lists (an index into the account colours), or -1 for one picked from the account. */
    val color: Int = -1,
    /** Shown in "All inboxes". */
    val unified: Boolean = true,
    /** Other addresses you send from with this account (aliases). */
    val identities: List<Identity> = emptyList(),
) {
    val title: String get() = label.trim().ifEmpty { email }

    /** Every address this account can send from: its own first, then its identities. */
    val senders: List<Identity>
        get() = listOf(Identity(email, senderName, signature)) + identities.filterNot { it.email.equals(email, ignoreCase = true) }

    /** The identity for [address], or the account's own when it's empty or unknown. */
    fun sender(address: String?): Identity {
        val all = senders
        val found = address?.trim()?.takeIf { it.isNotEmpty() }?.let { a -> all.firstOrNull { it.email.equals(a, ignoreCase = true) } } ?: all.first()
        return Identity(found.email, found.name.ifBlank { senderName }, found.signature.ifBlank { signature })
    }

    /** Whether [address] is one of this account's own addresses. */
    fun isOwn(address: String?): Boolean = address != null && senders.any { it.email.equals(address.trim(), ignoreCase = true) }

    /** Mail travels unencrypted to and from at least one of the servers. */
    val unencrypted: Boolean get() = imap.security == Security.NONE || smtp.security == Security.NONE
}

/** The colours an account can have in lists and notifications (ARGB), the same set senders' avatars use. */
object AccountColors {
    val palette: List<Int> = listOf(
        0xFF818CF8, 0xFF7FC8F8, 0xFF8BD8C6, 0xFFF4C76B,
        0xFFF2A0A0, 0xFFA6D68A, 0xFFF2B880, 0xFF9FB4F2,
    ).map { it.toInt() }

    /** A steady colour picked from [key] (an account id, a sender's address). */
    fun forKey(key: String): Int = palette[(kotlin.math.abs(key.lowercase().hashCode()) % palette.size).coerceAtLeast(0)]

    /** The account's own colour: the one you picked, or one picked from the account. */
    fun of(account: Account): Int = palette.getOrNull(account.color) ?: forKey(account.id)
}

/** Server settings MailCtrl knows for an address, or a best guess. */
data class Preset(
    val imap: ServerConfig,
    val smtp: ServerConfig,
    val saveSent: Boolean,
    /** The server address can't be known (it's on your own network): ask for it. */
    val needsHost: Boolean = false,
    /** A Proton Mail address: it's read through hydroxide or Proton Mail Bridge on your own network. */
    val proton: Boolean = false,
    /** Found in MailCtrl's list rather than guessed from the domain. */
    val known: Boolean = false,
)

object Presets {
    private data class Known(
        val imapHost: String,
        val imapPort: Int,
        val imapSec: Security,
        val smtpHost: String,
        val smtpPort: Int,
        val smtpSec: Security,
        val saveSent: Boolean,
    )

    private val ssl = Security.SSL
    private val tls = Security.STARTTLS

    // Providers that need an app password (or a mail password) for IMAP. The server address is all MailCtrl
    // needs to know; nothing is looked up online. saveSent is false where the server files sent mail itself.
    private val known: Map<String, Known> = buildMap {
        val gm = Known("imap.gmail.com", 993, ssl, "smtp.gmail.com", 465, ssl, saveSent = false)
        put("gmail.com", gm)
        put("googlemail.com", gm)
        val yahoo = Known("imap.mail.yahoo.com", 993, ssl, "smtp.mail.yahoo.com", 465, ssl, saveSent = true)
        listOf("yahoo.com", "yahoo.co.uk", "yahoo.fr", "yahoo.de", "ymail.com", "rocketmail.com").forEach { put(it, yahoo) }
        val icloud = Known("imap.mail.me.com", 993, ssl, "smtp.mail.me.com", 587, tls, saveSent = true)
        listOf("icloud.com", "me.com", "mac.com").forEach { put(it, icloud) }
        val fastmail = Known("imap.fastmail.com", 993, ssl, "smtp.fastmail.com", 465, ssl, saveSent = true)
        listOf("fastmail.com", "fastmail.fm").forEach { put(it, fastmail) }
        put("posteo.de", Known("posteo.de", 993, ssl, "posteo.de", 465, ssl, saveSent = true))
        put("posteo.net", Known("posteo.de", 993, ssl, "posteo.de", 465, ssl, saveSent = true))
        put("mailbox.org", Known("imap.mailbox.org", 993, ssl, "smtp.mailbox.org", 465, ssl, saveSent = true))
        val gmx = Known("imap.gmx.net", 993, ssl, "mail.gmx.net", 465, ssl, saveSent = true)
        listOf("gmx.net", "gmx.de", "gmx.at", "gmx.ch").forEach { put(it, gmx) }
        listOf("gmx.com", "gmx.co.uk", "gmx.fr", "gmx.us").forEach { put(it, Known("imap.gmx.com", 993, ssl, "mail.gmx.com", 465, ssl, saveSent = true)) }
        put("web.de", Known("imap.web.de", 993, ssl, "smtp.web.de", 587, tls, saveSent = true))
        put("zoho.com", Known("imap.zoho.com", 993, ssl, "smtp.zoho.com", 465, ssl, saveSent = true))
        put("disroot.org", Known("disroot.org", 993, ssl, "disroot.org", 465, ssl, saveSent = true))
        put("riseup.net", Known("mail.riseup.net", 993, ssl, "mail.riseup.net", 465, ssl, saveSent = true))
        put("telenet.be", Known("imap.telenet.be", 993, ssl, "smtp.telenet.be", 587, tls, saveSent = true))
        put("skynet.be", Known("imap.proximus.be", 993, ssl, "relay.proximus.be", 587, tls, saveSent = true))
        put("proximus.be", Known("imap.proximus.be", 993, ssl, "relay.proximus.be", 587, tls, saveSent = true))
    }

    private val protonDomains = setOf("proton.me", "protonmail.com", "protonmail.ch", "pm.me")

    /**
     * Some providers show app passwords in groups with spaces ("abcd efgh ijkl mnop"); they never contain
     * spaces themselves, so pasted spaces are dropped for those providers.
     */
    fun cleanPassword(email: String, password: String): String =
        if (domainOf(email) in spacedAppPasswords) password.filterNot { it.isWhitespace() } else password

    private val spacedAppPasswords = setOf("gmail.com", "googlemail.com")

    /**
     * Where to make an app password for this address, for the providers that need one. Only opened when you
     * tap the button; MailCtrl itself never contacts these pages.
     */
    fun appPasswordUrl(email: String): String? = when (domainOf(email)) {
        "gmail.com", "googlemail.com" -> "https://myaccount.google.com/apppasswords"
        "yahoo.com", "yahoo.co.uk", "yahoo.fr", "yahoo.de", "ymail.com", "rocketmail.com" ->
            "https://login.yahoo.com/account/security/app-passwords"
        "icloud.com", "me.com", "mac.com" -> "https://account.apple.com/account/manage"
        else -> null
    }

    fun domainOf(email: String): String = email.substringAfterLast('@', "").trim().lowercase()

    /** Tutanota has no IMAP at all: it can't be added to any mail app. */
    fun unsupported(email: String): Boolean = domainOf(email) in setOf("tutanota.com", "tutanota.de", "tutamail.com", "tuta.io", "keemail.me", "tuta.com")

    fun isProton(email: String): Boolean = domainOf(email) in protonDomains

    fun forEmail(email: String): Preset {
        val user = email.trim()
        val domain = domainOf(user)
        if (domain in protonDomains) {
            // hydroxide and Proton Mail Bridge: IMAP on 1143 and SMTP on 1025, on your server's address. Both
            // file sent mail in Proton themselves. hydroxide has no TLS; Bridge uses STARTTLS with its own certificate.
            return Preset(
                imap = ServerConfig("", 1143, Security.NONE, user),
                smtp = ServerConfig("", 1025, Security.NONE, user),
                saveSent = false,
                needsHost = true,
                proton = true,
                known = true,
            )
        }
        known[domain]?.let { k ->
            return Preset(
                imap = ServerConfig(k.imapHost, k.imapPort, k.imapSec, user),
                smtp = ServerConfig(k.smtpHost, k.smtpPort, k.smtpSec, user),
                saveSent = k.saveSent,
                known = true,
            )
        }
        // A guess most providers follow; the next screen lets you change it.
        return Preset(
            imap = ServerConfig(if (domain.isEmpty()) "" else "imap.$domain", 993, Security.SSL, user),
            smtp = ServerConfig(if (domain.isEmpty()) "" else "smtp.$domain", 465, Security.SSL, user),
            saveSent = true,
        )
    }

    /** The usual port for [security], when you switch it on the server screen. */
    fun imapPort(security: Security, current: Int): Int = when {
        current !in setOf(0, 143, 993, 1143) -> current
        security == Security.SSL -> 993
        current == 1143 -> 1143
        else -> 143
    }

    fun smtpPort(security: Security, current: Int): Int = when {
        current !in setOf(0, 25, 465, 587, 1025) -> current
        security == Security.SSL -> 465
        current == 1025 -> 1025
        else -> 587
    }
}

/**
 * Your accounts, kept on the phone. Passwords never leave it except to their own mail server.
 */
class AccountStore(
    private val record: KeptRecord,
    private val vault: TextVault,
    private val crypto: TextCrypto = KeystoreCrypto,
) {
    private val mutex = Mutex()

    // Reading the list (a file read and decoding its JSON) used to hold up every start of MailCtrl, also the
    // background ones for a mail check or a push. It now starts on a thread of its own the moment the app
    // starts. Nothing ever sees the list before it is read: every way in ([accounts], [get], [anySealed] and
    // every change) goes through [ensureLoaded], which waits for the read to finish (or does it itself when it
    // hasn't begun). So the app can't take "not read yet" for "no accounts" and show the welcome screen.
    private val _accounts = MutableStateFlow<List<Account>>(emptyList())
    private val accountsFlow = _accounts.asStateFlow()
    private val loadLock = Any()
    @Volatile private var loaded = false

    init {
        Thread({ runCatching { ensureLoaded() } }, "accounts-load").start()
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(loadLock) {
            if (!loaded) {
                _accounts.value = load()
                loaded = true
            }
        }
    }

    /** The list, once it has been read. */
    private fun current(): List<Account> {
        ensureLoaded()
        return _accounts.value
    }

    val accounts: StateFlow<List<Account>>
        get() {
            ensureLoaded()
            return accountsFlow
        }

    /**
     * Whether passwords are sealed with the app PIN as well. Set by the app: only while the app lock is on and
     * notifications are off (background checks need the password while MailCtrl is locked).
     */
    @Volatile
    var sealPolicy: () -> Boolean = { false }

    /** An account was saved with a password or servers of its own, or removed. */
    @Volatile
    var onSignInSaved: (String) -> Unit = {}

    private fun load(): List<Account> = if (record.readable()) decode(record.prefs).orEmpty() else emptyList()

    /** On the disk first: throws [NotSavedException] with nothing changed when that isn't possible. */
    private fun save(list: List<Account>) {
        ensureLoaded()
        record.change { putString(KEY, json.encodeToString(ListSerializer(Account.serializer()), list)) }
        _accounts.value = list
    }

    /** The accounts can't be read: the list is empty then, and that doesn't mean that there are none. */
    val unreadable: StateFlow<Boolean> get() = record.unreadable

    /** [unreadable] now, once they have been read. */
    fun areUnreadable(): Boolean {
        ensureLoaded()
        return record.unreadable.value
    }

    /** "Try again". True when the accounts are there. */
    suspend fun tryAgain(): Boolean = change {
        ensureLoaded()
        record.tryAgain().also { if (it) _accounts.value = load() }
    }

    /** "Start over": no accounts, and what can't be read is kept until an account is removed. */
    suspend fun startOver() = change {
        ensureLoaded()
        record.startOver {
            record.prefs.getString(KEY, null)?.let { putString("$ASIDE${System.currentTimeMillis()}", it) }
            remove(KEY)
        }
        _accounts.value = load()
    }

    /** A damaged list that was kept: it goes when an account is removed. */
    suspend fun hasKept(): Boolean = change { record.prefs.run { hasAside || all.keys.any { it.startsWith(ASIDE) } } }

    fun get(id: String): Account? = current().firstOrNull { it.id == id }

    /** What can be done with the saved password now. */
    enum class PasswordState {
        READABLE,

        /** Sealed with the app PIN, and MailCtrl is locked. */
        LOCKED,

        /**
         * There is none ("Forgot PIN?" removed it), or the phone can't open it, now or ever: it has to be typed again.
         * What is saved stays until a new one takes its place.
         */
        UNREADABLE,
    }

    fun passwordState(account: Account): PasswordState = readPassword(account).first

    /** The password, or null when it can't be read: see [passwordState]. */
    fun password(account: Account): String? = readPassword(account).second

    /** Both in one go: asking the secure hardware twice could give two answers. */
    fun readPassword(account: Account): Pair<PasswordState, String?> {
        val plain = account.secretEnc.takeIf { it.isNotEmpty() }?.let(crypto::decrypt) ?: return PasswordState.UNREADABLE to null
        val password = if (LockVault.isSealed(plain)) vault.open(plain) else plain
        return when {
            password != null -> PasswordState.READABLE to password
            vault.enabled && !vault.isOpen -> PasswordState.LOCKED to null
            // Sealed with a PIN that isn't there any more.
            else -> PasswordState.UNREADABLE to null
        }
    }

    /** The password was removed ("Forgot PIN?") and has to be typed again. */
    fun needsPassword(account: Account): Boolean = account.secretEnc.isEmpty()

    /** A password can't be read right now (sealed, and MailCtrl is locked). */
    fun anySealed(): Boolean = current().any { a ->
        a.secretEnc.isNotEmpty() && crypto.decrypt(a.secretEnc)?.let(LockVault::isSealed) == true
    }

    private fun wrap(password: String): String {
        val inner = if (sealPolicy() && vault.isOpen) vault.seal(password) ?: password else password
        return crypto.encrypt(inner)
    }

    /** Changes are written to disk and encrypted with the hardware key: never on the main thread. */
    private suspend fun <T> change(block: () -> T): T = withContext(Dispatchers.IO) { mutex.withLock { block() } }

    /** Adds [account] with [password], or replaces the account with the same id. */
    suspend fun put(account: Account, password: String?) = change {
        val stored = if (password != null) account.copy(secretEnc = wrap(password)) else account
        val list = current()
        val before = list.firstOrNull { it.id == stored.id }
        save(if (before != null) list.map { if (it.id == stored.id) stored else it } else list + stored)
        if (password != null || before?.imap != stored.imap || before.smtp != stored.smtp) onSignInSaved(stored.id)
    }

    suspend fun update(id: String, transform: (Account) -> Account) = change {
        save(current().map { if (it.id == id) transform(it) else it })
    }

    /** When this returns, its sign-in is gone from the disk. Throws when it isn't: the account is still there then. */
    suspend fun remove(id: String) = change {
        val left = current().filterNot { it.id == id }
        // What couldn't be read once was kept, and may hold this sign-in.
        if (!record.prefs.dropAsides()) throw NotSavedException()
        if (record.prefs.all.keys.any { it.startsWith(ASIDE) }) {
            record.remove(record.prefs.all.keys.filter { it.startsWith(ASIDE) })
        }
        save(left)
        onSignInSaved(id)
    }

    /** Passwords saved with the key of an earlier version are saved again with a newer one, while the old one still works. True when none are left. */
    suspend fun renewKeys() = change {
        val list = current()
        val next = list.map { a -> crypto.renewed(a.secretEnc)?.let { a.copy(secretEnc = it) } ?: a }
        if (next != list) save(next)
        // An empty list says nothing while the accounts can't be read.
        !areUnreadable() && next.none { crypto.isOld(it.secretEnc) }
    }

    suspend fun move(id: String, up: Boolean) = change {
        val list = current().toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = if (up) i - 1 else i + 1
        if (i < 0 || j !in list.indices) return@change
        list.add(j, list.removeAt(i))
        save(list)
    }

    /**
     * Seals or unseals every password to match [sealPolicy]. Sealing leaves what it can't do now as it is. Unsealing
     * throws when a password that may be sealed can't be opened just now: without the lock it would be lost. Both throw
     * while the accounts can't be read: their passwords may be sealed in there.
     */
    suspend fun applySealing() = change {
        if (areUnreadable()) throw NotSavedException()
        val seal = sealPolicy()
        val list = current()
        val next = list.map { a ->
            if (a.secretEnc.isEmpty()) return@map a
            val plain = crypto.decrypt(a.secretEnc) ?: if (seal || crypto.isLost(a.secretEnc)) return@map a else throw NotSavedException()
            val sealed = LockVault.isSealed(plain)
            when {
                seal && !sealed -> vault.seal(plain)?.let { a.copy(secretEnc = crypto.encrypt(it)) } ?: a
                !seal && sealed -> when (val open = vault.open(plain)) {
                    // Sealed with another PIN than this one: no use with or without the lock.
                    null -> if (vault.isOpen) a else throw NotSavedException()
                    else -> a.copy(secretEnc = crypto.encrypt(open))
                }
                else -> a
            }
        }
        if (next != list) save(next)
    }

    /**
     * "Forgot PIN?": passwords sealed with the old PIN can't be opened any more. They're removed, so those
     * accounts ask for their password again; everything else stays. Throws when they aren't gone from the disk.
     */
    suspend fun dropSealed() = change {
        if (areUnreadable()) return@change
        val list = current()
        val next = list.map { a ->
            val plain = a.secretEnc.takeIf { it.isNotEmpty() }?.let(crypto::decrypt)
            if (plain != null && LockVault.isSealed(plain)) a.copy(secretEnc = "") else a
        }
        if (next != list) save(next)
    }

    companion object {
        private const val KEY = "accounts_v1"
        private const val ASIDE = "accounts_unreadable_"
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

        private fun decode(prefs: SharedPreferences): List<Account>? {
            val text = prefs.getString(KEY, null) ?: return emptyList()
            return runCatching { json.decodeFromString(ListSerializer(Account.serializer()), text) }.getOrNull()
        }

        /** Where the accounts are kept; a list that can't be decoded can't be read either. */
        fun record(open: () -> TwicePrefs) = KeptRecord({ decode(it) != null }, open)
    }
}
