package com.vknxworks.mailctrl.ui.nav
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.vknxworks.mailctrl.ui.components.runTask
import com.vknxworks.mailctrl.ui.components.ConfirmDialog
import com.vknxworks.mailctrl.ui.components.UnreadableNotices
import com.vknxworks.mailctrl.ui.components.UnreadableNotice
import com.vknxworks.mailctrl.ui.components.SettingsNotice
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import com.vknxworks.mailctrl.ui.theme.islandSource

import com.vknxworks.mailctrl.ui.theme.pulseBackground
import com.vknxworks.mailctrl.ui.theme.PulseStatusBar
import com.vknxworks.mailctrl.ui.theme.pulseGlow
import com.vknxworks.mailctrl.ui.theme.LocalCtrlColors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.vknxworks.mailctrl.PendingAction
import android.widget.Toast
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.container
import com.vknxworks.mailctrl.ui.accounts.AccountSetupScreen
import com.vknxworks.mailctrl.ui.compose.ComposeScreen
import com.vknxworks.mailctrl.ui.compose.DraftsScreen
import com.vknxworks.mailctrl.ui.compose.LaterScreen
import com.vknxworks.mailctrl.ui.compose.UndoSendBar
import com.vknxworks.mailctrl.ui.components.CtrlAlertDialog
import com.vknxworks.mailctrl.ui.components.CtrlBottomBar
import com.vknxworks.mailctrl.ui.components.CtrlNavItem
import com.vknxworks.mailctrl.ui.components.LocalBottomClearance
import com.vknxworks.mailctrl.ui.folders.FoldersScreen
import com.vknxworks.mailctrl.ui.inbox.ConversationScreen
import com.vknxworks.mailctrl.ui.inbox.FolderScreen
import com.vknxworks.mailctrl.ui.inbox.InboxScreen
import com.vknxworks.mailctrl.ui.message.MessageScreen
import com.vknxworks.mailctrl.ui.pgp.PgpGenerateScreen
import com.vknxworks.mailctrl.ui.pgp.PgpKeyScreen
import com.vknxworks.mailctrl.ui.pgp.PgpKeysScreen
import com.vknxworks.mailctrl.ui.smime.SmimeCertScreen
import com.vknxworks.mailctrl.ui.smime.SmimeCertsScreen
import com.vknxworks.mailctrl.ui.search.SearchScreen
import com.vknxworks.mailctrl.ui.settings.NotificationsScreen
import com.vknxworks.mailctrl.ui.settings.SettingsScreen
import com.vknxworks.mailctrl.ui.settings.YouScreen
import com.vknxworks.mailctrl.ui.theme.CtrlColors

@Composable
fun AppRoot() {
    val c = LocalContext.current.container
    val accounts by c.accounts.accounts.collectAsStateWithLifecycle()
    val refused by c.offlineRefused.collectAsStateWithLifecycle()
    LaunchedEffect(refused) {
        if (refused) {
            Toast.makeText(c.context, c.context.getString(R.string.offline_refused), Toast.LENGTH_LONG).show()
            c.offlineRefused.value = false
        }
    }
    Surface(Modifier.fillMaxSize().pulseBackground(), color = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground) {
        // No account yet: adding the first one is the start screen.
        // Unless the ones there are can't be read: then that is said, and nothing takes their place by itself.
        val lost by c.accounts.unreadable.collectAsStateWithLifecycle()
        if (lost) UnreadableNotice(c.unreadableAccounts, onDismiss = null)
        else if (accounts.isEmpty()) AccountSetupScreen(accountId = null, first = true) else MainScaffold()
    }
    SettingsNotice(c.settings.safe)
    val askSettings by c.settings.safe.notice.collectAsStateWithLifecycle()
    if (!askSettings) UnreadableNotices(c.unreadable)
    val left by c.askForGood.collectAsStateWithLifecycle()
    if (left.isNotEmpty()) {
        ConfirmDialog(
            stringResource(R.string.delete_for_good_title),
            pluralStringResource(R.plurals.delete_for_good_body, left.size, left.size),
            stringResource(R.string.delete_for_good),
            onDismiss = { c.askForGood.value = emptyList() },
        ) {
            // Taken out first: [left] is empty by the time the task reads it.
            val items = left
            c.askForGood.value = emptyList()
            c.runTask { c.actions.deleteForGood(items) }
        }
    }
    val back by c.cameBack.collectAsStateWithLifecycle()
    if (back > 0) {
        val close = { c.cameBack.value = 0 }
        CtrlAlertDialog(
            onDismissRequest = close,
            confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.ok)) } },
            text = { Text(pluralStringResource(R.plurals.no_trash_back, back, back), Modifier.verticalScroll(rememberScrollState())) },
        )
    }
    val notice by c.notice.collectAsStateWithLifecycle()
    notice?.let { why ->
        val close = { c.notice.value = null }
        CtrlAlertDialog(
            onDismissRequest = close,
            confirmButton = { TextButton(onClick = close) { Text(stringResource(R.string.ok)) } },
            text = { Text(why, Modifier.verticalScroll(rememberScrollState())) },
        )
    }
}

