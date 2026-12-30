package pt.aguiarvieira.tromba.feature.account

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.EditableProfile
import pt.aguiarvieira.tromba.core.model.PostingDefaults
import pt.aguiarvieira.tromba.core.model.ProfileChange
import pt.aguiarvieira.tromba.core.model.QuotePolicy
import pt.aguiarvieira.tromba.core.model.Visibility
import pt.aguiarvieira.tromba.core.ui.ChoiceRow
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.ManagementList
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SectionHeader
import pt.aguiarvieira.tromba.core.ui.SwitchRow
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.userMessage

/**
 * Something the server keeps that changes as soon as the reader chooses, and goes back if the server refuses.
 *
 * @property value null until loaded.
 * @property failed whether the latest change was refused, until shown.
 */
internal data class Choices<T>(
    val value: T? = null,
    @param:StringRes val error: Int? = null,
    val saving: Boolean = false,
    @param:StringRes val failed: Int? = null
)

internal abstract class ChoicesViewModel<T : Any> : ViewModel() {
    private val mutableState = MutableStateFlow(Choices<T>())
    val state: StateFlow<Choices<T>> = mutableState.asStateFlow()

    protected abstract suspend fun read(): T

    /** @return what the server has now. */
    protected abstract suspend fun write(before: T, after: T): T

    fun load() {
        mutableState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                val value = read()
                mutableState.update { it.copy(value = value) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
    }

    fun change(transform: (T) -> T) {
        val current = mutableState.value
        val before = current.value ?: return
        if (current.saving) return
        val after = transform(before)
        mutableState.update { it.copy(value = after, saving = true, failed = null) }
        viewModelScope.launch {
            try {
                val saved = write(before, after)
                mutableState.update { it.copy(value = saved, saving = false) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(value = before, saving = false, failed = e.userMessage) }
            }
        }
    }

    fun onFailureShown() = mutableState.update { it.copy(failed = null) }
}

internal class PostingDefaultsViewModel(private val session: Session, private val accounts: AccountRepository) :
    ChoicesViewModel<PostingDefaults>() {
    private val management = requireNotNull(session.backend.accountManagement)

    init {
        load()
    }

    override suspend fun read() = management.postingDefaults()

    override suspend fun write(before: PostingDefaults, after: PostingDefaults): PostingDefaults {
        management.savePostingDefaults(after)
        // New posts start from what the account says, which the app keeps.
        accounts.refresh(session)
        return after
    }
}

internal class PrivacyViewModel(private val session: Session) : ChoicesViewModel<EditableProfile>() {
    private val management = requireNotNull(session.backend.accountManagement)

    init {
        load()
    }

    override suspend fun read() = management.profile()

