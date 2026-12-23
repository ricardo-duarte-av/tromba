@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.feed.PostFeed
import pt.aguiarvieira.tromba.core.model.PersonList
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.rememberFullSheetState

/** The reader's lists, as a tab of Explore. */
@Composable
internal fun Lists(
    loader: Loader<List<PersonList>>,
    onCreate: (String, Boolean) -> Unit,
    onOpen: (PersonList) -> Unit,
    padding: PaddingValues,
    scrollToTop: Flow<Unit>
) {
    // Again on coming back from a list, which may be renamed or gone by now.
    LaunchedEffect(loader) { loader.load() }
    val state by loader.state.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    LoadedPane(state, loader::load, padding) { lists ->
        SegmentedColumn(padding, scrollToTop) {
            item(key = "new", contentType = "new") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
                    if (lists.isEmpty()) Text(stringResource(R.string.lists_none))
                    FilledTonalButton(onClick = { creating = true }) { Text(stringResource(R.string.lists_new)) }
                }
            }
            itemsIndexed(lists, key = { _, list -> list.id }, contentType = { _, _ -> "list" }) { index, list ->
                SegmentedListItem(
                    onClick = { onOpen(list) },
                    shapes = ListItemDefaults.segmentedShapes(index, lists.size),
                    leadingContent = { Icon(painterResource(TrombaIcons.List), contentDescription = null) }
                ) {
                    Text(list.title)
                }
            }
        }
    }
    if (creating) {
        ListDialog(
            list = null,
            onSave = { title, exclusive ->
                creating = false
                onCreate(title, exclusive)
            },
            onDismiss = { creating = false }
        )
    }
}

/** Posts by the people in one of the reader's lists. @param title shown until the list itself has loaded. */
@Composable
fun ListScreen(session: Session, id: String, title: String, actions: PostActions, onBack: () -> Unit) {
    val viewModel = koinViewModel<ListViewModel>(key = "${session.account.key}/list/$id") { parametersOf(session, id) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val feed by viewModel.feed.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.deleted) { if (state.deleted) onBack() }
    var showing by rememberSaveable { mutableStateOf<ListPopup?>(null) }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val container = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = container,
        topBar = {
            TopAppBar(
                title = { Text(state.list?.title ?: title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                subtitle = { state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) } },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(TrombaIcons.Back), stringResource(R.string.hashtag_back))
                    }
                },
                actions = { ListMenu(canChange = state.list != null, onSelect = { showing = it }) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = container,
                    scrolledContainerColor = container
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        PostFeed(feed, viewModel.feed, actions, padding)
    }
    val dismiss = { showing = null }
    when (showing) {
        ListPopup.Members -> MembersSheet(viewModel, dismiss)

        ListPopup.Edit -> ListDialog(
            state.list,
            onSave = { newTitle, exclusive ->
                dismiss()
                viewModel.save(newTitle, exclusive)
            },
            onDismiss = dismiss
        )

        ListPopup.Delete -> AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(stringResource(R.string.list_delete_question)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        dismiss()
                        viewModel.delete()
                    }
                ) { Text(stringResource(R.string.list_delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.list_cancel)) } }
        )

        null -> Unit
    }
}

private enum class ListPopup(val label: Int, val icon: Int) {
    Members(R.string.list_members, TrombaIcons.Accounts),
    Edit(R.string.list_edit, TrombaIcons.Edit),
    Delete(R.string.list_delete, TrombaIcons.Delete)
}

@Composable
private fun ListMenu(canChange: Boolean, onSelect: (ListPopup) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(TrombaIcons.More), stringResource(R.string.list_options))
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            ListPopup.entries.forEach { popup ->
                DropdownMenuItem(
                    text = { Text(stringResource(popup.label)) },
                    onClick = {
                        open = false
                        onSelect(popup)
                    },
                    enabled = canChange || popup == ListPopup.Members,
                    leadingIcon = { Icon(painterResource(popup.icon), contentDescription = null) }
                )
            }
        }
    }
}

@Composable
private fun MembersSheet(viewModel: ListViewModel, onDismiss: () -> Unit) {
    LaunchedEffect(viewModel) { viewModel.members.load() }
    val state by viewModel.members.state.collectAsStateWithLifecycle()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            Text(
                stringResource(R.string.list_members),
                Modifier.padding(8.dp).semantics { heading() },
                style = MaterialTheme.typography.titleLargeEmphasized
            )
            val members = state.data
            val error = state.error
            when {
                error != null -> Text(stringResource(error), Modifier.padding(8.dp))
                members == null -> LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
                members.isEmpty() -> Text(stringResource(R.string.list_members_none), Modifier.padding(8.dp))
            }
            members?.forEachIndexed { index, person ->
                MemberRow(person, index, members.size) {
                    IconButton(onClick = { viewModel.remove(person.id) }) {
                        Icon(
                            painterResource(TrombaIcons.Close),
                            stringResource(R.string.list_remove, person.name.text.text)
                        )
                    }
                }
            }
        }
    }
}

/** @param list null for a new one. */
@Composable
private fun ListDialog(list: PersonList?, onSave: (String, Boolean) -> Unit, onDismiss: () -> Unit) {
    val title = rememberTextFieldState(list?.title.orEmpty())
    var exclusive by rememberSaveable { mutableStateOf(list?.exclusive == true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (list == null) R.string.lists_new else R.string.list_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    title,
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.list_name)) },
                    lineLimits = TextFieldLineLimits.SingleLine
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .toggleable(exclusive, role = Role.Switch, onValueChange = { exclusive = it })
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.list_exclusive), Modifier.weight(1f))
                    Switch(exclusive, onCheckedChange = null)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title.text.toString().trim(), exclusive) },
                enabled = title.text.isNotBlank()
            ) { Text(stringResource(R.string.list_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.list_cancel)) } }
    )
}

/** Puts [person] into the reader's lists, or takes them out. Servers only allow this for people the reader follows. */
@Composable
fun MembershipDialog(session: Session, person: ProfileId, onDismiss: () -> Unit) {
    val viewModel = koinViewModel<MembershipViewModel>(key = "${session.account.key}/lists/${person.value}") {
        parametersOf(session, person)
    }
    // The view model outlives the dialog, and lists may have changed since it was last open.
    LaunchedEffect(viewModel) { viewModel.load() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lists_with)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val memberships = state.data
                state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                when {
                    memberships == null -> if (state.error == null) LoadingIndicator()

                    memberships.isEmpty() -> Text(stringResource(R.string.lists_with_none))

                    else -> memberships.forEach { (list, on) ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .toggleable(on, role = Role.Checkbox, onValueChange = { viewModel.set(list, it) })
                                .heightIn(min = 48.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(on, onCheckedChange = null)
                            Text(list.title)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.lists_done)) } }
    )
}
