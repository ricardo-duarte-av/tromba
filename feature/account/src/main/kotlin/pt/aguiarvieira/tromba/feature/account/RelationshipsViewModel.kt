package pt.aguiarvieira.tromba.feature.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.RelationshipGroup
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.PagedList
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

/** The tabs of the relationships screen: the groups of people, and the domains the reader blocks. */
enum class RelationshipTab(val group: RelationshipGroup?) {
    Following(RelationshipGroup.Following),
    Followers(RelationshipGroup.Followers),
    Requests(RelationshipGroup.Requests),
    Muted(RelationshipGroup.Muted),
    Blocked(RelationshipGroup.Blocked),
    Domains(null)
}

/** What can be done to someone in a tab. */
internal enum class PersonAction { Unfollow, Remove, Accept, Reject, Unmute, Unblock }

internal class RelationshipsViewModel(session: Session, timelines: TimelineRepository) : ViewModel() {
    private val management = requireNotNull(session.backend.accountManagement)
    private val interactions = timelines.interactions(session)
    private val people = RelationshipTab.entries.mapNotNull { tab ->
        val group = tab.group ?: return@mapNotNull null
        tab to PagedList(viewModelScope) { cursor ->
            val page = management.people(group, cursor)
            // Names with emoji are parsed away from the main thread.
            withContext(Dispatchers.Default) { Page(page.items.map { it.toUi() }, page.next) }
        }
    }.toMap()
    val domains = PagedList(viewModelScope) { management.blockedDomains(it) }
    private val mutableFailure = MutableStateFlow<Int?>(null)

    /** Why the latest change did not happen, until shown. */
    val failure: StateFlow<Int?> = mutableFailure.asStateFlow()

    fun people(tab: RelationshipTab): PagedList<AuthorUi> = requireNotNull(people[tab])

    fun act(tab: RelationshipTab, person: AuthorUi, action: PersonAction) {
        val list = people(tab)
        val index = list.state.value.items?.indexOf(person) ?: return
        list.change { it - person }
        val putBack = { list.change { items -> items.toMutableList().apply { add(index.coerceAtMost(size), person) } } }
        when (action) {
            PersonAction.Unfollow -> interactions.change(person.id, RelationshipChange.Follow, false)

            PersonAction.Unmute -> interactions.change(person.id, RelationshipChange.Mute, false)

            PersonAction.Unblock -> interactions.change(person.id, RelationshipChange.Block, false)

            PersonAction.Accept, PersonAction.Reject -> viewModelScope.launch {
                if (!interactions.answerFollowRequest(person.id, action == PersonAction.Accept)) putBack()
                // Someone accepted now follows the reader.
                if (action == PersonAction.Accept) people(RelationshipTab.Followers).refresh()
            }

            PersonAction.Remove -> attempt(putBack) { management.removeFollower(person.id) }
        }
    }

    fun unblock(domain: String) {
        val index = domains.state.value.items?.indexOf(domain) ?: return
        domains.change { it - domain }
        attempt({ domains.change { it.toMutableList().apply { add(index.coerceAtMost(size), domain) } } }) {
            management.unblockDomain(domain)
        }
    }

    private fun attempt(undo: () -> Unit, call: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                call()
            } catch (e: BackendException) {
                undo()
                mutableFailure.value = e.userMessage
            }
        }
    }

    fun onFailureShown() {
        mutableFailure.value = null
    }
}
