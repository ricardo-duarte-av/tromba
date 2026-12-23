package pt.aguiarvieira.tromba.feature.moderation

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.model.Filter
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.ui.userMessage

/** @property filters null until loaded. */
internal data class FiltersState(val filters: List<Filter>? = null, val error: Int? = null)

internal class FiltersViewModel(private val backend: FediverseBackend) : ViewModel() {
    private val mutableState = MutableStateFlow(FiltersState())
    val state: StateFlow<FiltersState> = mutableState.asStateFlow()

    /** Called whenever the list appears, also after changing a filter. Shows the old list meanwhile. */
    fun load() {
        viewModelScope.launch {
            try {
                val filters = backend.filters()
                mutableState.value = FiltersState(filters)
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
    }
}

/** What the filter form holds. */
@Stable
internal class FilterForm(private val filter: Filter?) {
    @Stable
    class Keyword(text: String = "", wholeWord: Boolean = true, val id: String? = null) {
        val text = TextFieldState(text)
        var wholeWord by mutableStateOf(wholeWord)
    }

    val title = TextFieldState(filter?.title.orEmpty())
    val keywords = (filter?.keywords?.map { Keyword(it.text, it.wholeWord, it.id) } ?: listOf(Keyword()))
        .toMutableStateList()
    var contexts by mutableStateOf(filter?.contexts ?: FilterContext.entries.toSet())
    var action by mutableStateOf(filter?.action ?: FilterAction.Warn)
    var expiresAt by mutableStateOf(filter?.expiresAt)

    val isNew: Boolean get() = filter == null

    /** @return null while it cannot be saved. */
    fun toFilter(): Filter? {
        val words = keywords.map { Filter.Keyword(it.text.text.toString().trim(), it.wholeWord, it.id) }
            .filter { it.text.isNotEmpty() }
        val name = title.text.toString().trim()
        // A filter can also hold single posts, added on the web. That one may do without words.
        val matchesNothing = words.isEmpty() && (filter == null || filter.keywords.isNotEmpty())
        return if (name.isEmpty() || contexts.isEmpty() || matchesNothing) {
            null
        } else {
            Filter(name, words, contexts, action, expiresAt, filter?.id)
        }
    }
}

/** @property form null until loaded. @property busy saving or deleting. */
internal data class FilterState(
    val form: FilterForm? = null,
    val error: Int? = null,
    val busy: Boolean = false,
    val done: Boolean = false
)

internal class FilterRequest(val session: Session, val id: String?)

/** @param id null to add a filter. */
internal class FilterViewModel(private val backend: FediverseBackend, private val id: String?) : ViewModel() {
    private var original: Filter? = null
    private val mutableState = MutableStateFlow(FilterState(form = if (id == null) FilterForm(null) else null))
    val state: StateFlow<FilterState> = mutableState.asStateFlow()

    init {
        if (id != null) load()
    }

    fun load() {
        mutableState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                val filter = backend.filters().find { it.id == id } ?: throw BackendException.NotFound()
                original = filter
                mutableState.update { it.copy(form = FilterForm(filter)) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
    }

    fun save() {
        val filter = mutableState.value.form?.toFilter() ?: return
        run { backend.saveFilter(filter, original) }
    }

    fun delete() {
        if (id != null) run { backend.deleteFilter(id) }
    }

    private fun run(call: suspend () -> Unit) {
        if (mutableState.value.busy) return
        mutableState.update { it.copy(busy = true, error = null) }
        viewModelScope.launch {
            try {
                call()
                mutableState.update { it.copy(busy = false, done = true) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(busy = false, error = e.userMessage) }
            }
        }
    }
}
