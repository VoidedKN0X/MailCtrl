package com.vknxworks.mailctrl.ui.accounts

import androidx.compose.foundation.layout.FlowRow
import androidx.compose.ui.res.pluralStringResource
import com.vknxworks.mailctrl.mail.MailException
import com.vknxworks.mailctrl.mail.SpeedReport
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AllInbox
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.vknxworks.mailctrl.str
import com.vknxworks.mailctrl.ui.components.GroupChoice
import com.vknxworks.mailctrl.ui.components.GroupRow
import com.vknxworks.mailctrl.ui.components.accountColor
import com.vknxworks.mailctrl.ui.components.accountPalette
import com.vknxworks.mailctrl.ui.nav.PgpGenerateRoute
import com.vknxworks.mailctrl.ui.nav.PgpKeysRoute
import com.vknxworks.mailctrl.ui.pgp.shortFingerprint
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.container
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Close
import com.vknxworks.mailctrl.data.accounts.AccountStore
import com.vknxworks.mailctrl.data.accounts.Account
import com.vknxworks.mailctrl.data.accounts.Identity
import com.vknxworks.mailctrl.mail.hasControlChars
import com.vknxworks.mailctrl.data.accounts.Presets
import com.vknxworks.mailctrl.mail.AuthException
import com.vknxworks.mailctrl.mail.Security
import com.vknxworks.mailctrl.mail.ServerConfig
import com.vknxworks.mailctrl.mail.ServerTrust
import com.vknxworks.mailctrl.mail.UntrustedCertificateException
import com.vknxworks.mailctrl.notify.NotifyChecker
import com.vknxworks.mailctrl.ui.components.ConfirmDialog
import com.vknxworks.mailctrl.ui.components.CtrlAlertDialog
import com.vknxworks.mailctrl.ui.components.CtrlButton
import com.vknxworks.mailctrl.ui.components.CtrlCardShape
import com.vknxworks.mailctrl.ui.components.CtrlChip
import com.vknxworks.mailctrl.ui.components.CtrlFieldShape
import com.vknxworks.mailctrl.ui.components.CtrlSecondaryButton
import com.vknxworks.mailctrl.ui.components.CtrlSubTopBar
import com.vknxworks.mailctrl.ui.components.CtrlWordmark
import com.vknxworks.mailctrl.ui.components.Group
import com.vknxworks.mailctrl.ui.components.GroupSwitch
import com.vknxworks.mailctrl.ui.components.SectionLabel
import com.vknxworks.mailctrl.ui.components.SecureScreen
import com.vknxworks.mailctrl.ui.components.ctrlFieldColors
import com.vknxworks.mailctrl.ui.components.friendlyMessage
import com.vknxworks.mailctrl.ui.components.openLink
import com.vknxworks.mailctrl.ui.components.report
import com.vknxworks.mailctrl.ui.components.runTask
import com.vknxworks.mailctrl.ui.nav.AccountSetupRoute
import com.vknxworks.mailctrl.ui.nav.LocalNavigator
import com.vknxworks.mailctrl.ui.theme.CtrlColors
import com.vknxworks.mailctrl.ui.theme.CtrlType
import com.vknxworks.mailctrl.ui.theme.Gutter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch

/**
 * Adding an account (the first one is the start screen), or changing one. A known address only needs the
 * password; anything else shows the server settings to check or fill in.
 */
