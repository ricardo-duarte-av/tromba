@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import pt.aguiarvieira.tromba.core.data.Account
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.ui.Avatar
import pt.aguiarvieira.tromba.core.ui.rememberFullSheetState

/** The reader's picture, which leads to their accounts. A dot says that another one has news. */
@Composable
fun AccountButton(active: Account, onClick: () -> Unit) {
    val viewModel = koinViewModel<AccountsViewModel>()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    val news = accounts.any { it.unread > 0 && it.account.key != active.key }
    val description = stringResource(if (news) R.string.accounts_news else R.string.profile_accounts)
    // Around the button, which would clip the dot. The offset is the room between the picture and the edge of the button.
    BadgedBox(badge = { if (news) Badge(Modifier.offset((-8).dp, 8.dp)) }) {
        IconButton(onClick, Modifier.semantics { contentDescription = description }) { Avatar(active.avatarUrl, 32.dp) }
    }
}

/** Every account of the reader, to switch between, add to or sign out of, and the way to the settings. */
@Composable
fun AccountSheet(active: Account, onAdd: () -> Unit, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    val viewModel = koinViewModel<AccountsViewModel>()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle()
    var signingOut by remember { mutableStateOf<Account?>(null) }
    val sheetState = rememberFullSheetState()
    val scope = rememberCoroutineScope()
    // Everything below belongs to the active account, so the sheet leaves before that changes.
    val closeAnd = { change: () -> Unit ->
        scope.launch { sheetState.hide() }.invokeOnCompletion {
            onDismiss()
            change()
        }
        Unit
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            Text(
                stringResource(R.string.profile_accounts),
                Modifier.padding(bottom = 16.dp),
                style = MaterialTheme.typography.headlineSmallEmphasized
            )
            val count = accounts.size + 1
            accounts.forEachIndexed { index, (account, unread) ->
                val isActive = account.key == active.key
                SegmentedListItem(
                    selected = isActive,
                    onClick = { if (isActive) closeAnd {} else closeAnd { viewModel.switchTo(account) } },
                    shapes = ListItemDefaults.segmentedShapes(index, count),
                    leadingContent = { Avatar(account.avatarUrl, 40.dp) },
                    supportingContent = { Text("@${account.handle}") },
                    overlineContent = if (isActive) {
                        { Text(stringResource(R.string.accounts_active)) }
                    } else {
                        null
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (unread > 0) UnreadBadge(unread)
                            IconButton(onClick = { signingOut = account }) {
                                Icon(
                                    painterResource(TrombaIcons.SignOut),
                                    stringResource(R.string.accounts_sign_out_of, account.handle)
                                )
                            }
                        }
                    }
                ) {
                    Text(account.displayName)
                }
            }
            SegmentedListItem(
                onClick = onAdd,
                shapes = ListItemDefaults.segmentedShapes(count - 1, count),
                leadingContent = { Icon(painterResource(TrombaIcons.Add), contentDescription = null) }
            ) {
                Text(stringResource(R.string.accounts_add))
            }
            SegmentedListItem(
                onClick = onOpenSettings,
                modifier = Modifier.padding(top = 16.dp),
                shapes = ListItemDefaults.segmentedShapes(0, 1),
                leadingContent = { Icon(painterResource(TrombaIcons.Settings), contentDescription = null) }
            ) {
                Text(stringResource(R.string.profile_settings))
            }
        }
    }
    signingOut?.let { account ->
        AlertDialog(
            onDismissRequest = { signingOut = null },
            title = { Text(stringResource(R.string.accounts_sign_out_question, account.handle)) },
            text = { Text(stringResource(R.string.accounts_sign_out_explanation)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        signingOut = null
                        if (account.key == active.key) {
                            closeAnd { viewModel.signOut(account) }
                        } else {
                            viewModel.signOut(account)
                        }
                    }
                ) { Text(stringResource(R.string.accounts_sign_out)) }
            },
            dismissButton = {
                TextButton(onClick = { signingOut = null }) { Text(stringResource(R.string.accounts_cancel)) }
            }
        )
    }
}

@Composable
private fun UnreadBadge(count: Int) {
    val description = pluralStringResource(R.plurals.accounts_unread, count, count)
    Badge(Modifier.clearAndSetSemantics { contentDescription = description }) {
        Text(if (count > MAX_BADGE) "$MAX_BADGE+" else count.toString())
    }
}

private const val MAX_BADGE = 99
