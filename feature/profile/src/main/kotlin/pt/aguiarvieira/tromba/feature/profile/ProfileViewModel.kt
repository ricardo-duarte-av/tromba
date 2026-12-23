package pt.aguiarvieira.tromba.feature.profile

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Account
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.feed.FeedController
import pt.aguiarvieira.tromba.core.model.Profile
import pt.aguiarvieira.tromba.core.model.ProfileId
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

internal data class ProfileState(val profile: ProfileUi? = null, val error: Int? = null)

internal class ProfileViewModel(
    private val session: Session,
    private val id: ProfileId,
    private val timelines: TimelineRepository
) : ViewModel() {
    private val mutableState = MutableStateFlow(ProfileState())
    val state: StateFlow<ProfileState> = mutableState.asStateFlow()

    private val feeds = mutableMapOf<Filter, FeedController>()

    init {
        load()
    }

    /** Created when first shown, then kept so that switching back is instant. Main thread only. */
    fun feed(filter: Filter): FeedController = feeds.getOrPut(filter) {
        FeedController(timelines.timeline(session, TimelineSource.ProfilePosts(id, filter)), viewModelScope)
    }

    fun load() {
        mutableState.value = ProfileState()
        viewModelScope.launch {
            mutableState.value = try {
                val profile = session.backend.profile(id)
                ProfileState(withContext(Dispatchers.Default) { profile.toUi() })
            } catch (e: BackendException) {
                ProfileState(error = e.userMessage)
            }
        }
    }
}

internal class AccountsViewModel(private val repository: AccountRepository) : ViewModel() {
    val accounts: Flow<List<Account>> = repository.accounts

    fun switchTo(account: Account) {
        viewModelScope.launch { repository.switchTo(account) }
    }

    fun signOut(account: Account) {
        viewModelScope.launch { repository.signOut(account) }
    }
}

val profileModule = module {
    viewModel { (session: Session, id: ProfileId) -> ProfileViewModel(session, id, get()) }
    viewModel { AccountsViewModel(get()) }
}
