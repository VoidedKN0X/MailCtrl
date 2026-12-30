package com.vknxworks.mailctrl.ui.inbox
import com.vknxworks.mailctrl.mail.AuthException
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.CreateNewFolder
import com.vknxworks.mailctrl.ui.folders.FolderNameDialog
import com.vknxworks.mailctrl.ui.folders.DeleteFolderDialog
import com.vknxworks.mailctrl.ui.components.SheetAction
import com.vknxworks.mailctrl.ui.components.ActionSheet
import com.vknxworks.mailctrl.mail.FolderRules
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.graphicsLayer

import com.vknxworks.mailctrl.ui.nav.InboxRoute
import com.vknxworks.mailctrl.ui.nav.rememberTabListState
import com.vknxworks.mailctrl.ui.theme.PulseRingHero
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.container
import com.vknxworks.mailctrl.data.MailActions
import com.vknxworks.mailctrl.data.accounts.Account
import com.vknxworks.mailctrl.mail.FolderRole
import com.vknxworks.mailctrl.mail.LockedException
import com.vknxworks.mailctrl.data.cache.FolderPage
import com.vknxworks.mailctrl.mail.PasswordNeededException
import com.vknxworks.mailctrl.ui.components.ConfirmDialog
import com.vknxworks.mailctrl.ui.components.CtrlButtonShape
import com.vknxworks.mailctrl.ui.components.CtrlCardShape
import com.vknxworks.mailctrl.ui.components.CtrlChip
import com.vknxworks.mailctrl.ui.components.CtrlSquareButton
import com.vknxworks.mailctrl.ui.components.LocalBottomClearance
import com.vknxworks.mailctrl.ui.components.MessageView
import com.vknxworks.mailctrl.ui.components.ScreenTopBar
import com.vknxworks.mailctrl.ui.components.TabTitle
import com.vknxworks.mailctrl.ui.components.accountColor
import com.vknxworks.mailctrl.ui.components.friendlyMessage
import com.vknxworks.mailctrl.ui.components.rememberNotificationAccess
import com.vknxworks.mailctrl.ui.components.runTask
import com.vknxworks.mailctrl.ui.nav.AccountSetupRoute
import com.vknxworks.mailctrl.ui.nav.ConversationRoute
import com.vknxworks.mailctrl.ui.nav.LocalNavigator
import com.vknxworks.mailctrl.ui.theme.CtrlColors
import com.vknxworks.mailctrl.ui.theme.Gutter
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** What the Inbox tab shows. */
data class InboxSelection(
    /** "All inboxes" is offered (the setting is on and there's more than one account). */
    val allInboxes: Boolean,
    /** The one account shown, or null for "All inboxes". */
    val selectedId: String?,
    /** The accounts that make up "All inboxes". */
    val inAll: List<Account>,
    /** The accounts whose inbox is shown (refreshed, counted, marked read) right now. */
    val ids: List<String>,
)

/**
 * Which inboxes the Inbox tab shows: the [chosen] account, or "All inboxes" made of the accounts that are in it
 * (all of them when none is, so it's never empty). With one account, or "All inboxes" off, the first account.
 */
fun inboxSelection(accounts: List<Account>, unifiedSetting: Boolean, chosen: String?): InboxSelection {
    val allInboxes = unifiedSetting && accounts.size > 1
    val selectedId = chosen?.takeIf { id -> accounts.any { it.id == id } }
        ?: if (!allInboxes) accounts.firstOrNull()?.id else null
    val inAll = accounts.filter { it.unified }.ifEmpty { accounts }
    val ids = if (selectedId == null) inAll.map { it.id } else listOf(selectedId)
    return InboxSelection(allInboxes, selectedId, inAll, ids)
}

/** How many of a folder's newest messages its list reads at first, and how many more each time you scroll to its end. */
private const val SHOWN_FIRST = 200
private const val SHOWN_MORE = 200

/** A problem refreshing one account, shown above the list. */
private data class AccountProblem(val accountId: String, val error: Throwable)

