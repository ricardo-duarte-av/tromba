@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.account

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.FeaturedHashtag
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.ManagementList
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.PersonItem
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SectionHeader
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

/** @property loaded false until the first answer. */
internal data class FeaturedState(
    val loaded: Boolean = false,
    @param:StringRes val error: Int? = null,
    val hashtags: List<FeaturedHashtag> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val people: List<AuthorUi> = emptyList(),
    val adding: Boolean = false,
    @param:StringRes val failed: Int? = null
)

internal class FeaturedViewModel(session: Session) : ViewModel() {
    private val management = requireNotNull(session.backend.accountManagement)
    private val mutableState = MutableStateFlow(FeaturedState())
    val state: StateFlow<FeaturedState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                val hashtags = async { management.featuredHashtags() }
                val suggestions = async { management.suggestedHashtags() }
                val people = management.endorsements()
                val shown = withContext(Dispatchers.Default) { people.map { it.toUi() } }
                mutableState.update {
                    it.copy(
                        loaded = true,
                        hashtags = hashtags.await(),
                        suggestions = suggestions.await(),
                        people = shown
                    )
                }
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
    }

    /** @param name with or without the `#`. */
    fun feature(name: String) {
        val tag = name.trim().removePrefix("#")
        if (tag.isEmpty() || mutableState.value.adding) return
        mutableState.update { it.copy(adding = true, failed = null) }
        viewModelScope.launch {
            try {
                val featured = management.featureHashtag(tag)
                mutableState.update { state ->
                    state.copy(
                        adding = false,
                        hashtags = state.hashtags + featured,
                        suggestions = state.suggestions.filterNot { it.equals(tag, ignoreCase = true) }
                    )
                }
            } catch (e: BackendException) {
                mutableState.update { it.copy(adding = false, failed = e.userMessage) }
            }
        }
    }

    fun unfeature(hashtag: FeaturedHashtag) {
        val before = mutableState.value
        mutableState.update { it.copy(hashtags = it.hashtags - hashtag) }
        attempt({ mutableState.update { it.copy(hashtags = before.hashtags) } }) {
            management.unfeatureHashtag(hashtag.id)
        }
    }

    fun unendorse(person: AuthorUi) {
        val before = mutableState.value
        mutableState.update { it.copy(people = it.people - person) }
        attempt({ mutableState.update { it.copy(people = before.people) } }) { management.unendorse(person.id) }
    }

    private fun attempt(undo: () -> Unit, call: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                call()
            } catch (e: BackendException) {
                undo()
                mutableState.update { it.copy(failed = e.userMessage) }
            }
        }
    }

    fun onFailureShown() = mutableState.update { it.copy(failed = null) }
}

/** The hashtags and people the reader's profile puts forward, as the server's featured page has them. */
@Composable
fun FeaturedScreen(session: Session, onOpenPerson: (ProfileId) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<FeaturedViewModel>(key = "${session.account.key}/featured") { parametersOf(session) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(state.failed) {
        state.failed?.let {
            viewModel.onFailureShown()
            snackbars.showSnackbar(resources.getString(R.string.choices_failed, resources.getString(it)))
        }
    }
    val entry = remember { TextFieldState() }
    ManagementScaffold(
        title = stringResource(R.string.featured_title),
        onBack = onBack,
        modifier = Modifier.containerTransform("account:${AccountScreen.Featured.name}"),
        snackbars = snackbars
    ) { padding ->
        val error = state.error
        when {
            state.loaded -> ManagementList(padding) {
                item(key = "hashtags", contentType = "header") {
                    SectionHeader(
                        stringResource(R.string.featured_hashtags),
                        detail = stringResource(R.string.featured_hashtags_detail)
                    )
                }
                item(key = "add", contentType = "add") {
                    AddHashtag(entry, state.adding) {
                        viewModel.feature(entry.text.toString())
                        entry.clearText()
                    }
                }
                if (state.suggestions.isNotEmpty()) {
                    item(key = "suggestions", contentType = "suggestions") {
                        FlowRow(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.suggestions.forEach { name ->
                                SuggestionChip(
                                    onClick = { viewModel.feature(name) },
                                    label = { Text("#$name") },
                                    icon = { Icon(painterResource(TrombaIcons.Add), contentDescription = null) }
                                )
                            }
                        }
                    }
                }
                itemsIndexed(state.hashtags, key = { _, tag -> "tag:${tag.id}" }, contentType = { _, _ -> "tag" }) {
                        index,
                        tag
                    ->
                    MenuRow(
                        "#${tag.name}",
                        RowPosition(index, state.hashtags.size),
                        onClick = null,
                        modifier = Modifier.animateItem(),
                        icon = TrombaIcons.Tag,
                        detail = pluralStringResource(R.plurals.featured_hashtag_posts, tag.posts, tag.posts),
                        trailing = {
                            IconButton(onClick = { viewModel.unfeature(tag) }) {
                                Icon(
                                    painterResource(TrombaIcons.Delete),
                                    stringResource(R.string.featured_unfeature_hashtag, tag.name)
                                )
                            }
                        }
                    )
                }
                item(key = "people", contentType = "header") {
                    SectionHeader(
                        stringResource(R.string.featured_people),
                        detail = stringResource(R.string.featured_people_detail)
                    )
                }
                if (state.people.isEmpty()) {
                    item(key = "people-empty", contentType = "empty") {
                        MenuRow(stringResource(R.string.featured_people_empty), RowPosition(0, 1), onClick = null)
                    }
                }
                itemsIndexed(state.people, key = { _, person -> "person:${person.id.value}" }, contentType = { _, _ ->
                    "person"
                }) { index, person ->
                    PersonItem(
                        person,
                        RowPosition(index, state.people.size),
                        onClick = { onOpenPerson(person.id) },
                        modifier = Modifier.animateItem(),
                        trailing = {
                            IconButton(onClick = { viewModel.unendorse(person) }) {
                                Icon(
                                    painterResource(TrombaIcons.Delete),
                                    stringResource(R.string.featured_unendorse, person.handle)
                                )
                            }
                        }
                    )
                }
            }

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
}

@Composable
private fun AddHashtag(entry: TextFieldState, adding: Boolean, onAdd: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedTextField(
            state = entry,
            modifier = Modifier.weight(1f),
            label = { Text(stringResource(R.string.featured_add_label)) },
            prefix = { Text("#") },
            lineLimits = TextFieldLineLimits.SingleLine,
            onKeyboardAction = { onAdd() }
        )
        Button(
            onClick = onAdd,
            enabled = !adding && entry.text.isNotBlank(),
            shapes = ButtonDefaults.shapes()
        ) { Text(stringResource(R.string.featured_add)) }
    }
}
