package com.vknxworks.mailctrl.ui.compose

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.container
import androidx.compose.material.icons.outlined.Schedule
import com.vknxworks.mailctrl.ui.components.CtrlSecondaryButton
import com.vknxworks.mailctrl.ui.components.WhenPicker
import com.vknxworks.mailctrl.data.drafts.Draft
import com.vknxworks.mailctrl.data.drafts.DraftFile
import com.vknxworks.mailctrl.data.drafts.DraftFiles
import com.vknxworks.mailctrl.data.drafts.FileTooBigException
import com.vknxworks.mailctrl.data.local.MailedAddress
import com.vknxworks.mailctrl.data.local.RecipientSuggestions
import com.vknxworks.mailctrl.ui.components.runTask
import com.vknxworks.mailctrl.mail.Address
import com.vknxworks.mailctrl.mail.Attachment
import com.vknxworks.mailctrl.mail.MessageBody
import com.vknxworks.mailctrl.mail.OutgoingAttachment
import com.vknxworks.mailctrl.mail.PgpPayload
import com.vknxworks.mailctrl.mail.Shown
import com.vknxworks.mailctrl.mail.hasControlChars
import com.vknxworks.mailctrl.mail.withoutControlChars
import com.vknxworks.mailctrl.pgp.KeyInfo
import com.vknxworks.mailctrl.pgp.UnlockedKey
import com.vknxworks.mailctrl.str
import com.vknxworks.mailctrl.ui.components.ChoiceSheet
import com.vknxworks.mailctrl.ui.components.ConfirmDialog
import com.vknxworks.mailctrl.ui.components.CtrlCardShape
import com.vknxworks.mailctrl.ui.components.CtrlChip
import com.vknxworks.mailctrl.ui.pgp.PassphraseDialog
import com.vknxworks.mailctrl.ui.pgp.WkdLookup
import com.vknxworks.mailctrl.ui.components.CtrlFieldShape
import com.vknxworks.mailctrl.ui.components.CtrlSquareButton
import com.vknxworks.mailctrl.ui.components.LoadingView
import com.vknxworks.mailctrl.ui.components.ScreenTopBar
import com.vknxworks.mailctrl.ui.components.attachmentSize
import com.vknxworks.mailctrl.ui.components.ctrlFieldColors
import com.vknxworks.mailctrl.ui.components.fileSize
import com.vknxworks.mailctrl.ui.components.friendlyMessage
import com.vknxworks.mailctrl.ui.components.fullTime
import com.vknxworks.mailctrl.ui.lock.AppLock
import com.vknxworks.mailctrl.ui.nav.ComposeMode
import com.vknxworks.mailctrl.ui.nav.ComposeRoute
import com.vknxworks.mailctrl.ui.nav.LocalNavigator
import com.vknxworks.mailctrl.ui.theme.CtrlColors
import com.vknxworks.mailctrl.ui.theme.CtrlType
import com.vknxworks.mailctrl.ui.theme.Gutter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.mail.internet.InternetAddress

/** Everything Compose starts with. */
private data class Start(
    val accountId: String,
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val subject: String = "",
    val body: String = "",
    val inReplyTo: String? = null,
    val references: String? = null,
    val replyFolder: String? = null,
    val replyUid: Long? = null,
    val files: List<DraftFile> = emptyList(),
    /** Attachments of the message being forwarded, fetched from the server when sending. */
    val forwarded: List<Attachment> = emptyList(),
    val forwardFolder: String? = null,
    val forwardUid: Long? = null,
    /** OpenPGP: start with encrypting and signing on (answering an encrypted message, a saved draft). */
    val encrypt: Boolean = false,
    val sign: Boolean = false,
    /** Encrypt and sign with S/MIME instead of OpenPGP. */
    val smime: Boolean = false,
    /** It quotes or forwards an encrypted message. */
    val quotesEncrypted: Boolean = false,
    /** The address it's written from, when that's one of the account's identities (null: the account's own). */
    val from: String? = null,
)

@Composable
fun ComposeScreen(route: ComposeRoute) {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val accounts by c.accounts.accounts.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val draftId = rememberSaveable { route.draftId ?: UUID.randomUUID().toString() }

    // The copies of its attachments stay while this screen is there, also before there is a draft.
    DisposableEffect(draftId) {
        c.draftFiles.hold(draftId)
        onDispose {
            // Only after everything here is closed: what is still to be saved holds them itself by then.
            c.appScope.launch(Dispatchers.Main) {
                c.draftFiles.release(draftId)
                c.tidyFiles()
            }
        }
    }

    var start by remember { mutableStateOf<Start?>(null) }
    var problem by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(route) {
        val fallback = route.accountId?.takeIf { id -> accounts.any { it.id == id } }
            ?: settings.defaultAccount.takeIf { id -> accounts.any { it.id == id } }
            ?: accounts.firstOrNull()?.id
            ?: return@LaunchedEffect
        start = try {
            // Coming back to it after the phone was turned or Android ended MailCtrl: what was kept while you wrote, with its attachments.
            c.draftWork.settle(draftId)
            val kept = if (c.drafts.get(draftId) != null) route.copy(mode = ComposeMode.DRAFT, draftId = draftId) else route
            buildStart(context, kept, fallback, draftId)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            problem = e.friendlyMessage()
            Start(fallback)
        }
    }

    val s = start
    if (s == null) {
        Column(Modifier.fillMaxSize()) {
            ScreenTopBar(stringResource(R.string.write))
            LoadingView()
        }
        return
    }
    ComposeForm(draftId, s, problem)
}

