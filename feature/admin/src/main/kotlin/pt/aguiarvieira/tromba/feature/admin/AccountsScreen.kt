@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.AccountOrigin
import pt.aguiarvieira.tromba.core.model.AccountStatus
import pt.aguiarvieira.tromba.core.model.AccountUndo
import pt.aguiarvieira.tromba.core.model.ManagedAccount
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.Avatar
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.ManagementList
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.PagedPane
import pt.aguiarvieira.tromba.core.ui.PersonItem
import pt.aguiarvieira.tromba.core.ui.RichText
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SectionHeader
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.relative
import pt.aguiarvieira.tromba.core.ui.shownAvatar

/** The server's accounts, its own or others', by what happened to them, and by name. */
@OptIn(FlowPreview::class)
@Composable
fun AccountsScreen(session: Session, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<AccountsViewModel>(key = "${session.account.key}/admin/accounts") {
        parametersOf(session)
    }
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val list by viewModel.list.collectAsStateWithLifecycle()
    val search = rememberTextFieldState(filter.query)
    LaunchedEffect(search) {
        snapshotFlow { search.text.toString() }.debounce(SEARCH_DELAY).collect { query ->
            viewModel.filter { it.copy(query = query) }
        }
    }
    ManagementScaffold(
        title = stringResource(R.string.admin_accounts),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${AdminScreen.Accounts.name}")
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            Column(
                Modifier.align(Alignment.CenterHorizontally).widthIn(max = 640.dp).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    state = search,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.accounts_search)) },
                    leadingIcon = { Icon(painterResource(TrombaIcons.Search), contentDescription = null) },
                    lineLimits = TextFieldLineLimits.SingleLine
                )
                ConnectedChoice(
                    options = listOf(R.string.accounts_local, R.string.accounts_remote),
                    selected = filter.origin.ordinal,
                    onSelect = { index -> viewModel.filter { it.copy(origin = AccountOrigin.entries[index]) } },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    (listOf(null) + AccountStatus.entries).forEach { status ->
                        if (status == AccountStatus.Pending && filter.origin == AccountOrigin.Remote) return@forEach
                        val selected = filter.status == status
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.filter { it.copy(status = status) } },
                            label = { Text(stringResource(status.label)) },
                            leadingIcon = if (selected) {
                                { Icon(painterResource(TrombaIcons.Check), contentDescription = null) }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
            PagedPane(
                list,
                PaddingValues(bottom = padding.calculateBottomPadding()),
                R.string.accounts_empty,
                Modifier.weight(1f),
                refreshOnShow = true
            ) { accounts ->
                itemsIndexed(accounts, key = { _, item -> item.account.id }, contentType = { _, _ -> "account" }) {
                        index,
                        item
                    ->
                    AccountRow(item.account, item.person, RowPosition(index, accounts.size), onClick = {
                        onOpen(item.account.id)
                    })
                }
            }
        }
    }
}

@Composable
private fun AccountRow(account: ManagedAccount, person: AuthorUi, position: RowPosition, onClick: () -> Unit) {
    val detail = listOfNotNull(
        account.statusText(),
        account.email,
        stringResource(R.string.accounts_joined, account.createdAt.relative())
    ).joinToString("\n")
    PersonItem(
        person,
        position,
        onClick = onClick,
        modifier = Modifier.containerTransform("account:${account.id}"),
        detail = detail,
        trailing = { Icon(painterResource(TrombaIcons.Next), contentDescription = null) }
    )
}

