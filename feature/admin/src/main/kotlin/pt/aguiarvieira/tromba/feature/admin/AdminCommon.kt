@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.AccountAction
import pt.aguiarvieira.tromba.core.model.AccountUndo
import pt.aguiarvieira.tromba.core.model.ManagedAccount
import pt.aguiarvieira.tromba.core.model.Report

/**
 * Chooses what to do to [handle]'s account, with a note to them and whether to email it.
 *
 * @param report whether this answers a report, which the action then resolves.
 */
@Composable
internal fun ActionDialog(
    handle: String,
    report: Boolean,
    onAct: (AccountAction, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var action by rememberSaveable { mutableStateOf(AccountAction.Warn) }
    var notify by rememberSaveable { mutableStateOf(true) }
    val text = rememberTextFieldState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.admin_action_title, handle)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (report) {
                    Text(stringResource(R.string.admin_action_resolves), style = MaterialTheme.typography.bodyMedium)
                }
                Column(Modifier.selectableGroup()) {
                    AccountAction.entries.forEach { choice ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .selectable(choice == action, role = Role.RadioButton) { action = choice }
                                .heightIn(min = 56.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(choice == action, onClick = null)
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(choice.label))
                                Text(
                                    stringResource(choice.detail),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    state = text,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.admin_action_text)) },
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 2)
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .toggleable(notify, role = Role.Switch) { notify = it }
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.admin_action_notify), Modifier.weight(1f))
                    Switch(notify, onCheckedChange = null)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onAct(action, text.text.toString().trim(), notify) }) {
                Text(stringResource(R.string.admin_action_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.admin_cancel)) } }
    )
}

/** Asks before something that is hard to take back. */
@Composable
internal fun ConfirmDialog(title: String, text: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.admin_cancel)) } }
    )
}

/** Shows a message from [message] once, then calls [onShown]. */
@Composable
internal fun ShowMessage(
    @StringRes message: Int?,
    snackbars: androidx.compose.material3.SnackbarHostState,
    onShown: () -> Unit
) {
    val resources = LocalResources.current
    LaunchedEffect(message) {
        message?.let {
            onShown()
            snackbars.showSnackbar(resources.getString(it))
        }
    }
}

@get:StringRes
internal val AccountAction.label
    get() = when (this) {
        AccountAction.Warn -> R.string.admin_action_warn
        AccountAction.Sensitive -> R.string.admin_action_sensitive
        AccountAction.Disable -> R.string.admin_action_disable
        AccountAction.Silence -> R.string.admin_action_silence
        AccountAction.Suspend -> R.string.admin_action_suspend
    }

@get:StringRes
private val AccountAction.detail
    get() = when (this) {
        AccountAction.Warn -> R.string.admin_action_warn_detail
        AccountAction.Sensitive -> R.string.admin_action_sensitive_detail
        AccountAction.Disable -> R.string.admin_action_disable_detail
        AccountAction.Silence -> R.string.admin_action_silence_detail
        AccountAction.Suspend -> R.string.admin_action_suspend_detail
    }

@get:StringRes
internal val AccountUndo.label
    get() = when (this) {
        AccountUndo.Approve -> R.string.admin_undo_approve
        AccountUndo.Reject -> R.string.admin_undo_reject
        AccountUndo.Enable -> R.string.admin_undo_enable
        AccountUndo.Unsensitive -> R.string.admin_undo_unsensitive
        AccountUndo.Unsilence -> R.string.admin_undo_unsilence
        AccountUndo.Unsuspend -> R.string.admin_undo_unsuspend
        AccountUndo.Delete -> R.string.admin_undo_delete
    }

internal val AccountUndo.icon
    get() = when (this) {
        AccountUndo.Approve -> TrombaIcons.Approve
        AccountUndo.Reject -> TrombaIcons.Close
        AccountUndo.Enable -> TrombaIcons.CheckCircle
        AccountUndo.Unsensitive -> TrombaIcons.Hidden
        AccountUndo.Unsilence -> TrombaIcons.Mute
        AccountUndo.Unsuspend -> TrombaIcons.Undo
        AccountUndo.Delete -> TrombaIcons.Delete
    }

@get:StringRes
internal val Report.Reason.label
    get() = when (this) {
        Report.Reason.Spam -> R.string.admin_reason_spam
        Report.Reason.Illegal -> R.string.admin_reason_illegal
        Report.Reason.Rules -> R.string.admin_reason_rules
        Report.Reason.Other -> R.string.admin_reason_other
    }

/** What has been done to the account, most serious first, for a line under its name. */
@Composable
internal fun ManagedAccount.statusText(): String? {
    val states = buildList {
        if (suspended) add(R.string.admin_status_suspended)
        if (silenced) add(R.string.admin_status_silenced)
        if (disabled) add(R.string.admin_status_disabled)
        if (pending) add(R.string.admin_status_pending)
        if (sensitized) add(R.string.admin_status_sensitive)
        if (local && !confirmed) add(R.string.admin_status_unconfirmed)
    }
    if (states.isEmpty()) return null
    val names = states.map { stringResource(it) }
    return remember(names) { names.joinToString(" · ") }
}

/** What can be taken back of what happened to the account. */
internal val ManagedAccount.undos: List<AccountUndo>
    get() = buildList {
        if (pending) {
            add(AccountUndo.Approve)
            add(AccountUndo.Reject)
        }
        if (disabled) add(AccountUndo.Enable)
        if (sensitized) add(AccountUndo.Unsensitive)
        if (silenced) add(AccountUndo.Unsilence)
        if (suspended) {
            add(AccountUndo.Unsuspend)
            add(AccountUndo.Delete)
        }
    }