private suspend fun buildStart(context: Context, route: ComposeRoute, fallbackAccount: String, draftId: String): Start {
    val c = context.container
    val account = c.accounts.get(route.accountId ?: fallbackAccount) ?: c.accounts.get(fallbackAccount)!!
    /** The signature of the address written from: an identity's own, or the account's. */
    fun signatureOf(from: String?) = signatureBlock(account.sender(from).signature)
    val signature = signatureOf(null)
    when (route.mode) {
        ComposeMode.DRAFT -> {
            val d = route.draftId?.let { c.drafts.get(it) } ?: return Start(account.id, body = signature)
            return Start(
                files = d.files,
                forwarded = d.forwarded,
                forwardFolder = d.forwardFolder,
                forwardUid = d.forwardUid,
                accountId = d.accountId,
                to = d.toText ?: d.to.joinToString(", ") { it.formatted() },
                cc = d.ccText ?: d.cc.joinToString(", ") { it.formatted() },
                bcc = d.bccText ?: d.bcc.joinToString(", ") { it.formatted() },
                subject = d.subject,
                body = d.body,
                inReplyTo = d.inReplyTo,
                references = d.references,
                replyFolder = d.replyFolder,
                replyUid = d.replyUid,
                encrypt = d.encrypt,
                sign = d.sign,
                smime = d.smime,
                from = d.from,
            )
        }
        ComposeMode.REPLY, ComposeMode.REPLY_ALL, ComposeMode.FORWARD -> {
            val folder = route.folder ?: return Start(account.id, body = signature)
            val original = c.lastOpened?.takeIf { it.header.accountId == account.id && it.header.folder == folder && it.header.uid == route.uid }
                ?: c.mail.open(account.id, folder, route.uid, markRead = false)
            val h = original.header
            val quotedText = quotable(context, original)
            // An encrypted message is answered (and forwarded) encrypted, when the account has a key.
            val wasEncrypted = original.decrypted || original.pgp is PgpPayload.Encrypted || original.pgp is PgpPayload.InlineEncrypted ||
                original.pgp is PgpPayload.SmimeEncrypted
            // S/MIME mail is answered with S/MIME, OpenPGP mail with OpenPGP, as far as the account has what it takes.
            val wasSmime = original.smimeEncrypted || original.pgp is PgpPayload.SmimeEncrypted
            val useSmime = wasSmime && account.smimeCert != null
            val secure = wasEncrypted && (useSmime || (!wasSmime && account.pgpKey != null))
            // Written to one of your identities: answered (and forwarded) from that address, with its signature.
            val from = (h.to + original.cc).firstOrNull { account.isOwn(it.email) }?.email?.takeIf { !it.equals(account.email, ignoreCase = true) }
            val signature = signatureOf(from)
            if (route.mode == ComposeMode.FORWARD) {
                val head = buildString {
                    append("\n\n---------- ").append(str(R.string.forwarded_message)).append(" ----------\n")
                    append(str(R.string.field_from)).append(": ").append(h.from?.formatted().orEmpty()).append('\n')
                    append(str(R.string.field_date)).append(": ").append(fullTime(context, h.date)).append('\n')
                    append(str(R.string.field_subject)).append(": ").append(h.subject).append('\n')
                    append(str(R.string.field_to)).append(": ").append(h.to.joinToString(", ") { it.formatted() }).append('\n')
                    if (original.cc.isNotEmpty()) append(str(R.string.field_cc)).append(": ").append(original.cc.joinToString(", ") { it.formatted() }).append('\n')
                    append('\n')
                }
                return Start(
                    accountId = account.id,
                    subject = prefixed(h.subject.withoutControlChars(), "Fwd: ", listOf("fwd:", "fw:")),
                    body = signature + head + quotedText,
                    forwarded = original.files(),
                    forwardFolder = folder,
                    forwardUid = route.uid,
                    encrypt = secure,
                    sign = secure,
                    smime = useSmime,
                    quotesEncrypted = wasEncrypted,
                    from = from,
                )
            }
            val replyTo = original.replyTo.ifEmpty { listOfNotNull(h.from) }
            // Answering your own sent message goes to its recipients again.
            val to = if (account.isOwn(h.from?.email)) h.to else replyTo
            val cc = if (route.mode == ComposeMode.REPLY_ALL) {
                (h.to + original.cc).filter { a -> !account.isOwn(a.email) && to.none { it.email.equals(a.email, ignoreCase = true) } }
                    .distinctBy { it.email.lowercase() }
            } else {
                emptyList()
            }
            val intro = str(R.string.reply_intro, fullTime(context, h.date), h.from?.display ?: str(R.string.unknown_sender))
            val quoted = quotedText.trimEnd().lines().joinToString("\n") { if (it.startsWith(">")) ">$it" else "> $it" }
            return Start(
                accountId = account.id,
                to = to.joinToString(", ") { it.formatted() },
                cc = cc.joinToString(", ") { it.formatted() },
                subject = prefixed(h.subject.withoutControlChars(), "Re: ", listOf("re:")),
                body = signature + "\n\n" + intro + "\n" + quoted,
                inReplyTo = original.messageId,
                references = listOfNotNull(original.references, original.messageId).joinToString(" ").trim().ifBlank { null },
                replyFolder = folder,
                replyUid = route.uid,
                encrypt = secure,
                sign = secure,
                smime = useSmime,
                quotesEncrypted = wasEncrypted,
                from = from,
            )
        }
        else -> {
            val request = if (route.fromRequest) c.composeRequest.value.also { c.composeRequest.value = null } else null
            return Start(
                accountId = account.id,
                to = (request?.to ?: listOfNotNull(route.to)).joinToString(", "),
                cc = request?.cc.orEmpty().joinToString(", "),
                bcc = request?.bcc.orEmpty().joinToString(", "),
                // From a "mailto:" link or another app's share: line breaks and the like become spaces.
                subject = request?.subject.orEmpty().withoutControlChars(),
                body = request?.body.orEmpty() + signature,
                files = request?.attachments.orEmpty().mapNotNull { copyOrTell(context, c.draftFiles, draftId, it) },
            )
        }
    }
}