private data class TopDest(val route: Any, val item: CtrlNavItem)

private val topDestinations = listOf(
    TopDest(InboxRoute, CtrlNavItem(R.string.tab_inbox, Icons.Outlined.Inbox)),
    TopDest(FoldersRoute, CtrlNavItem(R.string.tab_folders, Icons.Outlined.FolderOpen)),
    TopDest(SearchRoute, CtrlNavItem(R.string.tab_search, Icons.Outlined.Search)),
)

@Composable
private fun MainScaffold() {
    val c = LocalContext.current.container
    val navController = rememberNavController()
    val navigator = remember(navController) { Navigator(navController) }
    val backStack by navController.currentBackStackEntryAsState()
    val dest = backStack?.destination
    val selectedIndex = topDestinations.indexOfFirst { top -> dest?.hierarchy?.any { it.hasRoute(top.route::class) } == true }

    fun selectTab(i: Int) {
        // The tab you're already on: back to the top of its page.
        if (i == selectedIndex) {
            TabReselect.fire(topDestinations[i].route)
            return
        }
        navController.navigate(topDestinations[i].route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Notifications, mailto: links and shares from other apps.
    val pending by c.pendingAction.collectAsStateWithLifecycle()
    LaunchedEffect(pending, backStack != null) {
        val action = pending ?: return@LaunchedEffect
        if (backStack == null) return@LaunchedEffect
        c.pendingAction.value = null
        when (action) {
            is PendingAction.OpenMessage -> navigator.openMessageFresh(action.accountId, action.folder, action.uid)
            PendingAction.OpenInbox -> selectTab(0)
            is PendingAction.Compose -> {
                c.composeRequest.value = action
                navigator.composeFresh(ComposeRoute(fromRequest = true))
            }
        }
    }

    // The pages move along between the two layouts below. Placed in each of them they would start from nothing every time
    // the phone is turned: what you are writing gone from the screen, a message back at its top.
    val pages = remember(navController) { movableContentOf { AppNavHost(navController) } }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pulseGlow(LocalCtrlColors.current.isDark).windowInsetsPadding(sideInsets())) {
            val wide = maxWidth >= 600.dp
            if (maxWidth >= 600.dp) {
                // Tablets and unfolded foldables: a side rail.
                Row(Modifier.fillMaxSize()) {
                    NavigationRail(
                        containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.material3.MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxHeight().statusBarsPadding().navigationBarsPadding(),
                    ) {
                        Spacer(Modifier.weight(1f))
                        topDestinations.forEachIndexed { i, top ->
                            NavigationRailItem(
                                selected = i == selectedIndex,
                                onClick = { selectTab(i) },
                                icon = { Icon(top.item.icon, contentDescription = stringResource(top.item.label), modifier = Modifier.size(20.dp)) },
                                label = { Text(stringResource(top.item.label)) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CtrlColors.OnAccent,
                                    selectedTextColor = CtrlColors.Text,
                                    indicatorColor = CtrlColors.Accent,
                                    unselectedIconColor = CtrlColors.Muted,
                                    unselectedTextColor = CtrlColors.Muted,
                                ),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().navigationBarsPadding().imePadding()) { pages() }
                }
            } else {
                PhoneLayout(pages, showTabs = selectedIndex >= 0, selectedIndex = selectedIndex, onSelect = ::selectTab)
            }
            // A message held for the Undo seconds: over every screen, above the bottom bar.
            UndoSendBar(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = if (!wide && selectedIndex >= 0) 104.dp else 16.dp),
            )
            PulseStatusBar(LocalCtrlColors.current.isDark)
        }
    }
}

/**
 * Phones: content runs edge to edge and scrolls under the floating Ctrl bottom bar.
 * The bar shows on the main tabs; pushed screens get the full height.
 */
@Composable
private fun PhoneLayout(
    pages: @Composable () -> Unit,
    showTabs: Boolean,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val density = LocalDensity.current
    var overlayHeight by remember { mutableStateOf(0.dp) }

    CompositionLocalProvider(LocalBottomClearance provides if (showTabs) overlayHeight else 0.dp) {
        Box(Modifier.fillMaxSize()) {
            // Pushed screens stop above the navigation bar and the keyboard; the tabs scroll under the bar.
            Box(Modifier.fillMaxSize().then(if (showTabs) Modifier else Modifier.navigationBarsPadding().imePadding())) {
                pages()
            }
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onSizeChanged { overlayHeight = with(density) { it.height.toDp() } }
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                AnimatedVisibility(
                    visible = showTabs,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                ) {
                    CtrlBottomBar(items = topDestinations.map { it.item }, selectedIndex = selectedIndex, onSelect = onSelect)
                }
            }
        }
    }
}

