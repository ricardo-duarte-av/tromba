package pt.aguiarvieira.tromba.feature.explore

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.AccountChange
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.feed.FeedController
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.model.Hashtag
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.SearchKind
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.model.filtersIn
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.CardUi
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

/** @property data null until loaded. Stays when a later load fails. */
@Immutable
internal data class Loaded<out T>(val data: T? = null, @param:StringRes val error: Int? = null)

/** Something loaded in one go. */
internal class Loader<T>(private val scope: CoroutineScope, private val fetch: suspend () -> T) {
    private val mutableState = MutableStateFlow(Loaded<T>())
    val state: StateFlow<Loaded<T>> = mutableState.asStateFlow()
    private var loading: Job? = null

    fun load() {
        if (loading?.isActive == true) return
        mutableState.update { it.copy(error = null) }
        loading = scope.launch {
            try {
                val data = fetch()
                mutableState.value = Loaded(data)
            } catch (e: BackendException) {
                fail(e)
            }
        }
    }

    fun fail(reason: BackendException) = mutableState.update { it.copy(error = reason.userMessage) }
}

@Immutable
internal data class HashtagsUi(val followed: List<Hashtag>, val trending: List<Hashtag>)

/**
 * @property resolved whether other servers were asked too.
 * @property loadingMore what is being added to right now.
 */
@Immutable
internal data class SearchUi(
    val people: List<AuthorUi>,
    val hashtags: List<Hashtag>,
    val posts: List<PostUi>,
    val resolved: Boolean,
    val morePeople: Boolean,
    val morePosts: Boolean,
    val loadingMore: SearchKind? = null
) {
    val isEmpty get() = people.isEmpty() && hashtags.isEmpty() && posts.isEmpty()
}

internal class ExploreViewModel(private val session: Session, timelines: TimelineRepository) : ViewModel() {
    private val cache = timelines.posts(session)

    /** Not loaded before the reader looks at it. */
    val posts by lazy { FeedController(timelines.timeline(session, TimelineSource.Trending), viewModelScope) }

    val hashtags = Loader(viewModelScope) {
        coroutineScope {
            val followed = async { session.backend.followedHashtags() }
            HashtagsUi(trending = session.backend.trendingHashtags(), followed = followed.await())
        }
    }

    val people: Loader<List<AuthorUi>> = Loader(viewModelScope) {
        session.backend.suggestedPeople().filter { it.id != session.account.profileId }.map { it.toUi() }
    }

    val news: Loader<List<CardUi>> = Loader(viewModelScope) { session.backend.trendingLinks().map { it.toUi() } }

    val lists = Loader(viewModelScope) { session.backend.lists() }

    fun createList(title: String, exclusive: Boolean) {
        viewModelScope.launch {
            try {
                session.backend.saveList(id = null, title, exclusive)
                lists.load()
            } catch (e: BackendException) {
                lists.fail(e)
            }
        }
    }

    private val mutableResults = MutableStateFlow(Loaded<SearchUi>())
    val results: StateFlow<Loaded<SearchUi>> = mutableResults.asStateFlow()

    private var searching: Job? = null
    private var query = ""
    private var resolved = false
    private var found = emptyList<Post>()

    /** Counts deleted and repeated posts too, unlike [found]. */
    private var skipPosts = 0

    init {
        viewModelScope.launch {
            cache.changes.collect { change ->
                val before = found
                found = when (change) {
                    is AccountChange.OfPost -> found.map { if (it.id == change.id) change.transform(it) else it }
                    is AccountChange.Deleted -> found.filterNot { it.id == change.id }
                    else -> found
                }
                if (found != before) {
                    val rows = rows(found)
                    mutableResults.update { it.copy(data = it.data?.copy(posts = rows)) }
                }
            }
        }
    }

