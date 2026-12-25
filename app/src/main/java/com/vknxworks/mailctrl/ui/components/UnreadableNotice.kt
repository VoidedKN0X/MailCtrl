package com.vknxworks.mailctrl.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.mailctrl.R
import java.io.IOException
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import com.vknxworks.mailctrl.ui.theme.CtrlColors

/** Something kept on this phone that may turn out not to be readable, what is said then, and what you can do. */
class Unreadable(
    @StringRes val title: Int,
    @StringRes val body: Int,
    @StringRes val sure: Int,
    val now: StateFlow<Boolean>,
    /** True when it is there. */
    val tryAgain: suspend () -> Boolean,
    /** Throws an IOException when it didn't work. */
    val startOver: suspend () -> Unit,
) {
    /** "Not now": once per start of the app is enough. */
    var dismissed by mutableStateOf(false)
}

/** Says of each of [all] that it can't be read, one after the other. Only where the app is unlocked. */
@Composable
fun UnreadableNotices(all: List<Unreadable>) {
    for (u in all) {
        val bad by u.now.collectAsStateWithLifecycle()
        if (bad && !u.dismissed) {
            UnreadableNotice(u, onDismiss = { u.dismissed = true })
            return
        }
    }
}

/** In place of "No keys yet": [u] can't be read. A tap tries again; when that doesn't work, the choice is asked again. */
@Composable
fun UnreadableRow(u: Unreadable, icon: ImageVector) {
    val scope = rememberCoroutineScope()
    GroupRow(stringResource(u.title), stringResource(R.string.settings_unreadable_try_again), icon = icon, iconTint = CtrlColors.Error, onClick = {
        scope.launch {
            val there = try {
                u.tryAgain()
            } catch (_: IOException) {
                false
            }
            if (!there) u.dismissed = false
        }
    })
}

/** [onDismiss] null: there is nothing to go on with, so it stays. */
@Composable
fun UnreadableNotice(u: Unreadable, onDismiss: (() -> Unit)?) {
    val scope = rememberCoroutineScope()
    var busy by remember(u) { mutableStateOf(false) }
    var sure by remember(u) { mutableStateOf(false) }
    var failed by remember(u) { mutableStateOf(false) }

    fun run(action: suspend () -> Boolean) {
        busy = true
        failed = false
        scope.launch {
            try {
                failed = !action()
            } catch (_: IOException) {
                failed = true
            } finally {
                busy = false
            }
        }
    }

    CtrlAlertDialog(
        // Only with its button: a tap beside it would hide something important.
        onDismissRequest = {},
        title = { Text(stringResource(if (sure) R.string.record_sure else u.title)) },
        text = {
            val body = stringResource(if (sure) u.sure else u.body)
            val still = stringResource(if (sure) R.string.settings_unreadable_failed else R.string.record_still)
            Text(if (failed) "$body\n\n$still" else body, Modifier.verticalScroll(rememberScrollState()))
        },
        confirmButton = {
            if (sure) {
                TextButton({ run { u.startOver(); true } }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_start_over)) }
            } else {
                TextButton({ run { u.tryAgain() } }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_try_again)) }
            }
        },
        dismissButton = {
            if (sure) {
                TextButton({ sure = false; failed = false }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_back)) }
            } else {
                if (onDismiss != null) TextButton(onDismiss, enabled = !busy) { Text(stringResource(R.string.record_not_now)) }
                TextButton({ sure = true; failed = false }, enabled = !busy) { Text(stringResource(R.string.settings_unreadable_start_over)) }
            }
        },
    )
}