    /** Sends only what changed, so that nothing else of the profile can go back to an older version. */
    override suspend fun write(before: EditableProfile, after: EditableProfile): EditableProfile =
        management.saveProfile(
            ProfileChange(
                locked = after.locked.takeIf { it != before.locked },
                discoverable = after.discoverable.takeIf { it != before.discoverable },
                indexable = after.indexable.takeIf { it != before.indexable },
                hideCollections = after.hideCollections.takeIf { it != before.hideCollections }
            )
        )
}

/** Shows a refusal from the server, then forgets it. */
@Composable
private fun <T : Any> rememberFailures(viewModel: ChoicesViewModel<T>, state: Choices<T>): SnackbarHostState {
    val snackbars = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(state.failed) {
        state.failed?.let {
            viewModel.onFailureShown()
            snackbars.showSnackbar(resources.getString(R.string.choices_failed, resources.getString(it)))
        }
    }
    return snackbars
}

/** What new posts get unless they say otherwise, as the server's posting defaults page has it. */
@Composable
fun PostingDefaultsScreen(session: Session, onBack: () -> Unit) {
    val viewModel = koinViewModel<PostingDefaultsViewModel>(key = "${session.account.key}/posting-defaults") {
        parametersOf(session)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ManagementScaffold(
        title = stringResource(R.string.posting_title),
        onBack = onBack,
        modifier = Modifier.containerTransform("account:${AccountScreen.PostingDefaults.name}"),
        snackbars = rememberFailures(viewModel, state)
    ) { padding ->
        val defaults = state.value
        val error = state.error
        when {
            defaults != null -> ManagementList(padding) {
                sectionHeader("visibility", R.string.posting_visibility, R.string.posting_visibility_detail)
                VISIBILITIES.forEachIndexed { index, (visibility, label) ->
                    item(key = "visibility:$visibility") {
                        ChoiceRow(
                            stringResource(label),
                            RowPosition(index, VISIBILITIES.size),
                            selected = defaults.visibility == visibility,
                            onClick = { viewModel.change { it.copy(visibility = visibility) } },
                            icon = visibility.icon
                        )
                    }
                }
                defaults.quotePolicy?.let { policy ->
                    sectionHeader("quotes", R.string.posting_quotes, R.string.posting_quotes_detail)
                    QUOTE_POLICIES.forEachIndexed { index, (choice, label) ->
                        item(key = "quotes:$choice") {
                            ChoiceRow(
                                stringResource(label),
                                RowPosition(index, QUOTE_POLICIES.size),
                                selected = policy == choice,
                                onClick = { viewModel.change { it.copy(quotePolicy = choice) } }
                            )
                        }
                    }
                }
                sectionHeader("content", R.string.posting_content)
                item(key = "sensitive") {
                    SwitchRow(
                        stringResource(R.string.posting_sensitive),
                        RowPosition(0, 2),
                        defaults.sensitive,
                        onCheckedChange = { on -> viewModel.change { it.copy(sensitive = on) } },
                        detail = stringResource(R.string.posting_sensitive_detail)
                    )
                }
                item(key = "language") {
                    LanguageRow(defaults.language, RowPosition(1, 2)) { code ->
                        viewModel.change { it.copy(language = code) }
                    }
                }
            }

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
}

private val VISIBILITIES = listOf(
    Visibility.Public to R.string.posting_visibility_public,
    Visibility.Unlisted to R.string.posting_visibility_unlisted,
    Visibility.Followers to R.string.posting_visibility_followers
)

private val QUOTE_POLICIES = listOf(
    QuotePolicy.Public to R.string.posting_quotes_public,
    QuotePolicy.Followers to R.string.posting_quotes_followers,
    QuotePolicy.Nobody to R.string.posting_quotes_nobody
)

private val Visibility.icon
    get() = when (this) {
        Visibility.Public -> TrombaIcons.Public
        Visibility.Unlisted -> TrombaIcons.Unlisted
        Visibility.Followers -> TrombaIcons.Lock
        Visibility.Direct -> TrombaIcons.Direct
    }

private fun LazyListScope.sectionHeader(key: String, @StringRes title: Int, @StringRes detail: Int? = null) =
    item(key = "header:$key", contentType = "header") {
        SectionHeader(stringResource(title), detail = detail?.let { stringResource(it) })
    }

/** Every language that servers know by its two letters, by its name in the reader's language. */
@Composable
private fun LanguageRow(language: String?, position: RowPosition, onChoose: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val languages = remember(locale) {
        Locale.getISOLanguages().map { it to Locale.forLanguageTag(it).getDisplayLanguage(locale) }
            .filter { (code, name) -> name.isNotBlank() && name != code }
            .sortedBy { it.second.lowercase(locale) }
    }
    val current = language?.let { Locale.forLanguageTag(it).getDisplayLanguage(locale) }
        ?: stringResource(R.string.posting_language_unset)
    MenuRow(
        stringResource(R.string.posting_language),
        position,
        onClick = { open = true },
        detail = "$current\n${stringResource(R.string.posting_language_detail)}"
    )
    if (!open) return
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(stringResource(R.string.posting_language)) },
        text = {
            LazyColumn(Modifier.selectableGroup()) {
                items(languages, key = { it.first }) { (code, name) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .selectable(code == language, role = Role.RadioButton) {
                                open = false
                                if (code != language) onChoose(code)
                            }
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(code == language, onClick = null)
                        Text(name)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.choices_cancel)) } }
    )
}

/** Who finds the reader and what they see of them, as the server's privacy and reach page has it. */
@Composable
fun PrivacyScreen(session: Session, onBack: () -> Unit) {
    val viewModel = koinViewModel<PrivacyViewModel>(key = "${session.account.key}/privacy") { parametersOf(session) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ManagementScaffold(
        title = stringResource(R.string.privacy_title),
        onBack = onBack,
        modifier = Modifier.containerTransform("account:${AccountScreen.Privacy.name}"),
        snackbars = rememberFailures(viewModel, state)
    ) { padding ->
        val profile = state.value
        val error = state.error
        when {
            profile != null -> ManagementList(padding) {
                sectionHeader("discovery", R.string.privacy_discovery, R.string.privacy_discovery_detail)
                item(key = "discoverable") {
                    SwitchRow(
                        stringResource(R.string.privacy_discoverable),
                        RowPosition(0, 2),
                        profile.discoverable == true,
                        onCheckedChange = { on -> viewModel.change { it.copy(discoverable = on) } },
                        detail = stringResource(R.string.privacy_discoverable_detail),
                        icon = TrombaIcons.Explore
                    )
                }
                item(key = "indexable") {
                    SwitchRow(
                        stringResource(R.string.privacy_indexable),
                        RowPosition(1, 2),
                        profile.indexable == true,
                        onCheckedChange = { on -> viewModel.change { it.copy(indexable = on) } },
                        detail = stringResource(R.string.privacy_indexable_detail),
                        icon = TrombaIcons.Search
                    )
                }
                sectionHeader("network", R.string.privacy_network)
                item(key = "locked") {
                    SwitchRow(
                        stringResource(R.string.privacy_locked),
                        RowPosition(0, 2),
                        profile.locked,
                        onCheckedChange = { on -> viewModel.change { it.copy(locked = on) } },
                        detail = stringResource(R.string.privacy_locked_detail),
                        icon = TrombaIcons.PersonAdd
                    )
                }
                item(key = "hide-collections") {
                    SwitchRow(
                        stringResource(R.string.privacy_hide_collections),
                        RowPosition(1, 2),
                        profile.hideCollections == true,
                        onCheckedChange = { on -> viewModel.change { it.copy(hideCollections = on) } },
                        detail = stringResource(R.string.privacy_hide_collections_detail),
                        icon = TrombaIcons.Groups
                    )
                }
            }

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
}
