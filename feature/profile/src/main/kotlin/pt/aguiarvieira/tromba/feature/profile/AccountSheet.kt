@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import pt.aguiarvieira.tromba.core.data.Account
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.ui.Avatar
import pt.aguiarvieira.tromba.core.ui.rememberFullSheetState

@Composable
internal fun AccountSheet(active: Account, onAdd: () -> Unit, onDismiss: () -> Unit) {
    val viewModel = koinViewModel<AccountsViewModel>()
    val accounts by viewModel.accounts.collectAsStateWithLifecycle(emptyList())
    var signingOut by remember { mutableStateOf<Account?>(null) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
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
            accounts.forEachIndexed { index, account ->
                val isActive = account.key == active.key
                SegmentedListItem(
                    selected = isActive,
                    onClick = { if (isActive) onDismiss() else viewModel.switchTo(account) },
                    shapes = ListItemDefaults.segmentedShapes(index, count),
                    leadingContent = { Avatar(account.avatarUrl, 40.dp) },
                    supportingContent = { Text("@${account.handle}") },
                    overlineContent = if (isActive) {
                        { Text(stringResource(R.string.accounts_active)) }
                    } else {
                        null
                    },
                    trailingContent = {
                        IconButton(onClick = { signingOut = account }) {
                            Icon(painterResource(TrombaIcons.SignOut), stringResource(R.string.accounts_sign_out))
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
                        viewModel.signOut(account)
                    }
                ) { Text(stringResource(R.string.accounts_sign_out)) }
            },
            dismissButton = {
                TextButton(onClick = { signingOut = null }) { Text(stringResource(R.string.accounts_cancel)) }
            }
        )
    }
}