/** One account as moderators see it, with what they can do to it and what they can take back. */
@Composable
fun ManagedAccountScreen(session: Session, id: String, onOpenProfile: (ProfileId) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<ManagedAccountViewModel>(key = "${session.account.key}/admin/account/$id") {
        parametersOf(session, id)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }
    val snackbars = remember { SnackbarHostState() }
    ShowMessage(state.message, snackbars, viewModel::onMessageShown)
    var acting by rememberSaveable { mutableStateOf(false) }
    var confirming by rememberSaveable { mutableStateOf<AccountUndo?>(null) }
    val account = state.account
    val person = state.person
    ManagementScaffold(
        title = person?.handle?.let { "@$it" } ?: "",
        onBack = onBack,
        modifier = Modifier.containerTransform("account:$id"),
        snackbars = snackbars
    ) { padding ->
        val error = state.error
        when {
            account != null && person != null -> {
                val facts = account.facts()
                ManagementList(padding, bottomSpace = true) {
                    item(key = "header", contentType = "header") {
                        Header(account, person, state.working, onAct = { acting = true }, onOpenProfile = {
                            onOpenProfile(account.author.id)
                        })
                    }
                    val undos = account.undos
                    if (undos.isNotEmpty()) {
                        item(key = "undo-title", contentType = "title") {
                            SectionHeader(stringResource(R.string.account_undo))
                        }
                        itemsIndexed(undos, key = { _, undo -> "undo:$undo" }, contentType = { _, _ -> "undo" }) {
                                index,
                                undo
                            ->
                            MenuRow(
                                stringResource(undo.label),
                                RowPosition(index, undos.size),
                                onClick = {
                                    if (undo == AccountUndo.Delete || undo == AccountUndo.Reject) {
                                        confirming = undo
                                    } else {
                                        viewModel.undo(undo)
                                    }
                                },
                                icon = undo.icon,
                                enabled = !state.working
                            )
                        }
                    }
                    item(key = "facts-title", contentType = "title") {
                        SectionHeader(stringResource(R.string.account_facts))
                    }
                    itemsIndexed(facts, key = { _, fact -> "fact:${fact.title}" }, contentType = { _, _ -> "fact" }) {
                            index,
                            fact
                        ->
                        MenuRow(
                            stringResource(fact.title),
                            RowPosition(index, facts.size),
                            onClick = null,
                            icon = fact.icon,
                            detail = fact.value
                        )
                    }
                }
            }

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
    if (acting && account != null) {
        ActionDialog(
            account.author.handle,
            report = false,
            onAct = { action, text, notify ->
                acting = false
                viewModel.act(action, text, notify)
            },
            onDismiss = { acting = false }
        )
    }
    confirming?.let { undo ->
        val handle = account?.author?.handle.orEmpty()
        ConfirmDialog(
            title = stringResource(
                if (undo == AccountUndo.Delete) R.string.account_delete_title else R.string.account_reject_title,
                handle
            ),
            text = stringResource(
                if (undo == AccountUndo.Delete) R.string.account_delete_text else R.string.account_reject_text
            ),
            confirm = stringResource(undo.label),
            onConfirm = {
                confirming = null
                viewModel.undo(undo)
            },
            onDismiss = { confirming = null }
        )
    }
}

@Composable
private fun Header(
    account: ManagedAccount,
    person: AuthorUi,
    working: Boolean,
    onAct: () -> Unit,
    onOpenProfile: () -> Unit
) {
    Surface(
        Modifier.fillMaxWidth().padding(bottom = 8.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(person.shownAvatar(), 64.dp)
                Column(Modifier.weight(1f)) {
                    RichText(person.name, maxLines = 2, style = MaterialTheme.typography.titleLargeEmphasized)
                    Text(
                        "@${person.handle}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    account.statusText()?.let {
                        Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onAct, enabled = !working, shapes = ButtonDefaults.shapes()) {
                    Icon(painterResource(TrombaIcons.Gavel), contentDescription = null)
                    Text(stringResource(R.string.account_moderate), Modifier.padding(start = 8.dp))
                }
                OutlinedButton(onClick = onOpenProfile, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.account_open_profile))
                }
            }
        }
    }
}

private class Fact(@param:StringRes val title: Int, val value: String, val icon: Int)

@Composable
private fun ManagedAccount.facts(): List<Fact> = listOfNotNull(
    role?.let { Fact(R.string.account_role, it, TrombaIcons.Badge) },
    email?.let {
        val confirmation = stringResource(if (confirmed) R.string.account_confirmed else R.string.account_unconfirmed)
        Fact(R.string.account_email, "$it\n$confirmation", TrombaIcons.Direct)
    },
    ip?.let { Fact(R.string.account_ip, it, TrombaIcons.IpRules) },
    Fact(R.string.account_joined, createdAt.relative(), TrombaIcons.Schedule),
    domain?.let { Fact(R.string.account_domain, it, TrombaIcons.Cloud) },
    locale?.let { Fact(R.string.account_locale, it, TrombaIcons.Public) },
    Fact(
        R.string.account_counts,
        stringResource(R.string.account_counts_value, posts, followers, following),
        TrombaIcons.Groups
    ),
    inviteRequest?.takeIf { it.isNotBlank() }?.let { Fact(R.string.account_invite_request, it, TrombaIcons.Feedback) }
)

@get:StringRes
private val AccountStatus?.label
    get() = when (this) {
        null -> R.string.accounts_all
        AccountStatus.Active -> R.string.accounts_active
        AccountStatus.Pending -> R.string.accounts_pending
        AccountStatus.Disabled -> R.string.accounts_disabled
        AccountStatus.Silenced -> R.string.accounts_silenced
        AccountStatus.Suspended -> R.string.accounts_suspended
    }

private const val SEARCH_DELAY = 400L
