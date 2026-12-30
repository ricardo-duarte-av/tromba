@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.account

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadMoreNearEnd
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.ManagementList
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.MessagePane
import pt.aguiarvieira.tromba.core.ui.Paged
import pt.aguiarvieira.tromba.core.ui.PagedList
import pt.aguiarvieira.tromba.core.ui.PersonItem
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.pagingFooter

/**
 * Whom the reader follows, who follows them or asks to, and whom they mute or block, as the server's relationships
 * page has it, with a way to undo each.
 */
@Composable
fun RelationshipsScreen(session: Session, onOpenPerson: (ProfileId) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<RelationshipsViewModel>(key = "${session.account.key}/relationships") {
        parametersOf(session)
    }
    val tabs = RelationshipTab.entries
    val pager = rememberPagerState { tabs.size }
    val scope = rememberCoroutineScope()
    val snackbars = remember { SnackbarHostState() }
    val failure by viewModel.failure.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    LaunchedEffect(failure) {
        failure?.let {
            viewModel.onFailureShown()
            snackbars.showSnackbar(resources.getString(it))
        }
    }
    var confirming by remember { mutableStateOf<Confirmation?>(null) }
    ManagementScaffold(
        title = stringResource(R.string.relationships_title),
        onBack = onBack,
        modifier = Modifier.containerTransform("account:${AccountScreen.Relationships.name}"),
        snackbars = snackbars
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            PrimaryScrollableTabRow(selectedTabIndex = pager.currentPage) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = pager.currentPage == index,
                        onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        text = { Text(stringResource(tab.title)) }
                    )
                }
            }
            HorizontalPager(pager, Modifier.weight(1f), key = { tabs[it].name }) { page ->
                val tab = tabs[page]
                val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
                if (tab == RelationshipTab.Domains) {
                    Domains(viewModel.domains, bottom, onUnblock = { confirming = Confirmation.OfDomain(it) })
                } else {
                    People(
                        tab,
                        viewModel.people(tab),
                        bottom,
                        onOpenPerson = onOpenPerson,
                        onAct = { person, action ->
                            if (action == PersonAction.Unfollow || action == PersonAction.Remove) {
                                confirming = Confirmation.OfPerson(tab, person, action)
                            } else {
                                viewModel.act(tab, person, action)
                            }
                        }
                    )
                }
            }
        }
    }
    confirming?.let { confirmation ->
        Confirm(
            confirmation,
            onConfirm = {
                confirming = null
                when (confirmation) {
                    is Confirmation.OfPerson -> viewModel.act(
                        confirmation.tab,
                        confirmation.person,
                        confirmation.action
                    )

                    is Confirmation.OfDomain -> viewModel.unblock(confirmation.domain)
                }
            },
            onDismiss = { confirming = null }
        )
    }
}

private sealed interface Confirmation {
    data class OfPerson(val tab: RelationshipTab, val person: AuthorUi, val action: PersonAction) : Confirmation

    data class OfDomain(val domain: String) : Confirmation
}

@Composable
private fun Confirm(confirmation: Confirmation, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val (title, text, button) = when (confirmation) {
        is Confirmation.OfPerson -> if (confirmation.action == PersonAction.Unfollow) {
            Triple(
                stringResource(R.string.relationships_unfollow_title, confirmation.person.handle),
                stringResource(R.string.relationships_unfollow_text),
                stringResource(R.string.relationships_unfollow)
            )
        } else {
            Triple(
                stringResource(R.string.relationships_remove_title, confirmation.person.handle),
                stringResource(R.string.relationships_remove_text),
                stringResource(R.string.relationships_remove)
            )
        }

        is Confirmation.OfDomain -> Triple(
            stringResource(R.string.relationships_unblock_domain_title, confirmation.domain),
            stringResource(R.string.relationships_unblock_domain_text),
            stringResource(R.string.relationships_unblock)
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(button) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.choices_cancel)) } }
    )
}

@Composable
private fun <T> PagedPane(
    list: PagedList<T>,
    padding: PaddingValues,
    @StringRes empty: Int,
    content: LazyListScope.(List<T>) -> Unit
) {
    LaunchedEffect(list) { list.start() }
    val paged: Paged<T> by list.state.collectAsStateWithLifecycle()
    val items = paged.items
    val error = paged.error
    when {
        items == null && error != null -> ErrorPane(error, list::retry, Modifier.padding(padding))

        items == null -> LoadingPane(Modifier.padding(padding))

        else -> PullToRefreshBox(paged.refreshing, onRefresh = list::refresh, Modifier.fillMaxSize()) {
            if (items.isEmpty() && paged.end) {
                MessagePane(empty, Modifier.padding(padding))
            } else {
                val state = rememberLazyListState()
                LoadMoreNearEnd(state, list::more)
                ManagementList(padding, state = state) {
                    content(items)
                    pagingFooter(paged, list::retry)
                }
            }
        }
    }
}

