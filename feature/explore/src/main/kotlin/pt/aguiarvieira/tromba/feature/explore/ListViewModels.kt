package pt.aguiarvieira.tromba.feature.explore

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.feed.FeedController
import pt.aguiarvieira.tromba.core.model.PersonList
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

/** @property list null until loaded. @property error of the last change. */
@Immutable
internal data class ListUiState(
    val list: PersonList? = null,
    val deleted: Boolean = false,
    @param:StringRes val error: Int? = null
)

internal class ListViewModel(private val session: Session, private val id: String, timelines: TimelineRepository) :
    ViewModel() {
    val feed = FeedController(timelines.timeline(session, TimelineSource.Listed(id)), viewModelScope)

    val members: Loader<List<AuthorUi>> = Loader(viewModelScope) { session.backend.listMembers(id).map { it.toUi() } }

    private val mutableState = MutableStateFlow(ListUiState())
    val state: StateFlow<ListUiState> = mutableState.asStateFlow()

    init {
        attempt {
            val list = session.backend.lists().find { it.id == id }
            mutableState.update { it.copy(list = list) }
        }
    }

    fun save(title: String, exclusive: Boolean) = attempt {
        val list = session.backend.saveList(id, title, exclusive)
        mutableState.update { it.copy(list = list) }
    }

    fun delete() = attempt {
        session.backend.deleteList(id)
        mutableState.update { it.copy(deleted = true) }
    }

    fun remove(person: ProfileId) = attempt {
        session.backend.setListed(id, person, on = false)
        members.load()
        feed.refresh()
    }

    private fun attempt(block: suspend () -> Unit) {
        mutableState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                block()
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
    }
}

/** @property on whether the person is in it. */
@Immutable
internal data class MembershipUi(val list: PersonList, val on: Boolean)

/** Which of the reader's lists someone is in. */
internal class MembershipViewModel(private val session: Session, private val person: ProfileId) : ViewModel() {
    private val mutableState = MutableStateFlow(Loaded<List<MembershipUi>>())
    val state: StateFlow<Loaded<List<MembershipUi>>> = mutableState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            mutableState.value = try {
                coroutineScope {
                    val all = async { session.backend.lists() }
                    val having = session.backend.listsWith(person).mapTo(mutableSetOf()) { it.id }
                    Loaded(all.await().map { MembershipUi(it, on = it.id in having) })
                }
            } catch (e: BackendException) {
                Loaded(error = e.userMessage)
            }
        }
    }

    /** Shows at once, and is undone if the server refuses. */
    fun set(list: PersonList, on: Boolean) {
        show(list, on, error = null)
        viewModelScope.launch {
            try {
                session.backend.setListed(list.id, person, on)
            } catch (e: BackendException) {
                show(list, !on, e.userMessage)
            }
        }
    }

    private fun show(list: PersonList, on: Boolean, error: Int?) = mutableState.update { state ->
        Loaded(state.data?.map { if (it.list.id == list.id) it.copy(on = on) else it }, error)
    }
}