/** The Inbox tab: every account's inbox together, or one account's. */
@Composable
fun InboxScreen() {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val accounts by c.accounts.accounts.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val version by c.cache.version.collectAsStateWithLifecycle()
    // null = "All inboxes": every account that's in it (its own setting), newest first.
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val sel = inboxSelection(accounts, settings.unifiedInbox, chosen)
    val allInboxes = sel.allInboxes
    val selectedId = sel.selectedId
    val inAll = sel.inAll
    val ids = sel.ids
    // "All inboxes" in the Folders tab opens this view.
    LaunchedEffect(Unit) {
        c.showAllInboxes.collect { show ->
            if (show) {
                chosen = null
                c.showAllInboxes.value = false
            }
        }
    }
    // Unread in each inbox, as on the phone: the chips show them, and "All inboxes" adds up the accounts in it.
    // Snoozed on this phone: not in the list, so not in its numbers either.
    val snoozed by c.snoozes.hidden.collectAsStateWithLifecycle()
    val unreadByAccount by produceState(emptyMap<String, Int>(), version, accounts, snoozed) {
        val counts = c.cache.inboxUnreadByAccount(snoozed)
        value = accounts.associate { it.id to (counts[it.id] ?: 0) }
    }

    // One account's inbox is read from its newest message down to a floor: the newest SHOWN_FIRST at first, and
    // further down as you scroll, so a change doesn't read (and decrypt) every message the phone has of it.
    // The list only reads again when one of the inboxes it shows changed.
    val lists by c.cache.listVersions.collectAsStateWithLifecycle()
    val closed by c.cache.closed.collectAsStateWithLifecycle()
    val listVersion = lists.of(ids, MailActions.INBOX)
    var floor by rememberSaveable(selectedId) { mutableStateOf<Long?>(null) }
    var floorMoves by remember(selectedId) { mutableIntStateOf(0) }
    var movingFloor by remember(selectedId) { mutableStateOf(false) }
    val page by produceState<FolderPage?>(null, listVersion, ids, floorMoves) {
        value = if (selectedId == null) {
            FolderPage(c.cache.unifiedInbox(ids), null, false, 0)
        } else {
            val p = c.cache.page(selectedId, MailActions.INBOX, floor, SHOWN_FIRST)
            if (floor == null) floor = p.floorUid
            p
        }
    }
    val headers = page?.headers
    // Older messages of this inbox that are already on the phone, below what the list shows.
    val olderOnPhone = selectedId != null && page?.olderCached == true
    var refreshing by remember { mutableStateOf(false) }
    val problems = remember { mutableStateListOf<AccountProblem>() }
    val hasMore = remember { mutableStateMapOf<String, Boolean>() }
    var loadingMore by remember { mutableStateOf(false) }
    val selection = remember { mutableStateListOf<String>() }

    /** [force]: pulled down or retried. Otherwise inboxes refreshed a moment ago are left as they are. */
    fun refresh(force: Boolean = true) {
        if (refreshing) return
        val due = if (force) ids else ids.filterNot { c.actions.isFresh(it, MailActions.INBOX) }
        if (due.isEmpty()) return
        if (force) c.trySignInsAgain()
        refreshing = true
        scope.launch {
            val errors = c.actions.refreshInboxes(due)
            problems.removeAll { it.accountId in due }
            errors.forEach { (id, e) -> problems += AccountProblem(id, e) }
            due.filter { it !in errors }.forEach { hasMore[it] = true }
            refreshing = false
        }
    }

    fun loadMore() {
        if (loadingMore) return
        val current = page
        val from = floor
        if (selectedId != null && current != null && current.olderCached && from != null) {
            // What the phone already has comes first; the server is only asked once that has run out.
            if (movingFloor || current.floorUid != from) return
            movingFloor = true
            scope.launch {
                try {
                    floor = c.cache.floorBelow(selectedId, MailActions.INBOX, from, SHOWN_MORE)
                    floorMoves++
                } finally {
                    movingFloor = false
                }
            }
            return
        }
        val more = ids.filter { hasMore[it] != false }
        if (more.isEmpty()) return
        loadingMore = true
        // The list is at the end of what the phone has: what the server sends now goes below it and is shown.
        if (selectedId != null && floor != null) floor = 0L
        scope.launch {
            coroutineScope {
                more.map { id -> async { id to runCatching { c.actions.loadMore(id, MailActions.INBOX) }.getOrDefault(false) } }.awaitAll()
            }.forEach { (id, m) -> hasMore[id] = m }
            loadingMore = false
        }
    }

    // Fresh from the servers every time the tab opens (the cached list shows meanwhile). A refresh still
    // running for the accounts shown before is waited for, so the ones shown now are refreshed too.
    LaunchedEffect(ids) {
        snapshotFlow { refreshing }.first { !it }
        refresh(force = false)
    }

    // Notifications are on from the start: Android asks once whether MailCtrl may show them.
    val access = rememberNotificationAccess()
    LaunchedEffect(Unit) { if (c.settings.currentIfReal()?.notifyEnabled == true) access.askOnce() }

    val unread = if (selectedId != null) unreadByAccount[selectedId] ?: 0 else headers?.count { !it.seen && it.key !in snoozed } ?: 0
    val listState = rememberTabListState(InboxRoute)
    val expandedFab by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val names = remember(accounts, selectedId) {
        if (selectedId == null && accounts.size > 1) accounts.associate { it.id to AccountTag(it.title, accountColor(it)) } else null
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            if (selection.isEmpty()) {
                TabTitle(stringResource(R.string.tab_inbox)) {
                    if (unread > 0) {
                        CtrlSquareButton(Icons.Outlined.DoneAll, stringResource(R.string.mark_all_read), onClick = {
                            val targets = ids
                            c.runTask { targets.forEach { c.actions.markAllRead(it, MailActions.INBOX) } }
                            headers?.let { c.notifier.cancelKeys(it) }
                        })
                        Spacer(Modifier.width(8.dp))
                    }
                }
            } else {
                SelectionTitle(selection.size) { selection.clear() }
            }
            val head = @Composable {
                Column {
                    if (accounts.size > 1) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Gutter),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            fun withCount(label: String, n: Int) = if (n > 0) "$label · $n" else label
                            if (allInboxes) {
                                CtrlChip(
                                    selectedId == null,
                                    onClick = { chosen = null },
                                    label = withCount(stringResource(R.string.all_inboxes), inAll.sumOf { unreadByAccount[it.id] ?: 0 }),
                                )
                            }
                            accounts.forEach { a ->
                                CtrlChip(selectedId == a.id, onClick = { chosen = a.id }, label = withCount(a.title, unreadByAccount[a.id] ?: 0), dot = accountColor(a))
                            }
                        }
                    }
                    problems.filter { it.accountId in ids }.forEach { p -> ProblemBanner(p) { refresh() } }
                }
            }
            val tight = tightWindow()
            if (!tight) head()
            MessageList(
                headers = headers.orEmpty(),
                accountNames = names,
                refreshing = refreshing || headers == null,
                onRefresh = { refresh() },
                hasMore = olderOnPhone || ids.any { hasMore[it] != false },
                loadingMore = loadingMore,
                onLoadMore = ::loadMore,
                selection = selection,
                onOpen = { nav.message(it.accountId, it.folder, it.uid) },
                state = listState,
                onOpenThread = { nav.navigate(ConversationRoute(it.accountId, it.folder, it.uid)) },
                head = if (tight) head else null,
                // Above the Write button (56 dp, 12 dp over the tab bar): under it, Undo couldn't be seen or tapped.
                undoBarLift = if (LocalBottomClearance.current > 0.dp) 68.dp else 72.dp,
                header = if (selection.isEmpty()) {
                    {
                        // Pulse: unread mail as one glowing ring, lit for its share of the messages shown.
                        val shown = headers?.size ?: 0
                        PulseRingHero(
                            value = unread.toString(),
                            label = stringResource(R.string.hero_unread),
                            fraction = if (shown > 0) (unread.toFloat() / shown).coerceAtMost(1f) else 0f,
                            line = accounts.firstOrNull { it.id == selectedId }?.title ?: stringResource(R.string.all_inboxes),
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                } else null,
            ) {
                if (problems.any { it.accountId in ids }) {
                    MessageView(Icons.Outlined.CloudOff, stringResource(R.string.error_load_title), null, actionLabel = stringResource(R.string.retry), onAction = { refresh() })
                } else if (closed) {
                    MessageView(Icons.Outlined.Lock, stringResource(R.string.list_closed), stringResource(R.string.list_closed_body))
                } else {
                    InboxZero(Modifier.padding(bottom = LocalBottomClearance.current))
                }
            }
        }
        if (selection.isEmpty()) {
            val clearance = LocalBottomClearance.current
            ExtendedFloatingActionButton(
                onClick = { nav.compose() },
                expanded = expandedFab,
                // The label goes on the icon: Material leaves the text of an extended button out of what TalkBack reads.
                icon = { Icon(Icons.Outlined.Edit, stringResource(R.string.write), Modifier.size(20.dp)) },
                text = { Text(stringResource(R.string.write)) },
                shape = CtrlButtonShape,
                containerColor = CtrlColors.Accent,
                contentColor = CtrlColors.OnAccent,
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 20.dp, bottom = if (clearance > 0.dp) clearance + 12.dp else 16.dp),
            )
        }
    }
}