@Composable
private fun AppNavHost(navController: NavHostController) {
    NavHost(navController, startDestination = InboxRoute, modifier = Modifier.islandSource()) {
        composable<InboxRoute> { InboxScreen() }
        composable<FoldersRoute> { FoldersScreen() }
        composable<SearchRoute> { SearchScreen() }

        composable<FolderRoute> {
            val r = it.toRoute<FolderRoute>()
            FolderScreen(r.accountId, r.folder)
        }
        composable<ConversationRoute> {
            val r = it.toRoute<ConversationRoute>()
            ConversationScreen(r.accountId, r.folder, r.uid)
        }
        composable<MessageRoute> {
            val r = it.toRoute<MessageRoute>()
            MessageScreen(r.accountId, r.folder, r.uid)
        }
        composable<ComposeRoute> { ComposeScreen(it.toRoute<ComposeRoute>()) }
        composable<DraftsRoute> { DraftsScreen() }
        composable<LaterRoute> { LaterScreen() }

        composable<YouRoute> { YouScreen() }
        composable<SettingsRoute> { SettingsScreen() }
        composable<NotificationsRoute> { NotificationsScreen() }
        composable<AccountSetupRoute> { AccountSetupScreen(it.toRoute<AccountSetupRoute>().accountId, first = false) }
        composable<PgpKeysRoute> { PgpKeysScreen() }
        composable<PgpKeyRoute> { PgpKeyScreen(it.toRoute<PgpKeyRoute>().fingerprint) }
        composable<SmimeCertsRoute> { SmimeCertsScreen() }
        composable<SmimeCertRoute> { SmimeCertScreen(it.toRoute<SmimeCertRoute>().fingerprint) }
        composable<PgpGenerateRoute> { PgpGenerateScreen(it.toRoute<PgpGenerateRoute>().accountId) }
    }
}

/**
 * Sideways, the navigation buttons and the camera cutout sit at the left or right edge: the screens keep clear of
 * them (the background still runs edge to edge).
 */
@Composable
private fun sideInsets(): androidx.compose.foundation.layout.WindowInsets =
    androidx.compose.foundation.layout.WindowInsets.navigationBars.union(androidx.compose.foundation.layout.WindowInsets.displayCutout)
        .only(androidx.compose.foundation.layout.WindowInsetsSides.Horizontal)