/** A signature as it sits in a message: after the usual "-- " line. Empty when there's no signature. */
private fun signatureBlock(signature: String): String = signature.takeIf { it.isNotBlank() }?.let { "\n\n-- \n$it" }.orEmpty()

/**
 * [body] with the signature of the address written from before ([old]) replaced by the new one's ([new]). A
 * signature you changed yourself is left alone.
 */
private fun swapSignature(body: String, old: String, new: String): String {
    val oldBlock = signatureBlock(old)
    val newBlock = signatureBlock(new)
    if (oldBlock == newBlock) return body
    return when {
        oldBlock.isNotEmpty() && body.contains(oldBlock) -> body.replaceFirst(oldBlock, newBlock)
        oldBlock.isEmpty() && body.isBlank() -> newBlock
        else -> body
    }
}

private fun prefixed(subject: String, prefix: String, existing: List<String>): String =
    if (existing.any { subject.trim().startsWith(it, ignoreCase = true) }) subject.trim() else prefix + subject.trim()

// A name from a received message can hide a line break in it; it never goes into the recipient fields.
private fun Address.formatted(): String = if (name.isBlank()) email else "${name.replace("\"", "").withoutControlChars()} <$email>"

/**
 * The message as plain text, for quoting. What wasn't encrypted next to what was is said to be that: who gets the
 * answer can't see it any more.
 */
private fun quotable(context: Context, body: MessageBody): String {
    val (outside, inside) = body.apart ?: return plainText(body.shown)
    fun part(title: Int, s: Shown): String {
        val files = s.files().joinToString(", ") { it.name.withoutControlChars() }
        return listOf("[${context.getString(title)}]", plainText(s), if (files.isEmpty()) "" else context.getString(R.string.quote_files, files)).filter { it.isNotEmpty() }.joinToString("\n")
    }
    return part(R.string.quote_not_encrypted, outside) + "\n\n" + part(R.string.quote_encrypted, inside)
}

/** Its text version, or the HTML version without the markup. */
private fun plainText(s: Shown): String = s.text?.takeIf { it.isNotBlank() }?.trimEnd() ?: s.html.joinToString("\n") { plainText(it) }

private fun plainText(html: String): String {
    val stripped = html
        .replace(Regex("(?is)<(head|style|script|title)[^>]*>.*?</\\1>"), "")
        .replace(Regex("(?is)<!--.*?-->"), "")
    return HtmlCompat.fromHtml(stripped, HtmlCompat.FROM_HTML_MODE_COMPACT).toString()
        .replace('￼', ' ')
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()
}

