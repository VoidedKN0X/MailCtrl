package com.vknxworks.mailctrl.ui.components
import com.vknxworks.mailctrl.container
import androidx.compose.ui.platform.LocalContext
import com.vknxworks.mailctrl.data.settings.SettingsUnreadableException
import com.vknxworks.mailctrl.data.lock.LockStillOnException
import com.vknxworks.mailctrl.data.local.NotSavedException
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import com.vknxworks.mailctrl.ui.theme.CtrlColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.str

/** A message for people, not developers, for anything that went wrong. */
fun Throwable.friendlyMessage(): String = when (this) {
    is java.net.UnknownHostException -> str(R.string.error_unknown_host)
    is java.net.SocketTimeoutException -> str(R.string.error_timeout)
    is NotSavedException -> str(R.string.error_not_saved)
    is LockStillOnException -> str(R.string.lock_off_failed)
    is SettingsUnreadableException -> str(R.string.settings_unreadable)
    is java.io.IOException -> message?.takeIf { it.isNotBlank() } ?: str(R.string.error_connect)
    else -> message?.takeIf { it.isNotBlank() } ?: str(R.string.error_generic)
}

@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CtrlColors.AccentText, trackColor = CtrlColors.Track) }
}

@Composable
fun ErrorView(message: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    val retry = stringResource(R.string.retry)
    val c = LocalContext.current.container
    MessageView(Icons.Outlined.ErrorOutline, stringResource(R.string.error_load_title), message, modifier, actionLabel = onRetry?.let { retry }, onAction = onRetry?.let { again -> { c.trySignInsAgain(); again() } })
}

@Composable
fun MessageView(
    icon: ImageVector,
    title: String,
    body: String? = null,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    // Clear of the floating bottom bar, and scrolling when large text or a short window doesn't fit it all.
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxSize().padding(bottom = LocalBottomClearance.current)) {
        // Inside a parent that already scrolls (unbounded height), no scrolling of its own: nested scrolling crashes.
        val minHeight = maxHeight
        val scroll = if (constraints.hasBoundedHeight) {
            Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).heightIn(min = minHeight)
        } else {
            Modifier
        }
    Box(Modifier.fillMaxWidth().then(scroll).padding(32.dp), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 360.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(CtrlColors.Surface).border(1.dp, CtrlColors.Outline, RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, Modifier.size(30.dp), tint = CtrlColors.Muted)
            }
            Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            if (body != null) {
                Text(
                    body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            if (actionLabel != null && onAction != null) {
                CtrlSecondaryButton(actionLabel, onClick = onAction)
            }
        }
    }
    }
}