/** "Couldn't refresh …": tap to try again, or to type the password again when it's needed. */
@Composable
private fun ProblemBanner(p: AccountProblem, onRetry: () -> Unit) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val account = c.accounts.get(p.accountId)
    val needsPassword = p.error is PasswordNeededException
    val refused = p.error is AuthException
    val locked = p.error is LockedException
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Gutter, vertical = 6.dp)
            .clip(CtrlCardShape)
            .background(CtrlColors.Surface)
            .border(1.dp, CtrlColors.Outline, CtrlCardShape)
            .clickable { if (needsPassword || refused) nav.navigate(AccountSetupRoute(p.accountId)) else onRetry() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(if (needsPassword || refused) Icons.Outlined.Key else Icons.Outlined.ErrorOutline, null, Modifier.size(20.dp), tint = CtrlColors.Error)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.refresh_failed, account?.title ?: ""),
                style = MaterialTheme.typography.bodyMedium,
                color = CtrlColors.Text,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                when {
                    needsPassword -> stringResource(R.string.password_needed_tap)
                    refused -> stringResource(R.string.sign_in_again_tap) + "\n" + p.error.friendlyMessage()
                    locked -> stringResource(R.string.error_locked)
                    else -> p.error.friendlyMessage() + " · " + stringResource(R.string.tap_to_retry)
                },
                style = MaterialTheme.typography.bodySmall,
                color = CtrlColors.Muted,
                maxLines = if (refused) 12 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** One folder of one account. */
