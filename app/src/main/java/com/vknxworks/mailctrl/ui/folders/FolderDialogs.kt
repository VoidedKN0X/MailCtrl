package com.vknxworks.mailctrl.ui.folders

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vknxworks.mailctrl.R
import com.vknxworks.mailctrl.container
import com.vknxworks.mailctrl.data.accounts.Account
import com.vknxworks.mailctrl.mail.FolderInfo
import com.vknxworks.mailctrl.mail.FolderRules
import com.vknxworks.mailctrl.ui.components.CtrlAlertDialog
import com.vknxworks.mailctrl.ui.components.friendlyMessage
import com.vknxworks.mailctrl.ui.theme.CtrlColors
import kotlinx.coroutines.launch

/** Asks the name of a new folder, or a new name; stays open with the reason when the server refuses it. */
@Composable
fun FolderNameDialog(
    title: String,
    confirm: String,
    note: String?,
    initial: String,
    /** The names already used in the same place. */
    there: List<String>,
    onDismiss: () -> Unit,
    onName: suspend (String) -> Unit,
) {
    var name by remember { mutableStateOf(initial) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val problem = FolderRules.problem(name, there.filterNot { it == initial })
    val said = error ?: when (problem) {
        FolderRules.Problem.CHARACTER -> stringResource(R.string.folder_bad_name)
        FolderRules.Problem.STANDARD -> stringResource(R.string.folder_standard_name)
        FolderRules.Problem.EXISTS -> stringResource(R.string.folder_exists)
        FolderRules.Problem.EMPTY, null -> null
    }
    CtrlAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text(stringResource(R.string.folder_name)) },
                    singleLine = true,
                    isError = said != null,
                    supportingText = said?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && problem == null && name.trim() != initial,
                onClick = {
                    busy = true
                    scope.launch {
                        val e = runCatching { onName(name.trim()) }.exceptionOrNull()
                        busy = false
                        if (e == null) onDismiss() else error = e.friendlyMessage()
                    }
                },
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Says what the server has in the folder right now, and only then lets you delete it. */
@Composable
fun DeleteFolderDialog(accountId: String, f: FolderInfo, onDismiss: () -> Unit, onDeleted: () -> Unit) {
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var hasTrash by remember { mutableStateOf(false) }
    val count by produceState<Int?>(null, accountId, f.fullName) {
        value = runCatching {
            c.mail.countIn(accountId, f.fullName).also { if (it > 0) hasTrash = c.mail.special(accountId, Account::trashFolder) != null }
        }.onFailure { error = it.friendlyMessage() }.getOrNull()
    }
    val n = count
    com.vknxworks.mailctrl.ui.components.GuardedScreen()
    CtrlAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(stringResource(R.string.folder_delete_title, f.name)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    when {
                        n == null -> if (error == null) stringResource(R.string.folder_counting) else ""
                        n == 0 -> stringResource(R.string.folder_delete_empty)
                        hasTrash -> pluralStringResource(R.plurals.folder_delete_messages, n, n)
                        else -> stringResource(R.string.folder_no_trash)
                    },
                )
                if (n != null) Text(stringResource(R.string.folder_filters_note), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && error == null && n != null && (n == 0 || hasTrash),
                onClick = {
                    busy = true
                    scope.launch {
                        val e = runCatching { c.actions.deleteFolder(accountId, f.fullName, n ?: 0) }.exceptionOrNull()
                        busy = false
                        if (e == null) onDeleted() else error = e.friendlyMessage()
                    }
                },
            ) { Text(stringResource(R.string.delete), color = if (!busy && error == null && n != null) MaterialTheme.colorScheme.error else CtrlColors.Muted) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