/** Reads "Name <a@b>, c@d" into addresses; null when one of them isn't an address. */
private fun parseAddresses(text: String): List<Address>? {
    if (text.isBlank()) return emptyList()
    return runCatching {
        InternetAddress.parse(text.replace(';', ','), false).map { a ->
            val email = a.address?.trim().orEmpty()
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) return null
            val name = a.personal?.trim().orEmpty()
            // A line break or other control character in an address or a name is never sent (header injection).
            if (email.hasControlChars() || name.hasControlChars()) return null
            Address(name, email)
        }
    }.getOrNull()
}

@Composable
private fun ComposeForm(draftId: String, start: Start, loadProblem: String?) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val c = context.container
    val nav = LocalNavigator.current
    val accounts by c.accounts.accounts.collectAsStateWithLifecycle()
    var accountId by rememberSaveable { mutableStateOf(start.accountId) }
    // One of the account's identities, or null for its own address.
    var fromEmail by rememberSaveable { mutableStateOf(start.from) }
    var to by rememberSaveable { mutableStateOf(start.to) }
    var cc by rememberSaveable { mutableStateOf(start.cc) }
    var bcc by rememberSaveable { mutableStateOf(start.bcc) }
    var showCc by rememberSaveable { mutableStateOf(start.cc.isNotBlank() || start.bcc.isNotBlank()) }
    var subject by rememberSaveable { mutableStateOf(start.subject) }
    var body by rememberSaveable { mutableStateOf(start.body) }
    val files = remember { mutableStateListOf<DraftFile>().apply { addAll(start.files) } }
    // Files of a draft that can't be read any more. They stay in the list, so nothing is sent without them unseen.
    var gone by remember { mutableStateOf(emptySet<String>()) }
    // Files that are being copied right now.
    var adding by remember { mutableIntStateOf(0) }
    val picked = remember { HashMap<Uri, String>() }
    var closed by remember { mutableStateOf(false) }
    val forwarded = remember { mutableStateListOf<Attachment>().apply { addAll(start.forwarded) } }
    var picking by remember { mutableStateOf(false) }
    var discarding by remember { mutableStateOf(false) }
    // "Send later": picking the time.
    var scheduling by remember { mutableStateOf(false) }
    // Sent or thrown away: nothing to keep as a draft when the screen closes.
    var finished by remember { mutableStateOf(false) }
    val account = accounts.firstOrNull { it.id == accountId } ?: accounts.firstOrNull()

    // OpenPGP: encrypt and sign switches, per message. Encrypting needs a key for every recipient, and the
    // account's own key (everything is encrypted to you too).
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    // Addresses you've mailed before, suggested while you type (never the phone's contacts).
    val mailed by c.mailed.known.collectAsStateWithLifecycle()
    val known = if (settings.suggestRecipients) mailed else emptyList()
    val forget: (String) -> Unit = { email -> c.runTask { c.mailed.forget(email) } }
    val pgpKeys by c.pgpKeys.keys.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { c.pgpKeys.load() }
    val ownKey = account?.pgpKey?.let { fp -> pgpKeys.firstOrNull { it.info.fingerprint == fp && it.info.secret } }
    var encrypt by rememberSaveable { mutableStateOf(start.encrypt) }
    var sign by rememberSaveable { mutableStateOf(start.sign) }
    var unlockFor by remember { mutableStateOf<KeyInfo?>(null) }
    var wkdQueue by remember { mutableStateOf<List<String>>(emptyList()) }
    val recipients = remember(to, cc, bcc) {
        listOf(to, cc, bcc).flatMap { parseAddresses(it).orEmpty() }.map { it.email.trim().lowercase() }.distinct()
    }
    // S/MIME: the account's own certificate, and the contacts' certificates to encrypt to. An account with only an
    // S/MIME certificate uses S/MIME; with both, the S/MIME chip picks it.
    val smimeCerts by c.smimeCerts.certs.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { c.smimeCerts.load() }
    val ownCert = account?.smimeCert?.let { fp -> smimeCerts.firstOrNull { it.info.fingerprint == fp && it.own } }
    var smimeChosen by rememberSaveable { mutableStateOf(start.smime) }
    val useSmime = when {
        ownCert != null && ownKey != null -> smimeChosen
        ownCert != null -> true
        ownKey != null -> false
        else -> smimeChosen
    }
    val missing = when {
        !encrypt -> emptyList()
        useSmime -> recipients.filter { e -> smimeCerts.none { e in it.info.emails && it.info.canEncrypt && !it.info.expired() } }
        else -> recipients.filter { e -> pgpKeys.none { e in it.info.emails && it.info.canEncrypt } }
    }

    LaunchedEffect(Unit) {
        loadProblem?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
        gone = withContext(Dispatchers.IO) {
            start.files.filterNot { c.draftFiles.has(it) }.map { it.id }.toSet()
        }
    }

    fun draft(): Draft = Draft(
        id = draftId,
        accountId = account?.id ?: accountId,
        to = parseAddresses(to) ?: emptyList(),
        cc = parseAddresses(cc) ?: emptyList(),
        bcc = parseAddresses(bcc) ?: emptyList(),
        subject = subject,
        body = body,
        inReplyTo = start.inReplyTo,
        references = start.references,
        replyFolder = start.replyFolder,
        replyUid = start.replyUid,
        encrypt = encrypt,
        sign = sign,
        smime = useSmime && (encrypt || sign),
        from = account?.sender(fromEmail)?.email?.takeIf { !it.equals(account?.email, ignoreCase = true) },
        // An address that isn't finished stays as it was typed.
        toText = to.takeIf { parseAddresses(it) == null },
        ccText = cc.takeIf { parseAddresses(it) == null },
        bccText = bcc.takeIf { parseAddresses(it) == null },
        files = files.toList(),
        filesKept = true,
        forwarded = forwarded.toList(),
        forwardFolder = start.forwardFolder,
        forwardUid = start.forwardUid,
    )

    // Unsent text is kept as a draft: when you leave, and before the app lock closes the screen.
    val keep by rememberUpdatedState { now: Boolean ->
        // Only once you've written something (not just opened a reply with its quote and signature).
        val changed = to != start.to || cc != start.cc || bcc != start.bcc || subject != start.subject || body != start.body ||
            files.toList() != start.files || forwarded.toList() != start.forwarded
        if (!finished && changed) {
            val d = draft()
            if (now) {
                // Locking wipes the key right after this: saved straight away, while it can still be sealed.
                runCatching { runBlocking { c.drafts.save(d) } }
            } else {
                c.appScope.launchSave(c, d, tell = closed)
            }
        }
    }
    DisposableEffect(Unit) {
        val beforeLock: () -> Unit = { keep(true) }
        AppLock.saveBeforeLock = beforeLock
        onDispose {
            // Another Compose screen may have taken over already.
            if (AppLock.saveBeforeLock === beforeLock) AppLock.saveBeforeLock = null
            closed = true
            keep(false)
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        // The same file picked twice is added once.
        val new = uris.filter { u -> files.none { it.id == picked[u] } }
        if (new.isEmpty()) return@rememberLauncherForActivityResult
        adding += new.size
        c.draftFiles.hold(draftId)
        val copying = c.appScope.launch(Dispatchers.Main) {
            for (uri in new) {
                copyOrTell(context, c.draftFiles, draftId, uri)?.let {
                    picked[uri] = it.id
                    files.add(it)
                }
                adding--
            }
            // Left while a file was still being copied: the draft gets it all the same.
            if (closed) keep(false)
            c.draftFiles.release(draftId)
            if (closed) c.tidyFiles()
        }
        c.draftWork.add(draftId, copying)
    }

    // And while you write, a moment after you stop typing: also when Android ends MailCtrl, nothing is lost.
    LaunchedEffect(to, cc, bcc, subject, body, files.toList(), forwarded.toList()) {
        delay(AUTOSAVE_MS)
        keep(false)
    }

    // The time picked for "Send later", kept while the passphrase is asked for.
    var sendAt by remember { mutableStateOf<Long?>(null) }

    /** [signer]: your key, just opened with its passphrase to sign this message. [at]: "Send later", when. */
    fun send(signer: UnlockedKey? = null, at: Long? = sendAt) {
        sendAt = at
        val a = account ?: return
        val toList = parseAddresses(to)
        val ccList = parseAddresses(cc)
        val bccList = parseAddresses(bcc)
        if (toList == null || ccList == null || bccList == null) {
            Toast.makeText(context, resources.getString(R.string.bad_address), Toast.LENGTH_LONG).show()
            return
        }
        if (toList.isEmpty() && ccList.isEmpty() && bccList.isEmpty()) {
            Toast.makeText(context, resources.getString(R.string.no_recipient), Toast.LENGTH_LONG).show()
            return
        }
        if (subject.hasControlChars()) {
            Toast.makeText(context, resources.getString(R.string.subject_control_chars), Toast.LENGTH_LONG).show()
            return
        }
        // Never sent unprotected by surprise: a missing key or certificate stops it here, with the reason.
        if (useSmime && (encrypt || sign)) {
            if (ownCert == null) {
                Toast.makeText(context, resources.getString(R.string.smime_error_no_own_cert), Toast.LENGTH_LONG).show()
                return
            }
            if (encrypt && missing.isNotEmpty()) {
                Toast.makeText(context, resources.getString(R.string.smime_error_missing_certs, missing.joinToString(", ")), Toast.LENGTH_LONG).show()
                return
            }
        } else if ((encrypt || sign) && ownKey == null) {
            Toast.makeText(context, resources.getString(R.string.pgp_error_no_own_key), Toast.LENGTH_LONG).show()
            return
        }
        if (encrypt && missing.isNotEmpty()) {
            Toast.makeText(context, resources.getString(R.string.pgp_error_missing_keys, missing.joinToString(", ")), Toast.LENGTH_LONG).show()
            return
        }
        if (!useSmime && sign && signer == null && ownKey != null && !c.pgp.isOpen(ownKey.info.fingerprint)) {
            unlockFor = ownKey.info
            return
        }
        // Never sent without a file that is still being added.
        if (adding > 0) {
            Toast.makeText(context, resources.getString(R.string.attachment_adding), Toast.LENGTH_SHORT).show()
            return
        }
        files.firstOrNull { it.id in gone }?.let {
            Toast.makeText(context, resources.getString(R.string.attachment_unreadable, it.name), Toast.LENGTH_LONG).show()
            return
        }
        val d = draft().copy(accountId = a.id, to = toList, cc = ccList, bcc = bccList, toText = null, ccText = null, bccText = null)
        val local = files.toList()
        val fwd = forwarded.toList()
        val fwdFolder = start.forwardFolder
        val fwdUid = start.forwardUid
        finished = true
        if (at == null) Toast.makeText(context, resources.getString(R.string.sending), Toast.LENGTH_SHORT).show()
        c.send(d, attachments = {
            val out = mutableListOf<OutgoingAttachment>()
            var total = 0L
            for (f in local) {
                val bytes = withContext(Dispatchers.IO) { runCatching { c.draftFiles.read(f) }.getOrNull() }
                    ?: throw IllegalStateException(str(R.string.attachment_unreadable, f.name))
                total += bytes.size
                if (total > MAX_TOTAL) throw IllegalStateException(str(R.string.attachments_too_big))
                out += OutgoingAttachment(f.name, f.mimeType, bytes)
            }
            if (fwdFolder != null && fwdUid != null) {
                for (att in fwd) {
                    val bytes = c.mail.attachmentBytes(d.accountId, fwdFolder, fwdUid, att)
                    total += bytes.size
                    if (total > MAX_TOTAL) throw IllegalStateException(str(R.string.attachments_too_big))
                    out += OutgoingAttachment(att.name, att.mimeType, bytes)
                }
            }
            out
        }, signer = signer, sendAt = at)
        nav.back()
    }

    BackHandler { nav.back() }

    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.write)) {
            CtrlSquareButton(Icons.Outlined.AttachFile, stringResource(R.string.attach), onClick = {
                AppLock.expectReturn()
                picker.launch(arrayOf("*/*"))
            })
            Spacer(Modifier.width(8.dp))
            CtrlSquareButton(Icons.Outlined.Delete, stringResource(R.string.discard), onClick = { discarding = true })
            Spacer(Modifier.width(8.dp))
            CtrlSquareButton(Icons.AutoMirrored.Outlined.Send, stringResource(R.string.send), onClick = { send(at = null) })
            Spacer(Modifier.width(4.dp))
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (account != null && (accounts.size > 1 || account.identities.isNotEmpty())) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(CtrlFieldShape)
                        .background(CtrlColors.Surface)
                        .border(1.dp, CtrlColors.ControlOutline, CtrlFieldShape)
                        .clickable { picking = true }
                        .heightIn(min = 52.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.field_from).uppercase(), style = CtrlType.Label, color = CtrlColors.Muted, modifier = Modifier.width(56.dp))
                    Text(account.sender(fromEmail).email, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Icon(Icons.Outlined.ExpandMore, null, tint = CtrlColors.Muted)
                }
            }
            AddressField(stringResource(R.string.field_to), to, { to = it }, known, forget) {
                // A text button, not an icon button: an icon button's round 40 dp can't hold "CC/BCC" on one line.
                if (!showCc) {
                    TextButton(onClick = { showCc = true }, contentPadding = PaddingValues(horizontal = 10.dp)) {
                        Text(stringResource(R.string.cc_bcc), style = CtrlType.Status, color = CtrlColors.AccentText, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (showCc) {
                AddressField(stringResource(R.string.field_cc), cc, { cc = it }, known, forget)
                AddressField(stringResource(R.string.field_bcc), bcc, { bcc = it }, known, forget)
            }
            OutlinedTextField(
                value = subject,
                onValueChange = { subject = it },
                label = { Text(stringResource(R.string.field_subject)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = CtrlFieldShape,
                colors = ctrlFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (ownKey != null || ownCert != null || encrypt || sign) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    CtrlChip(
                        encrypt,
                        onClick = { encrypt = !encrypt },
                        label = stringResource(R.string.pgp_encrypt),
                        leadingIcon = if (encrypt) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                    )
                    CtrlChip(sign, onClick = { sign = !sign }, label = stringResource(R.string.pgp_sign), leadingIcon = Icons.Outlined.Verified)
                    // Both OpenPGP and S/MIME are set up for this account: pick S/MIME here.
                    if (ownKey != null && ownCert != null) {
                        CtrlChip(smimeChosen, onClick = { smimeChosen = !smimeChosen }, label = stringResource(R.string.smime_chip))
                    }
                }
                PgpNotes(
                    hasKey = if (useSmime) ownCert != null else ownKey != null,
                    encrypt = encrypt,
                    recipients = recipients.size,
                    missing = missing,
                    canLookUp = settings.wkdLookup && !useSmime,
                    quotesEncrypted = start.quotesEncrypted,
                    onLookUp = { wkdQueue = missing },
                    subjectEncrypted = settings.encryptSubject && !useSmime,
                    smime = useSmime,
                )
            } else if (start.quotesEncrypted) {
                PgpNotes(hasKey = false, encrypt = false, recipients = 0, missing = emptyList(), canLookUp = false, quotesEncrypted = true, onLookUp = {})
            }
            if (adding > 0) Text(stringResource(R.string.attachment_adding), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            if (files.isNotEmpty() || forwarded.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    files.forEach { f -> FileChip(f.name, if (f.id in gone) stringResource(R.string.attachment_gone) else fileSize(f.size)) {
                        files.remove(f)
                        c.appScope.launch(Dispatchers.IO) { c.draftFiles.remove(f) }
                    } }
                    forwarded.forEach { a -> FileChip(a.name, attachmentSize(a.size)) { forwarded.remove(a) } }
                }
            }
            OutlinedTextField(
                value = body,
                onValueChange = { body = it },
                placeholder = { Text(stringResource(R.string.body_hint)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = CtrlFieldShape,
                colors = ctrlFieldColors(),
                modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp),
            )
            if (account?.unencrypted == true) {
                Text(stringResource(R.string.compose_unencrypted), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            }
            CtrlSecondaryButton(
                stringResource(R.string.send_later),
                onClick = { scheduling = true },
                icon = Icons.Outlined.Schedule,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.send_later_note), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            Spacer(Modifier.heightIn(min = 24.dp))
        }
    }

    if (picking) {
        // Every account's own address, then its identities.
        val choices = accounts.flatMap { a -> a.senders.map { (a.id to it.email) to it.email } }
        ChoiceSheet(
            stringResource(R.string.field_from),
            choices,
            account?.let { it.id to it.sender(fromEmail).email },
            onDismiss = { picking = false },
        ) { (id, email) ->
            picking = false
            val next = accounts.firstOrNull { it.id == id }
            // The signature follows the address you write from.
            val before = account?.sender(fromEmail)?.signature.orEmpty()
            val after = next?.sender(email)?.signature.orEmpty()
            body = swapSignature(body, before, after)
            accountId = id
            fromEmail = email.takeIf { next != null && !it.equals(next.email, ignoreCase = true) }
        }
    }

    if (scheduling) {
        WhenPicker(stringResource(R.string.send_later), onDismiss = { scheduling = false }) { time ->
            scheduling = false
            send(at = time)
        }
    }

    unlockFor?.let { info ->
        PassphraseDialog(info, onDismiss = { unlockFor = null }) { key ->
            unlockFor = null
            send(key)
        }
    }
    wkdQueue.firstOrNull()?.let { email ->
        WkdLookup(email, onDismiss = { wkdQueue = wkdQueue.drop(1) })
    }

    if (discarding) {
        ConfirmDialog(
            stringResource(R.string.discard_title),
            stringResource(R.string.discard_body),
            stringResource(R.string.discard),
            onDismiss = { discarding = false },
        ) {
            discarding = false
            finished = true
            c.appScope.launchDelete(c, draftId)
            nav.back()
        }
    }
}

/**
 * A recipients field. While you type, up to four addresses you have mailed before ([known]) are offered under it;
 * tapping one fills it in, and the cross forgets it ([onForget]).
 */
@Composable
private fun AddressField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    known: List<MailedAddress>,
    onForget: (String) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    // The field keeps its own cursor, so a suggestion can put it at the end, ready for the next address.
    var field by remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    if (field.text != value) field = TextFieldValue(value, TextRange(value.length))
    var focused by remember { mutableStateOf(false) }
    val suggestions = remember(value, known, focused) { if (focused) RecipientSuggestions.suggest(known, value) else emptyList() }
    Column {
        OutlinedTextField(
            value = field,
            onValueChange = {
                field = it
                if (it.text != value) onChange(it.text)
            },
            label = { Text(label) },
            singleLine = false,
            maxLines = 4,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            trailingIcon = trailing,
            shape = CtrlFieldShape,
            colors = ctrlFieldColors(),
            modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
        )
        if (suggestions.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(CtrlCardShape)
                    .background(CtrlColors.Surface)
                    .border(1.dp, CtrlColors.Outline, CtrlCardShape),
            ) {
                suggestions.forEach { a ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                val next = RecipientSuggestions.complete(value, a)
                                field = TextFieldValue(next, TextRange(next.length))
                                onChange(next)
                            }
                            .heightIn(min = 48.dp)
                            .padding(start = 14.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            if (a.name.isNotBlank()) Text(a.name, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(a.email, style = CtrlType.Meta, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { onForget(a.email) }) {
                            Icon(Icons.Outlined.Close, stringResource(R.string.suggestion_forget), Modifier.size(18.dp), tint = CtrlColors.Muted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileChip(name: String, size: String, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(CtrlCardShape)
            .background(CtrlColors.Surface)
            .border(1.dp, CtrlColors.Outline, CtrlCardShape)
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.AttachFile, null, Modifier.size(18.dp), tint = CtrlColors.Muted)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (size.isNotBlank()) Text(size, style = CtrlType.Meta, color = CtrlColors.Muted)
        }
        IconButton(onClick = onRemove) { Icon(Icons.Outlined.Close, stringResource(R.string.remove), tint = CtrlColors.Muted) }
    }
}

/** What the OpenPGP switches will do, and what's missing for them. */
@Composable
private fun PgpNotes(
    hasKey: Boolean,
    encrypt: Boolean,
    recipients: Int,
    missing: List<String>,
    canLookUp: Boolean,
    quotesEncrypted: Boolean,
    onLookUp: () -> Unit,
    /** Settings › OpenPGP › "Encrypt the subject too" is on. */
    subjectEncrypted: Boolean = false,
    /** The switches use S/MIME instead of OpenPGP. */
    smime: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        when {
            !hasKey -> Text(
                stringResource(if (smime) R.string.smime_error_no_own_cert else R.string.pgp_error_no_own_key),
                style = MaterialTheme.typography.bodySmall,
                color = CtrlColors.Error,
            )
            encrypt && missing.isNotEmpty() -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(if (smime) R.string.smime_compose_missing else R.string.pgp_compose_missing, missing.joinToString(", ")),
                    style = MaterialTheme.typography.bodySmall,
                    color = CtrlColors.Error,
                    modifier = Modifier.weight(1f),
                )
                if (canLookUp) TextButton(onClick = onLookUp) { Text(stringResource(R.string.pgp_wkd_look_up)) }
            }
            encrypt && recipients > 0 -> Text(
                stringResource(if (smime) R.string.smime_compose_encrypted else R.string.pgp_compose_encrypted),
                style = MaterialTheme.typography.bodySmall,
                color = CtrlColors.Muted,
            )
        }
        if (encrypt) {
            Text(
                stringResource(if (subjectEncrypted) R.string.pgp_compose_subject_encrypted else R.string.pgp_compose_subject),
                style = MaterialTheme.typography.bodySmall,
                color = CtrlColors.Muted,
            )
        }
        if (quotesEncrypted && !encrypt) {
            Text(stringResource(R.string.pgp_compose_quotes_encrypted), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Error)
        }
    }
}

/** A picked or shared file, copied for the draft [draftId]; null, and you're told so, when that can't be done. */
private suspend fun copyOrTell(context: Context, store: DraftFiles, draftId: String, uri: Uri): DraftFile? {
    var name = uri.lastPathSegment ?: "attachment"
    val copied = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cur ->
                if (cur.moveToFirst()) cur.getString(0)?.let { name = it }
            }
            resolver.openInputStream(uri)!!.use { store.add(draftId, name, resolver.getType(uri) ?: "application/octet-stream", it) }
        }
    }
    copied.exceptionOrNull()?.let {
        val text = if (it is FileTooBigException) context.getString(R.string.attachments_too_big) else context.getString(R.string.attachment_unreadable, name)
        withContext(Dispatchers.Main) { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }
    return copied.getOrNull()
}

private fun kotlinx.coroutines.CoroutineScope.launchSave(c: com.vknxworks.mailctrl.AppContainer, d: Draft, tell: Boolean) {
    c.draftFiles.hold(d.id)
    c.draftWork.add(d.id, launch {
        val kept = runCatching { c.drafts.save(d) }.getOrDefault(false)
        // Locked: it's saved right after the unlock.
        if (!kept && tell && !(c.vault.enabled && !c.vault.isOpen)) {
            withContext(Dispatchers.Main) { Toast.makeText(c.context, str(R.string.draft_unsaved), Toast.LENGTH_LONG).show() }
        }
        c.draftFiles.release(d.id)
    })
}

private fun kotlinx.coroutines.CoroutineScope.launchDelete(c: com.vknxworks.mailctrl.AppContainer, id: String) {
    launch {
        runCatching { c.drafts.delete(id) }
        c.tidyFiles()
    }
}

private const val AUTOSAVE_MS = 2_000L
private const val MAX_TOTAL = 25L * 1024 * 1024
