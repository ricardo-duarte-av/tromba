package pt.aguiarvieira.tromba.feature.profile

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Account
import pt.aguiarvieira.tromba.core.data.AccountChange
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.data.NotificationRepository
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.feed.FeedController
import pt.aguiarvieira.tromba.core.model.Profile
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Relationship
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.model.TimelineSource.ProfilePosts.Filter
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.RichText
import pt.aguiarvieira.tromba.core.ui.compactNumber
import pt.aguiarvieira.tromba.core.ui.htmlRichText
import pt.aguiarvieira.tromba.core.ui.plainRichText
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

@Immutable
internal data class ProfileUi(
    val author: AuthorUi,
    val url: String?,
    val headerUrl: String?,
    val note: RichText,
    val fields: List<Field>,
    val posts: String,
    val followers: String,
    val following: String
) {
    @Immutable
    data class Field(val name: RichText, val value: RichText, val verified: Boolean)
}

private fun Profile.toUi(): ProfileUi {
    val emojis = author.emojis
    return ProfileUi(
        author = author.toUi(),
        url = url,
        headerUrl = headerUrl,
        note = htmlRichText(noteHtml, emojis),
        fields = fields.map {
            ProfileUi.Field(plainRichText(it.name, emojis), htmlRichText(it.valueHtml, emojis), it.verified)
        },
        posts = compactNumber(posts),
        followers = compactNumber(followers),
        following = compactNumber(following)
    )
}

/** @property relationship null while unknown, and always for the reader. @property changing a follow is on its way. */
internal data class ProfileState(
    val profile: ProfileUi? = null,
    val error: Int? = null,
    val relationship: Relationship? = null,
    val changing: Boolean = false
)

internal class ProfileViewModel(
    private val session: Session,
    private val id: ProfileId,
    private val timelines: TimelineRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> = mutableState.asStateFlow()

    private val feeds = mutableMapOf<Filter, FeedController>()

    private val interactions = timelines.interactions(session)

    init {
        load()
        viewModelScope.launch {
            timelines.posts(session).changes.collect { change ->
                if (change is AccountChange.OfRelationship && change.person == id) {
                    mutableState.update { it.copy(relationship = change.relationship) }
                }
            }
        }
    }

    fun change(change: RelationshipChange, on: Boolean) {
        if (mutableState.value.changing) return
        mutableState.update { it.copy(changing = true) }
        viewModelScope.launch {
            interactions.change(id, change, on).join()
            mutableState.update { it.copy(changing = false) }
        }
    }

    /** Created when first shown, then kept so that switching back is instant. Main thread only. */
    fun feed(filter: Filter): FeedController = feeds.getOrPut(filter) {
        FeedController(timelines.timeline(session, TimelineSource.ProfilePosts(id, filter)), viewModelScope)
    }

    fun load() {
        mutableState.value = ProfileState()
        viewModelScope.launch {
            try {
                val profile = session.backend.profile(id)
                val converted = withContext(Dispatchers.Default) { profile.toUi() }
                mutableState.update { it.copy(profile = converted) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
        if (id == session.account.profileId) return
        viewModelScope.launch {
            try {
                val relationship = session.backend.relationship(id)
                mutableState.update { it.copy(relationship = relationship) }
            } catch (_: BackendException) {
                // The profile is still worth reading without a follow button.
            }
        }
    }
}

/** @property unread how many notifications wait there. */
@Immutable
internal data class AccountItem(val account: Account, val unread: Int)

@OptIn(ExperimentalCoroutinesApi::class)
internal class AccountsViewModel(
    private val repository: AccountRepository,
    private val notifications: NotificationRepository
) : ViewModel() {
    val accounts: StateFlow<List<AccountItem>> = repository.accounts
        .flatMapLatest { accounts ->
            // Combining nothing would never emit.
            if (accounts.isEmpty()) return@flatMapLatest flowOf(emptyList())
            combine(accounts.map { account -> notifications.unread(account).map { AccountItem(account, it) } }) {
                it.toList()
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun switchTo(account: Account) {
        viewModelScope.launch { repository.switchTo(account) }
    }

    fun signOut(account: Account) {
        viewModelScope.launch { repository.signOut(account) }
    }
}

val profileModule = module {
    viewModel { (session: Session, id: ProfileId) -> ProfileViewModel(session, id, get()) }
    viewModel { AccountsViewModel(get(), get()) }
}