@Composable
fun FolderScreen(accountId: String, folder: String) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    val version by c.cache.version.collectAsStateWithLifecycle()
    // Read from the newest message down to a floor that moves down as you scroll (see InboxScreen), and only
    // again when this folder's list changed.
    val lists by c.cache.listVersions.collectAsStateWithLifecycle()
    val closed by c.cache.closed.collectAsStateWithLifecycle()
    val listVersion = lists.of(accountId, folder)
    var floor by rememberSaveable(accountId, folder) { mutableStateOf<Long?>(null) }
    var floorMoves by remember(accountId, folder) { mutableIntStateOf(0) }
    var movingFloor by remember(accountId, folder) { mutableStateOf(false) }
    val page by produceState<FolderPage?>(null, listVersion, accountId, folder, floorMoves) {
        val p = c.cache.page(accountId, folder, floor, SHOWN_FIRST)
        if (floor == null) floor = p.floorUid
        value = p
    }
    val headers = page?.headers
    val info by produceState<com.vknxworks.mailctrl.mail.FolderInfo?>(null, version, accountId, folder) {
        value = c.cache.folders(accountId).firstOrNull { it.fullName == folder }
    }
    var refreshing by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Throwable?>(null) }
    var hasMore by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var emptying by remember { mutableStateOf(false) }
    // A folder of your own: a folder in it, another name, or away with it.
    val all by produceState<List<com.vknxworks.mailctrl.mail.FolderInfo>>(emptyList(), version, accountId) { value = c.cache.folders(accountId) }
    var folderMenu by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val selection = remember { mutableStateListOf<String>() }

    fun refresh(force: Boolean = true) {
        if (refreshing) return
        if (!force && c.actions.isFresh(accountId, folder)) return
        if (force) c.trySignInsAgain()
        refreshing = true
        scope.launch {
            problem = runCatching { c.actions.refresh(accountId, folder) }.exceptionOrNull()
            if (problem == null) hasMore = true
            refreshing = false
        }
    }

    fun loadMore() {
        if (loadingMore) return
        val current = page
        val from = floor
        if (current != null && current.olderCached && from != null) {
            // What the phone already has comes first; the server is only asked once that has run out.
            if (movingFloor || current.floorUid != from) return
            movingFloor = true
            scope.launch {
                try {
                    floor = c.cache.floorBelow(accountId, folder, from, SHOWN_MORE)
                    floorMoves++
                } finally {
                    movingFloor = false
                }
            }
            return
        }
        if (!hasMore) return
        loadingMore = true
        // The list is at the end of what the phone has: what the server sends now goes below it and is shown.
        if (floor != null) floor = 0L
        scope.launch {
            runCatching { c.actions.loadMore(accountId, folder) }
                .onSuccess { hasMore = it }
                .onFailure { problem = it }
            loadingMore = false
        }
    }

    LaunchedEffect(accountId, folder) { refresh(force = false) }

    val f = info
    val title = f?.let { folderName(it) } ?: folder.substringAfterLast('/')
    val role = f?.role ?: FolderRole.OTHER
    val unread = page?.unread ?: 0

    Column(Modifier.fillMaxSize()) {
        if (selection.isEmpty()) {
            ScreenTopBar(title) {
                if (unread > 0) {
                    CtrlSquareButton(Icons.Outlined.DoneAll, stringResource(R.string.mark_all_read), onClick = {
                        c.runTask { c.actions.markAllRead(accountId, folder) }
                    })
                    Spacer(Modifier.width(8.dp))
                }
                if ((role == FolderRole.TRASH || role == FolderRole.JUNK) && !headers.isNullOrEmpty()) {
                    CtrlSquareButton(Icons.Outlined.DeleteSweep, stringResource(R.string.empty_folder), onClick = { emptying = true })
                    Spacer(Modifier.width(8.dp))
                }
                if (f != null && role == FolderRole.OTHER) {
                    CtrlSquareButton(Icons.Outlined.MoreVert, stringResource(R.string.more), onClick = { folderMenu = true })
                    Spacer(Modifier.width(8.dp))
                }
            }
        } else {
            Box(Modifier.statusBarsPadding()) { SelectionTitle(selection.size) { selection.clear() } }
        }
        val tight = tightWindow()
        val head = @Composable { problem?.let { e -> ProblemBanner(AccountProblem(accountId, e)) { refresh() } }; Unit }
        if (!tight) head()
        MessageList(
            headers = headers.orEmpty(),
            accountNames = null,
            refreshing = refreshing || headers == null,
            onRefresh = { refresh() },
            hasMore = hasMore || page?.olderCached == true,
            loadingMore = loadingMore,
            onLoadMore = ::loadMore,
            selection = selection,
            onOpen = { h -> nav.message(h.accountId, h.folder, h.uid) },
            showRecipients = role == FolderRole.SENT || role == FolderRole.DRAFTS,
            onOpenThread = { h -> nav.navigate(ConversationRoute(h.accountId, h.folder, h.uid)) },
            head = if (tight) head else null,
        ) {
            // Not known to be empty when the server couldn't be asked.
            if (problem != null) {
                MessageView(Icons.Outlined.CloudOff, stringResource(R.string.error_load_title), null, actionLabel = stringResource(R.string.retry), onAction = { refresh() })
            } else if (closed) {
                MessageView(Icons.Outlined.Lock, stringResource(R.string.list_closed), stringResource(R.string.list_closed_body))
            } else {
                MessageView(Icons.Outlined.Inbox, stringResource(R.string.folder_empty), null)
            }
        }
    }

    if (f != null && folderMenu) {
        ActionSheet(title, null, buildList {
            add(SheetAction(stringResource(R.string.folder_new_inside), Icons.Outlined.CreateNewFolder) { creating = true })
            if (FolderRules.mayRename(f, all)) add(SheetAction(stringResource(R.string.folder_rename), Icons.Outlined.DriveFileRenameOutline) { renaming = true })
            if (FolderRules.mayDelete(f, all)) add(SheetAction(stringResource(R.string.folder_delete), Icons.Outlined.DeleteOutline, destructive = true) { deleting = true })
        }, onDismiss = { folderMenu = false })
    }
    if (f != null && creating) {
        FolderNameDialog(stringResource(R.string.folder_new_in, title), stringResource(R.string.folder_create), null, "", FolderRules.inside(f, all), onDismiss = { creating = false }) {
            c.actions.createFolder(accountId, f.fullName, it)
        }
    }
    if (f != null && renaming) {
        val beside = all.filter { it.depth == f.depth && it.fullName.dropLast(it.name.length) == f.fullName.dropLast(f.name.length) }.map { it.name }
        FolderNameDialog(stringResource(R.string.folder_rename), stringResource(R.string.folder_rename_do), stringResource(R.string.folder_filters_note), f.name, beside, onDismiss = { renaming = false }) {
            c.actions.renameFolder(accountId, f.fullName, it)
            // Snoozed under the old name: they show again.
            c.snoozes.wake(c.snoozes.load().filter { s -> s.accountId == accountId && (s.folder == f.fullName || all.any { it.fullName == s.folder && FolderRules.isIn(it, f) }) }.map { s -> s.key })
            // The page is about the old name.
            nav.back()
        }
    }
    if (f != null && deleting) {
        DeleteFolderDialog(accountId, f, onDismiss = { deleting = false }) {
            deleting = false
            nav.back()
        }
    }

    if (emptying) {
        ConfirmDialog(
            stringResource(R.string.empty_folder_title, title),
            stringResource(R.string.empty_folder_body),
            stringResource(R.string.empty_folder),
            onDismiss = { emptying = false },
        ) {
            emptying = false
            c.runTask { c.actions.emptyFolder(accountId, folder) }
        }
    }
}


/** Easter egg: an empty inbox is inbox zero, so it gets a small island scene instead of a plain icon. */
@androidx.compose.runtime.Composable
private fun InboxZero(modifier: Modifier = Modifier) {
    val bob by androidx.compose.animation.core.rememberInfiniteTransition(label = "zero").animateFloat(
        initialValue = -6f, targetValue = 6f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(1800, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "bob",
    )
    androidx.compose.foundation.layout.Box(modifier.fillMaxSize().padding(32.dp), contentAlignment = androidx.compose.ui.Alignment.Center) {
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp),
        ) {
            androidx.compose.material3.Text(
                "🏝️",
                fontSize = 64.sp,
                modifier = Modifier.graphicsLayer { translationY = bob.dp.toPx(); rotationZ = bob / 3f },
            )
            androidx.compose.material3.Text(
                stringResource(R.string.egg_inbox_zero),
                style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            androidx.compose.material3.Text(
                stringResource(R.string.egg_inbox_zero_body),
                style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}