@Composable
private fun People(
    tab: RelationshipTab,
    list: PagedList<AuthorUi>,
    padding: PaddingValues,
    onOpenPerson: (ProfileId) -> Unit,
    onAct: (AuthorUi, PersonAction) -> Unit
) = PagedPane(list, padding, tab.empty) { people ->
    itemsIndexed(people, key = { _, person -> person.id.value }, contentType = { _, _ -> "person" }) { index, person ->
        PersonItem(
            person,
            RowPosition(index, people.size),
            onClick = { onOpenPerson(person.id) },
            modifier = Modifier.animateItem(),
            trailing = {
                Row {
                    tab.actions.forEach { action ->
                        val label = stringResource(action.label, person.handle)
                        if (action == PersonAction.Accept) {
                            FilledTonalIconButton(onClick = { onAct(person, action) }) {
                                Icon(painterResource(action.icon), label)
                            }
                        } else {
                            IconButton(onClick = { onAct(person, action) }) {
                                Icon(painterResource(action.icon), label)
                            }
                        }
                    }
                }
            }
        )
    }
}

@Composable
private fun Domains(list: PagedList<String>, padding: PaddingValues, onUnblock: (String) -> Unit) =
    PagedPane(list, padding, R.string.relationships_domains_empty) { domains ->
        itemsIndexed(domains, key = { _, domain -> domain }, contentType = { _, _ -> "domain" }) { index, domain ->
            MenuRow(
                domain,
                RowPosition(index, domains.size),
                onClick = null,
                modifier = Modifier.animateItem(),
                icon = TrombaIcons.Cloud,
                trailing = {
                    IconButton(onClick = { onUnblock(domain) }) {
                        Icon(
                            painterResource(TrombaIcons.Undo),
                            stringResource(R.string.relationships_unblock_domain, domain)
                        )
                    }
                }
            )
        }
    }

@get:StringRes
private val RelationshipTab.title
    get() = when (this) {
        RelationshipTab.Following -> R.string.relationships_following
        RelationshipTab.Followers -> R.string.relationships_followers
        RelationshipTab.Requests -> R.string.relationships_requests
        RelationshipTab.Muted -> R.string.relationships_muted
        RelationshipTab.Blocked -> R.string.relationships_blocked
        RelationshipTab.Domains -> R.string.relationships_domains
    }

@get:StringRes
private val RelationshipTab.empty
    get() = when (this) {
        RelationshipTab.Following -> R.string.relationships_following_empty
        RelationshipTab.Followers -> R.string.relationships_followers_empty
        RelationshipTab.Requests -> R.string.relationships_requests_empty
        RelationshipTab.Muted -> R.string.relationships_muted_empty
        RelationshipTab.Blocked -> R.string.relationships_blocked_empty
        RelationshipTab.Domains -> R.string.relationships_domains_empty
    }

private val RelationshipTab.actions
    get() = when (this) {
        RelationshipTab.Following -> listOf(PersonAction.Unfollow)
        RelationshipTab.Followers -> listOf(PersonAction.Remove)
        RelationshipTab.Requests -> listOf(PersonAction.Reject, PersonAction.Accept)
        RelationshipTab.Muted -> listOf(PersonAction.Unmute)
        RelationshipTab.Blocked -> listOf(PersonAction.Unblock)
        RelationshipTab.Domains -> emptyList()
    }

/** Takes the handle of the person. */
@get:StringRes
private val PersonAction.label
    get() = when (this) {
        PersonAction.Unfollow -> R.string.relationships_unfollow_person
        PersonAction.Remove -> R.string.relationships_remove_person
        PersonAction.Accept -> R.string.relationships_accept_person
        PersonAction.Reject -> R.string.relationships_reject_person
        PersonAction.Unmute -> R.string.relationships_unmute_person
        PersonAction.Unblock -> R.string.relationships_unblock_person
    }

private val PersonAction.icon
    get() = when (this) {
        PersonAction.Unfollow -> TrombaIcons.PersonRemove
        PersonAction.Remove -> TrombaIcons.PersonOff
        PersonAction.Accept -> TrombaIcons.Check
        PersonAction.Reject -> TrombaIcons.Close
        PersonAction.Unmute -> TrombaIcons.Mute
        PersonAction.Unblock -> TrombaIcons.Block
    }