@Composable
fun AccountSetupScreen(accountId: String?, first: Boolean) {
    val context = LocalContext.current
    val c = context.container
    // The first account is added before the app's screens exist: there's nothing to go back to.
    val nav = if (first) null else LocalNavigator.current
    val scope = rememberCoroutineScope()
    val accounts by c.accounts.accounts.collectAsStateWithLifecycle()
    val existing = accountId?.let { id -> accounts.firstOrNull { it.id == id } }
    val editing = existing != null
    SecureScreen()

    var email by rememberSaveable { mutableStateOf(existing?.email.orEmpty()) }
    // Not saveable: that is kept outside the app's own storage. After a restart it is typed again.
    var password by remember { mutableStateOf("") }
    var showPassword by rememberSaveable { mutableStateOf(false) }
    var senderName by rememberSaveable { mutableStateOf(existing?.senderName.orEmpty()) }
    var label by rememberSaveable { mutableStateOf(existing?.label.orEmpty()) }
    var signature by rememberSaveable { mutableStateOf(existing?.signature.orEmpty()) }
    var notify by rememberSaveable { mutableStateOf(existing?.notify ?: true) }
    var saveSent by rememberSaveable { mutableStateOf(existing?.saveSent ?: true) }
    // Server settings show for editing, unknown providers, Proton, and when the automatic try failed.
    var showServers by rememberSaveable { mutableStateOf(editing) }
    var proton by rememberSaveable { mutableStateOf(existing?.let { Presets.isProton(it.email) } ?: false) }
    var imapHost by rememberSaveable { mutableStateOf(existing?.imap?.host.orEmpty()) }
    var imapPort by rememberSaveable { mutableStateOf(existing?.imap?.port?.toString() ?: "993") }
    var imapSec by rememberSaveable { mutableStateOf(existing?.imap?.security ?: Security.SSL) }
    var imapUser by rememberSaveable { mutableStateOf(existing?.imap?.username.orEmpty()) }
    var smtpHost by rememberSaveable { mutableStateOf(existing?.smtp?.host.orEmpty()) }
    var smtpPort by rememberSaveable { mutableStateOf(existing?.smtp?.port?.toString() ?: "465") }
    var smtpSec by rememberSaveable { mutableStateOf(existing?.smtp?.security ?: Security.SSL) }
    var smtpUser by rememberSaveable { mutableStateOf(existing?.smtp?.username.orEmpty()) }
    var trusted by remember { mutableStateOf(existing?.trustedCerts.orEmpty()) }
    var pgpKey by rememberSaveable { mutableStateOf(existing?.pgpKey) }
    var autocrypt by rememberSaveable { mutableStateOf(existing?.autocrypt ?: false) }
    var color by rememberSaveable { mutableIntStateOf(existing?.color ?: -1) }
    var unified by rememberSaveable { mutableStateOf(existing?.unified ?: true) }
    // Other addresses this account sends from; saved with the rest when you tap Save.
    var identities by remember { mutableStateOf(existing?.identities.orEmpty()) }
    var editingIdentity by remember { mutableStateOf<Identity?>(null) }
    val pgpKeys by c.pgpKeys.keys.collectAsStateWithLifecycle()
    LaunchedEffect(editing) { if (editing) c.pgpKeys.load() }
    // A key made or picked on the key screens meanwhile shows here (and isn't undone by saving).
    LaunchedEffect(existing?.pgpKey) { pgpKey = existing?.pgpKey }

    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var untrusted by remember { mutableStateOf<UntrustedCertificateException?>(null) }
    var removing by remember { mutableStateOf(false) }
    var measuring by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf<SpeedReport?>(null) }
    var speedError by remember { mutableStateOf<String?>(null) }

    fun applyPreset(address: String) {
        val p = Presets.forEmail(address)
        proton = p.proton
        imapHost = p.imap.host; imapPort = p.imap.port.toString(); imapSec = p.imap.security; imapUser = p.imap.username
        smtpHost = p.smtp.host; smtpPort = p.smtp.port.toString(); smtpSec = p.smtp.security; smtpUser = p.smtp.username
        saveSent = p.saveSent
    }

    fun build(): Account? {
        val ip = imapPort.toIntOrNull()?.takeIf { it in 1..65535 }
        val sp = smtpPort.toIntOrNull()?.takeIf { it in 1..65535 }
        if (imapHost.isBlank() || smtpHost.isBlank() || ip == null || sp == null) {
            error = context.getString(R.string.setup_fill_servers)
            showServers = true
            return null
        }
        // Security "None" only for a server on your own network (or VPN): over the internet the password and every
        // message would be readable on the way. An account that already used "None" for this server keeps it.
        fun refused(host: String, security: Security, before: ServerConfig?): Boolean =
            security == Security.NONE && !com.vknxworks.mailctrl.mail.PrivateHosts.isPrivateHost(host.trim()) &&
                !(before != null && before.security == Security.NONE && before.host.equals(host.trim(), ignoreCase = true))
        (if (refused(imapHost, imapSec, existing?.imap)) imapHost else if (refused(smtpHost, smtpSec, existing?.smtp)) smtpHost else null)?.let { host ->
            error = context.getString(R.string.setup_none_public, host.trim())
            showServers = true
            return null
        }
        val base = existing ?: Account(
            email = email.trim(),
            imap = ServerConfig("", 0, Security.SSL, ""),
            smtp = ServerConfig("", 0, Security.SSL, ""),
        )
        return base.copy(
            email = email.trim(),
            senderName = senderName.trim(),
            label = label.trim(),
            signature = signature.trimEnd(),
            notify = notify,
            saveSent = saveSent,
            imap = ServerConfig(imapHost.trim(), ip, imapSec, imapUser.trim().ifBlank { email.trim() }),
            smtp = ServerConfig(smtpHost.trim(), sp, smtpSec, smtpUser.trim().ifBlank { email.trim() }),
            trustedCerts = trusted,
            pgpKey = pgpKey,
            autocrypt = autocrypt,
            color = color,
            unified = unified,
            identities = identities,
        )
    }

    // A save goes on when you leave this screen meanwhile; what went wrong is then said elsewhere.
    val here = remember { java.util.concurrent.atomic.AtomicBoolean(true) }
    DisposableEffect(Unit) { onDispose { here.set(false) } }

    fun finish() {
        if (here.get()) nav?.close(AccountSetupRoute::class)
    }

    fun failed(e: Throwable) {
        busy = false
        if (here.get()) error = e.friendlyMessage() else c.report(e)
    }

    // The phone can't open the saved password: it has to be typed, whatever else changes.
    val needsPassword by produceState(false, existing?.secretEnc) { value = existing?.let { withContext(Dispatchers.IO) { c.accounts.passwordState(it) } } == AccountStore.PasswordState.UNREADABLE }

    fun submit() {
        if (busy) return
        error = null
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()) {
            error = context.getString(R.string.setup_bad_email)
            return
        }
        if (Presets.unsupported(email)) {
            error = context.getString(R.string.setup_no_imap)
            return
        }
        // Settings shown on screen are what you see; otherwise they come from the address each time.
        if (!editing && !showServers) applyPreset(email.trim())
        val preset = Presets.forEmail(email.trim())
        if (!editing && preset.needsHost && imapHost.isBlank()) {
            showServers = true
            error = context.getString(R.string.setup_proton_host)
            return
        }
        val a = build() ?: return
        val old = existing
        val needsTest = old == null || password.isNotEmpty() || a.imap != old.imap || a.smtp != old.smtp ||
            a.trustedCerts != old.trustedCerts || needsPassword
        if (needsTest && password.isEmpty()) {
            error = context.getString(R.string.setup_password_needed)
            return
        }
        if (!needsTest) {
            // Only names, signature or switches changed: no need to sign in again.
            busy = true
            c.appScope.launch(Dispatchers.Main) {
                try {
                    c.accounts.put(a, null)
                    busy = false
                    finish()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    failed(e)
                }
            }
            return
        }
        busy = true
        scope.launch {
            try {
                val pw = Presets.cleanPassword(a.email, password)
                val tested = c.mail.test(a, pw)
                // Signed in: saved now, also when you leave.
                withContext(NonCancellable) {
                    c.mail.close(tested.id)
                    c.accounts.put(tested, pw)
                    if (!editing) NotifyChecker.forget(context, tested.id)
                }
                c.runTask { c.actions.refreshFolders(tested.id) }
                busy = false
                finish()
            } catch (e: UntrustedCertificateException) {
                busy = false
                untrusted = e
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(e)
                // A known address that didn't sign in: show what was tried, so it can be checked.
                if (e !is AuthException) showServers = true
            }
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        if (first) {
            Column(Modifier.fillMaxWidth().statusBarsPadding().padding(start = Gutter, end = Gutter, top = 20.dp)) {
                CtrlWordmark()
                Spacer(Modifier.height(18.dp))
                Text(stringResource(R.string.setup_title), style = MaterialTheme.typography.headlineLarge, color = CtrlColors.Text)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.setup_intro), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
            }
        } else {
            CtrlSubTopBar(stringResource(if (editing) R.string.account_edit else R.string.add_account), onBack = { nav?.back() })
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Gutter, vertical = 12.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Field(stringResource(R.string.setup_email), email, { email = it; if (!editing && !showServers) proton = Presets.isProton(it) }, KeyboardType.Email, enabled = !editing)
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(stringResource(if (editing) R.string.setup_password_keep else if (proton) R.string.setup_password_proton else R.string.setup_password)) },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, stringResource(if (showPassword) R.string.hide_password else R.string.show_password))
                    }
                },
                shape = CtrlFieldShape,
                colors = ctrlFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Note(Icons.Outlined.Info, stringResource(if (proton) R.string.setup_proton_note else R.string.setup_app_password_note))
            // Known providers that need an app password: a shortcut to the page where you make one.
            val appPasswordUrl = if (proton) null else Presets.appPasswordUrl(email.trim())
            if (appPasswordUrl != null) {
                CtrlSecondaryButton(
                    stringResource(R.string.setup_make_app_password),
                    onClick = { openLink(context, appPasswordUrl) },
                    icon = Icons.Outlined.Key,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Field(stringResource(R.string.setup_sender_name), senderName, { senderName = it })

            if (showServers) {
                ServerFields(
                    title = stringResource(R.string.setup_incoming),
                    host = imapHost, onHost = { imapHost = it },
                    port = imapPort, onPort = { imapPort = it },
                    security = imapSec, onSecurity = { s -> imapSec = s; imapPort = Presets.imapPort(s, imapPort.toIntOrNull() ?: 0).toString() },
                    user = imapUser, onUser = { imapUser = it },
                    userHint = email.trim(),
                )
                ServerFields(
                    title = stringResource(R.string.setup_outgoing),
                    host = smtpHost, onHost = { smtpHost = it },
                    port = smtpPort, onPort = { smtpPort = it },
                    security = smtpSec, onSecurity = { s -> smtpSec = s; smtpPort = Presets.smtpPort(s, smtpPort.toIntOrNull() ?: 0).toString() },
                    user = smtpUser, onUser = { smtpUser = it },
                    userHint = email.trim(),
                )
                if (imapSec == Security.NONE || smtpSec == Security.NONE) {
                    Note(Icons.Outlined.WarningAmber, stringResource(R.string.setup_unencrypted), warning = true)
                }
                if (trusted.isNotEmpty()) {
                    Note(Icons.Outlined.Info, stringResource(R.string.setup_trusted_certs, trusted.size))
                    TextButton(onClick = { trusted = emptyList() }) { Text(stringResource(R.string.setup_forget_certs)) }
                }
            } else if (!editing) {
                TextButton(onClick = {
                    if (imapHost.isBlank() && email.contains('@')) applyPreset(email.trim())
                    showServers = true
                }) { Text(stringResource(R.string.setup_manual)) }
            }

            if (editing || showServers) {
                Group(padded = false) {
                    GroupSwitch(stringResource(R.string.setup_save_sent), stringResource(R.string.setup_save_sent_subtitle), saveSent) { saveSent = it }
                    GroupSwitch(stringResource(R.string.setup_notify), stringResource(R.string.setup_notify_subtitle), notify) { notify = it }
                }
            }
            if (editing) {
                Field(stringResource(R.string.setup_label), label, { label = it })
                OutlinedTextField(
                    value = signature,
                    onValueChange = { signature = it },
                    label = { Text(stringResource(R.string.setup_signature)) },
                    minLines = 3,
                    shape = CtrlFieldShape,
                    colors = ctrlFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Group(stringResource(R.string.identities_title), padded = false, footer = stringResource(R.string.identities_footer)) {
                    identities.forEach { idn ->
                        GroupRow(
                            idn.email,
                            idn.name.ifBlank { null },
                            icon = Icons.Outlined.AlternateEmail,
                            onClick = { editingIdentity = idn },
                            trailing = {
                                IconButton(onClick = { identities = identities - idn }) {
                                    Icon(Icons.Outlined.Close, stringResource(R.string.remove), tint = CtrlColors.Muted)
                                }
                            },
                        )
                    }
                    GroupRow(stringResource(R.string.identity_add), icon = Icons.Outlined.Add, showChevron = true, onClick = { editingIdentity = Identity("") })
                }
                // How the account looks in lists, and whether it's in "All inboxes".
                Group(stringResource(R.string.setup_in_lists), padded = false) {
                    AccountColorRow(color, autoColor = accountColor(existing!!.copy(color = -1))) { color = it }
                    if (accounts.size > 1) {
                        GroupSwitch(stringResource(R.string.setup_unified), stringResource(R.string.setup_unified_subtitle), unified, icon = Icons.Outlined.AllInbox) { unified = it }
                    }
                }
                // OpenPGP: the key this account signs with (and is encrypted to), and Autocrypt.
                val ownKeys = pgpKeys.filter { it.info.secret }
                Group(stringResource(R.string.group_pgp), padded = false, footer = stringResource(R.string.setup_autocrypt_footer)) {
                    GroupChoice(
                        stringResource(R.string.setup_pgp_key),
                        listOf<Pair<String?, String>>(null to stringResource(R.string.setup_pgp_none)) +
                            ownKeys.map { it.info.fingerprint to it.info.primaryUserId + "  ·  " + shortFingerprint(it.info.fingerprint) },
                        pgpKey,
                        icon = Icons.Outlined.VpnKey,
                    ) { pgpKey = it }
                    GroupSwitch(
                        stringResource(R.string.setup_autocrypt),
                        stringResource(R.string.setup_autocrypt_subtitle),
                        autocrypt && pgpKey != null,
                        icon = Icons.Outlined.Share,
                        enabled = pgpKey != null,
                    ) { autocrypt = it }
                    GroupRow(
                        stringResource(if (ownKeys.isEmpty()) R.string.pgp_generate else R.string.pgp_keys),
                        icon = if (ownKeys.isEmpty()) Icons.Outlined.Add else Icons.Outlined.Key,
                        showChevron = true,
                        onClick = { nav?.navigate(if (ownKeys.isEmpty()) PgpGenerateRoute(existing!!.id) else PgpKeysRoute) },
                    )
                }
            }

            error?.let { Note(Icons.Outlined.WarningAmber, it, warning = true) }
            CtrlButton(
                stringResource(if (editing) R.string.save else R.string.setup_sign_in),
                onClick = ::submit,
                enabled = !busy && email.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (busy) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = CtrlColors.AccentText)
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.setup_checking), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                }
            }
            if (editing) {
                Spacer(Modifier.height(8.dp))
                CtrlSecondaryButton(
                    stringResource(if (measuring) R.string.speed_measuring else R.string.speed_test),
                    onClick = {
                        if (measuring || existing == null) return@CtrlSecondaryButton
                        measuring = true
                        val id = existing.id
                        scope.launch {
                            runCatching { c.mail.speedTest(id) }
                                .onSuccess { speed = it }
                                .onFailure { speedError = it.friendlyMessage() }
                            measuring = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                CtrlSecondaryButton(stringResource(R.string.account_remove), onClick = { removing = true }, modifier = Modifier.fillMaxWidth())
            }
            Text(
                stringResource(R.string.setup_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = CtrlColors.Muted,
                modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
            )
        }
    }

    untrusted?.let { cert ->
        com.vknxworks.mailctrl.ui.components.GuardedScreen()
        CtrlAlertDialog(
            onDismissRequest = { untrusted = null },
            title = { Text(stringResource(R.string.cert_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(R.string.cert_body, cert.host))
                    SectionLabel(stringResource(R.string.cert_fingerprint))
                    SelectionContainer { Text(ServerTrust.pretty(cert.fingerprint), style = CtrlType.Meta, color = CtrlColors.Text) }
                    SectionLabel(stringResource(R.string.cert_subject))
                    Text(cert.subject, style = CtrlType.Meta, color = CtrlColors.Text)
                    SectionLabel(stringResource(R.string.cert_issuer))
                    Text(cert.issuer, style = CtrlType.Meta, color = CtrlColors.Text)
                    SectionLabel(stringResource(R.string.cert_valid_until))
                    Text(DateUtils.formatDateTime(context, cert.validUntil, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR), style = CtrlType.Meta, color = CtrlColors.Text)
                    Text(stringResource(R.string.cert_advice), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    trusted = (trusted + cert.fingerprint).distinct()
                    untrusted = null
                    submit()
                }) { Text(stringResource(R.string.cert_trust)) }
            },
            dismissButton = { TextButton(onClick = { untrusted = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    editingIdentity?.let { current ->
        IdentityDialog(
            current,
            // The account's own address and its other identities can't be added twice.
            taken = listOf(email.trim()) + identities.filter { it !== current }.map { it.email },
            onDismiss = { editingIdentity = null },
        ) { saved ->
            identities = if (identities.any { it === current }) identities.map { if (it === current) saved else it } else identities + saved
            editingIdentity = null
        }
    }

    speed?.let { r -> SpeedDialog(r) { speed = null } }
    speedError?.let { msg ->
        CtrlAlertDialog(
            onDismissRequest = { speedError = null },
            confirmButton = { TextButton(onClick = { speedError = null }) { Text(stringResource(R.string.close)) } },
            title = { Text(stringResource(R.string.speed_title)) },
            text = { Text(msg, Modifier.verticalScroll(rememberScrollState())) },
        )
    }

    if (removing && existing != null) {
        // A damaged list that was kept goes too: it may hold this sign-in.
        val kept by produceState(false) { value = runCatching { c.accounts.hasKept() }.getOrDefault(false) }
        ConfirmDialog(
            stringResource(R.string.account_remove_title, existing.title),
            stringResource(R.string.account_remove_body) + if (kept) "\n\n" + stringResource(R.string.account_remove_kept) else "",
            stringResource(R.string.account_remove),
            onDismiss = { removing = false },
        ) {
            removing = false
            val id = existing.id
            nav?.back()
            c.runTask {
                c.mail.close(id)
                try {
                    // The last account: everything goes, or it stays.
                    c.cache.clearAccount(id, strict = c.accounts.accounts.value.none { it.id != id })
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    throw MailException(str(R.string.account_remove_failed), e)
                }
                c.notifier.cancelAccount(id)
                NotifyChecker.forget(context, id)
                c.drafts.deleteForAccount(id)
                c.tidyFiles()
                c.pending.forgetAccount(id)
                c.snoozes.forgetAccount(id)
                c.messages.clearAccount(id)
                c.accounts.remove(id)
                // What a refresh that was still running wrote meanwhile.
                c.cache.clearAccount(id, strict = false)
                if (c.accounts.accounts.value.isEmpty()) c.drafts.dropAsides()
                // An account that isn't there any more is never the default one, also when this can't be saved.
                runCatching { c.settings.update { if (it.defaultAccount == id) it.copy(defaultAccount = "") else it } }
            }
        }
    }
}

/** Adds or changes one identity: the address, and optionally its own name and signature. */
@Composable
private fun IdentityDialog(initial: Identity, taken: List<String>, onDismiss: () -> Unit, onSave: (Identity) -> Unit) {
    var address by remember { mutableStateOf(initial.email) }
    var name by remember { mutableStateOf(initial.name) }
    var signature by remember { mutableStateOf(initial.signature) }
    val clean = address.trim()
    val problem: Int? = when {
        clean.isEmpty() -> null
        !android.util.Patterns.EMAIL_ADDRESS.matcher(clean).matches() || clean.hasControlChars() || name.hasControlChars() -> R.string.identity_bad
        taken.any { it.equals(clean, ignoreCase = true) } -> R.string.identity_taken
        else -> null
    }
    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (initial.email.isEmpty()) R.string.identity_add else R.string.identity_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Field(stringResource(R.string.identity_email), address, { address = it }, KeyboardType.Email)
                Field(stringResource(R.string.identity_name), name, { name = it })
                OutlinedTextField(
                    value = signature,
                    onValueChange = { signature = it },
                    label = { Text(stringResource(R.string.identity_signature)) },
                    minLines = 2,
                    shape = CtrlFieldShape,
                    colors = ctrlFieldColors(),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (problem != null) Text(stringResource(problem), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Error)
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(Identity(clean, name.trim(), signature.trimEnd())) },
                enabled = clean.isNotEmpty() && problem == null,
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** What the speed test measured, and what it suggests. */
@Composable
private fun SpeedDialog(r: SpeedReport, onDismiss: () -> Unit) {
    CtrlAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        title = { Text(stringResource(R.string.speed_title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SpeedLine(stringResource(R.string.speed_lookup), r.lookupMs)
                SpeedLine(stringResource(R.string.speed_sign_in), r.signInMs)
                SpeedLine(stringResource(R.string.speed_round_trip), r.roundTripMs)
                SpeedLine(stringResource(R.string.speed_open_inbox), r.openInboxMs)
                SpeedLine(pluralStringResource(R.plurals.speed_list, r.listed, r.listed), r.listMs)
                if (r.openMs != null) {
                    SpeedLine(stringResource(R.string.speed_open_message, r.openKb ?: 0), r.openMs)
                }
                Spacer(Modifier.height(12.dp))
                val notes = buildList {
                    add(stringResource(if (r.compressed) R.string.speed_compressed else R.string.speed_not_compressed))
                    if (!r.encrypted) add(stringResource(R.string.speed_unencrypted))
                    when {
                        r.roundTripMs > SLOW_ROUND_TRIP_MS -> add(stringResource(R.string.speed_hint_network))
                        r.listMs > SLOW_LIST_MS || (r.openMs ?: 0) > SLOW_OPEN_MS -> add(stringResource(R.string.speed_hint_server))
                        else -> add(stringResource(R.string.speed_hint_good))
                    }
                }
                notes.forEach {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
        },
    )
}

@Composable
private fun SpeedLine(label: String, ms: Long) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.speed_ms, ms), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
    }
}

private const val SLOW_ROUND_TRIP_MS = 150L
private const val SLOW_LIST_MS = 2_000L
private const val SLOW_OPEN_MS = 2_000L

/** The account's colour: "automatic" (picked from the account) or one of the account colours. */
@Composable
private fun AccountColorRow(selected: Int, autoColor: Color, onPick: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(stringResource(R.string.setup_color), style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Text)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Swatch(autoColor, selected !in accountPalette.indices, stringResource(R.string.setup_color_auto), auto = true) { onPick(-1) }
            accountPalette.forEachIndexed { i, col ->
                Swatch(col, selected == i, stringResource(R.string.setup_color_n, i + 1)) { onPick(i) }
            }
        }
    }
}

@Composable
private fun Swatch(color: Color, selected: Boolean, description: String, auto: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier
            .size(38.dp)
            .clip(shape)
            .background(color)
            .border(if (selected) 2.dp else 0.dp, if (selected) CtrlColors.Text else Color.Transparent, shape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        when {
            selected -> Icon(Icons.Outlined.Check, null, Modifier.size(20.dp), tint = Color.Black)
            auto -> Text("A", style = CtrlType.Status, color = Color.Black)
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, type: KeyboardType = KeyboardType.Text, enabled: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        shape = CtrlFieldShape,
        colors = ctrlFieldColors(),
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun Note(icon: ImageVector, text: String, warning: Boolean = false) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(CtrlColors.Surface, CtrlCardShape)
            .border(1.dp, if (warning) CtrlColors.Error else CtrlColors.Outline, CtrlCardShape)
            .padding(14.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp), tint = if (warning) CtrlColors.Error else CtrlColors.Muted)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Text)
    }
}

@Composable
private fun ServerFields(
    title: String,
    host: String,
    onHost: (String) -> Unit,
    port: String,
    onPort: (String) -> Unit,
    security: Security,
    onSecurity: (Security) -> Unit,
    user: String,
    onUser: (String) -> Unit,
    userHint: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionLabel(title, Modifier.padding(start = 4.dp, top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = host,
                onValueChange = { onHost(it.trim()) },
                label = { Text(stringResource(R.string.setup_server)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = CtrlFieldShape,
                colors = ctrlFieldColors(),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = port,
                onValueChange = { v -> onPort(v.filter { it.isDigit() }.take(5)) },
                label = { Text(stringResource(R.string.setup_port)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = CtrlFieldShape,
                colors = ctrlFieldColors(),
                modifier = Modifier.width(96.dp),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CtrlChip(security == Security.SSL, onClick = { onSecurity(Security.SSL) }, label = stringResource(R.string.security_ssl))
            CtrlChip(security == Security.STARTTLS, onClick = { onSecurity(Security.STARTTLS) }, label = stringResource(R.string.security_starttls))
            CtrlChip(security == Security.NONE, onClick = { onSecurity(Security.NONE) }, label = stringResource(R.string.security_none))
        }
        OutlinedTextField(
            value = user,
            onValueChange = onUser,
            label = { Text(stringResource(R.string.setup_username)) },
            placeholder = { Text(userHint) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = CtrlFieldShape,
            colors = ctrlFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
