@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.moderation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.Filter
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.relative

/** @param onOpen called with the ID of a filter, or null to add one. */
@Composable
fun FiltersScreen(session: Session, onOpen: (String?) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<FiltersViewModel>(key = "${session.account.key}/filters") { parametersOf(session) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.load() }
    val container = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        containerColor = container,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.filters_title)) },
                navigationIcon = { BackButton(onBack) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = container,
                    scrolledContainerColor = container
                )
            )
        },
        floatingActionButton = {
            if (state.filters != null) {
                ExtendedFloatingActionButton(
                    onClick = { onOpen(null) },
                    // Screen readers only get this one: the button hides its text from them.
                    icon = { Icon(painterResource(TrombaIcons.Add), stringResource(R.string.filters_add)) },
                    text = { Text(stringResource(R.string.filters_add)) }
                )
            }
        }
    ) { padding ->
        val filters = state.filters
        val error = state.error
        when {
            filters != null -> FilterList(filters, onOpen, padding)
            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))
            else -> LoadingPane(Modifier.padding(padding))
        }
    }
}

@Composable
private fun FilterList(filters: List<Filter>, onOpen: (String?) -> Unit, padding: PaddingValues) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.fillMaxSize().widthIn(max = 640.dp),
            // The button must not cover the last filter.
            contentPadding = padding + PaddingValues(start = 16.dp, end = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            item(key = "explanation", contentType = "text") {
                Text(
                    stringResource(if (filters.isEmpty()) R.string.filters_none else R.string.filters_explanation),
                    Modifier.padding(bottom = 16.dp)
                )
            }
            itemsIndexed(filters, key = { _, filter -> filter.id!! }, contentType = { _, _ -> "filter" }) { i, filter ->
                SegmentedListItem(
                    onClick = { onOpen(filter.id) },
                    shapes = ListItemDefaults.segmentedShapes(i, filters.size),
                    supportingContent = {
                        val end = filter.expiresAt
                        val action = stringResource(filter.action.label)
                        Text(
                            when {
                                end == null -> action
                                end <= Clock.System.now() -> stringResource(R.string.filter_ended)
                                else -> action + " · " + stringResource(R.string.filter_ends, end.relative())
                            }
                        )
                    }
                ) { Text(filter.title) }
            }
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(painterResource(TrombaIcons.Back), stringResource(R.string.report_back))
    }
}

/** @param id null to add a filter. */
@Composable
fun FilterScreen(session: Session, id: String?, onClose: () -> Unit) {
    val viewModel = koinViewModel<FilterViewModel>(key = "${session.account.key}/filter/$id") {
        parametersOf(FilterRequest(session, id))
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onClose() }
    var deleting by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (id == null) R.string.filter_new else R.string.filter_edit)) },
                navigationIcon = { BackButton(onClose) },
                actions = {
                    if (state.form?.isNew == false) {
                        IconButton(onClick = { deleting = true }, enabled = !state.busy) {
                            Icon(painterResource(TrombaIcons.Delete), stringResource(R.string.filter_delete))
                        }
                    }
                }
            )
        }
    ) { padding ->
        val form = state.form
        val error = state.error
        when {
            form != null -> Form(
                form,
                canBlur = session.account.capabilities.blurFilters,
                error = error,
                busy = state.busy,
                onSave = viewModel::save,
                Modifier.padding(padding)
            )

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.filter_delete_question)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = false
                        viewModel.delete()
                    }
                ) { Text(stringResource(R.string.delete_confirm)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun Form(
    form: FilterForm,
    canBlur: Boolean,
    error: Int?,
    busy: Boolean,
    onSave: () -> Unit,
    modifier: Modifier
) {
    Box(
        modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            OutlinedTextField(
                state = form.title,
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.filter_name)) },
                lineLimits = TextFieldLineLimits.SingleLine
            )
            Section(R.string.filter_words) {
                form.keywords.forEachIndexed { index, keyword ->
                    key(keyword) {
                        KeywordField(keyword, number = index + 1, onRemove = { form.keywords.remove(keyword) })
                    }
                }
                TextButton(onClick = { form.keywords.add(FilterForm.Keyword()) }) {
                    Text(stringResource(R.string.filter_add_word))
                }
            }
            Section(R.string.filter_where) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterContext.entries.forEach { context ->
                        val on = context in form.contexts
                        FilterChip(
                            selected = on,
                            onClick = { form.contexts = if (on) form.contexts - context else form.contexts + context },
                            label = { Text(stringResource(context.label)) },
                            leadingIcon = if (on) {
                                { Icon(painterResource(TrombaIcons.Check), contentDescription = null) }
                            } else {
                                null
                            }
                        )
                    }
                }
            }
            Section(R.string.filter_what) {
                Column(Modifier.selectableGroup()) {
                    FilterAction.entries.filter { it != FilterAction.Blur || canBlur || it == form.action }.forEach {
                        RadioRow(stringResource(it.label), it == form.action) { form.action = it }
                    }
                }
            }
            Expiry(form)
            if (error != null) Text(stringResource(error), color = MaterialTheme.colorScheme.error)
            Button(
                onClick = onSave,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth(),
                enabled = !busy && form.toFilter() != null
            ) { Text(stringResource(R.string.filter_save)) }
        }
    }
}

@Composable
private fun Section(@StringRes title: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMediumEmphasized)
        content()
    }
}

@Composable
private fun KeywordField(keyword: FilterForm.Keyword, number: Int, onRemove: () -> Unit) {
    Column {
        OutlinedTextField(
            state = keyword.text,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.filter_word, number)) },
            trailingIcon = {
                IconButton(onClick = onRemove) {
                    Icon(painterResource(TrombaIcons.Close), stringResource(R.string.filter_remove_word, number))
                }
            },
            lineLimits = TextFieldLineLimits.SingleLine
        )
        SwitchRow(stringResource(R.string.filter_whole_word), keyword.wholeWord) { keyword.wholeWord = it }
    }
}

@Composable
private fun Expiry(form: FilterForm) {
    var open by remember { mutableStateOf(false) }
    val end = form.expiresAt
    Box {
        TextButton(onClick = { open = true }) {
            Text(
                when {
                    end == null -> stringResource(R.string.filter_ends_never)
                    end <= Clock.System.now() -> stringResource(R.string.filter_ended)
                    else -> stringResource(R.string.filter_ends, end.relative())
                }
            )
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            FilterDuration.entries.forEach {
                DropdownMenuItem(
                    text = { Text(stringResource(it.label)) },
                    onClick = {
                        open = false
                        form.expiresAt = it.duration?.let { duration -> Clock.System.now() + duration }
                    }
                )
            }
        }
    }
}

private enum class FilterDuration(@param:StringRes val label: Int, val duration: Duration?) {
    Never(R.string.filter_never, null),
    Day(R.string.filter_1_day, 1.days),
    Week(R.string.filter_7_days, 7.days),
    Month(R.string.filter_30_days, 30.days)
}

@get:StringRes
private val FilterAction.label
    get() = when (this) {
        FilterAction.Warn -> R.string.filter_action_warn
        FilterAction.Blur -> R.string.filter_action_blur
        FilterAction.Hide -> R.string.filter_action_hide
    }

@get:StringRes
private val FilterContext.label
    get() = when (this) {
        FilterContext.Home -> R.string.filter_context_home
        FilterContext.Notifications -> R.string.filter_context_notifications
        FilterContext.Public -> R.string.filter_context_public
        FilterContext.Thread -> R.string.filter_context_thread
        FilterContext.Profile -> R.string.filter_context_profile
    }