    /**
     * @param resolve also asks other servers, which is slow, and looks up pasted links. Without it, this waits for a
     * pause in the typing first.
     */
    fun search(text: String, resolve: Boolean = false) {
        if (text == query && (resolved || !resolve)) return
        query = text
        resolved = resolve
        searching?.cancel()
        if (text.isEmpty()) {
            found = emptyList()
            mutableResults.value = Loaded()
            return
        }
        searching = viewModelScope.launch {
            if (!resolve) delay(TYPING_PAUSE)
            mutableResults.update { it.copy(error = null) }
            try {
                val results = session.backend.search(text, resolve)
                results.posts.forEach(cache::put)
                found = results.posts
                skipPosts = found.size
                val people = withContext(Dispatchers.Default) { results.people.map { it.toUi() } }
                mutableResults.value = Loaded(
                    SearchUi(people, results.hashtags, rows(found), resolve, results.morePeople, results.morePosts)
                )
            } catch (e: BackendException) {
                mutableResults.value = Loaded(error = e.userMessage)
            }
        }
    }

    /** Adds to the results. The button comes back when it fails, to try again. */
    fun searchMore(kind: SearchKind) {
        val shown = mutableResults.value.data ?: return
        if (searching?.isActive == true) return
        mutableResults.value = Loaded(shown.copy(loadingMore = kind))
        searching = viewModelScope.launch {
            try {
                val skip = if (kind == SearchKind.People) shown.people.size else skipPosts
                val more = session.backend.searchMore(query, kind, skip)
                more.posts.forEach(cache::put)
                skipPosts += more.posts.size
                found = (found + more.posts).distinctBy { it.id }
                val people = withContext(Dispatchers.Default) { more.people.map { it.toUi() } }
                val posts = rows(found)
                updateResults {
                    it.copy(
                        people = (it.people + people).distinctBy(AuthorUi::id),
                        posts = posts,
                        morePeople = if (kind == SearchKind.People) more.morePeople else it.morePeople,
                        morePosts = if (kind == SearchKind.Posts) more.morePosts else it.morePosts
                    )
                }
            } catch (_: BackendException) {
                // The button is back.
            } finally {
                updateResults { it.copy(loadingMore = null) }
            }
        }
    }

    private fun updateResults(change: (SearchUi) -> SearchUi) =
        mutableResults.update { it.copy(data = it.data?.let(change)) }

    fun retrySearch() {
        val text = query
        query = ""
        search(text, resolve = true)
    }

    private suspend fun rows(posts: List<Post>): List<PostUi> = withContext(Dispatchers.Default) {
        fun filtersOn(post: Post) = post.filtersIn(FilterContext.Public, session.account.profileId)
        posts.filterNot { post -> filtersOn(post).any { it.action == FilterAction.Hide } }
            .map { it.toUi(filtersOn = ::filtersOn) }
    }

    private companion object {
        val TYPING_PAUSE = 400.milliseconds
    }
}

internal class HashtagViewModel(private val session: Session, private val name: String, timelines: TimelineRepository) :
    ViewModel() {
    val feed = FeedController(timelines.timeline(session, TimelineSource.Tagged(name)), viewModelScope)

    /** Null while unknown. */
    private val mutableFollowing = MutableStateFlow<Boolean?>(null)
    val following: StateFlow<Boolean?> = mutableFollowing.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                mutableFollowing.value = session.backend.hashtag(name).following
            } catch (_: BackendException) {
                // The posts say what is wrong. Without an answer there is just no button.
            }
        }
    }

    /** Shows at once, and is undone if the server refuses. */
    fun follow(on: Boolean) {
        mutableFollowing.value = on
        viewModelScope.launch {
            try {
                session.backend.followHashtag(name, on)
            } catch (_: BackendException) {
                mutableFollowing.value = !on
            }
        }
    }
}

val exploreModule = module {
    viewModel { (session: Session) -> ExploreViewModel(session, get()) }
    viewModel { (session: Session, id: String) -> ListViewModel(session, id, get()) }
    viewModel { (session: Session, person: ProfileId) -> MembershipViewModel(session, person) }
    viewModel { (session: Session, name: String) -> HashtagViewModel(session, name, get()) }
}
