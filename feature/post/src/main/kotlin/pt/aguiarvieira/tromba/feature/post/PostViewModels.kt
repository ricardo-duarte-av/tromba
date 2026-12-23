package pt.aguiarvieira.tromba.feature.post

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.AccountChange
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.model.FilterMatch
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.filtersIn
import pt.aguiarvieira.tromba.core.ui.MediaUi
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

internal class ThreadViewModel(private val session: Session, private val id: PostId, timelines: TimelineRepository) :
    ViewModel() {
    private val cache = timelines.posts(session)
    private val posts = MutableStateFlow(listOfNotNull(cache[id]))
    private val mutableState = MutableStateFlow(ThreadState())
    val state: StateFlow<ThreadState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            var converted = emptyMap<Post, PostUi>()
            posts.map { posts ->
                // After a favourite only one post differs, so the others are reused.
                posts.filterNot { post -> filtersOn(post).any { it.action == FilterAction.Hide } }
                    .associateWith { converted[it] ?: it.toUi(filtersOn = ::filtersOn) }
                    .also { converted = it }
                    .values.toList()
            }.flowOn(Dispatchers.Default).collect { rows -> mutableState.update { it.copy(posts = rows) } }
        }
        viewModelScope.launch { cache.changes.collect(::follow) }
        load()
    }

    fun load() {
        mutableState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val thread = session.backend.thread(id)
                val loaded = (thread.ancestors + thread.post + thread.descendants).distinctBy { it.id }
                loaded.forEach(cache::put)
                posts.value = loaded
                mutableState.update { it.copy(loading = false) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(loading = false, error = e.userMessage) }
            }
        }
    }

    /** The reader chose to open the post this screen is about, so it always shows. */
    private fun filtersOn(post: Post): List<FilterMatch> =
        if (post.id == id) emptyList() else post.filtersIn(FilterContext.Thread, session.account.profileId)

    private fun follow(change: AccountChange) {
        if (change is AccountChange.Deleted && change.id == id) mutableState.update { it.copy(gone = true) }
        posts.update { it.after(change) }
    }

    private fun List<Post>.after(change: AccountChange): List<Post> = let { posts ->
        when (change) {
            is AccountChange.Published -> {
                val parent = change.post.replyToId
                val last = posts.indexOfLast { parent != null && (it.id == parent || it.replyToId == parent) }
                if (last < 0) posts else posts.take(last + 1) + change.post + posts.drop(last + 1)
            }

            is AccountChange.Deleted -> posts.filterNot { it.id == change.id }

            is AccountChange.OfPost -> posts.map { if (it.id == change.id) change.transform(it) else it }

            // The post this screen is about stays, or there would be nothing left to look at.
            is AccountChange.OfRelationship -> posts.filterNot {
                change.relationship.hidden && it.author.id == change.person && it.id != id
            }
        }
    }
}

internal data class MediaState(val media: List<MediaUi>? = null, val error: Int? = null)

internal class MediaViewModel(private val session: Session, private val id: PostId, timelines: TimelineRepository) :
    ViewModel() {
    private val cache = timelines.posts(session)

    // Converted at once when cached: a picture can only fly in if it is there in the first frame.
    private val mutableState = MutableStateFlow(MediaState(media = cache[id]?.toUi()?.media))
    val state: StateFlow<MediaState> = mutableState.asStateFlow()

    init {
        if (state.value.media == null) load()
    }

    fun load() {
        mutableState.value = MediaState()
        viewModelScope.launch {
            mutableState.value = try {
                val post = session.backend.thread(id).post.also(cache::put)
                MediaState(media = withContext(Dispatchers.Default) { post.toUi().media })
            } catch (e: BackendException) {
                MediaState(error = e.userMessage)
            }
        }
    }
}

val postModule = module {
    viewModel { (session: Session, id: PostId) -> ThreadViewModel(session, id, get()) }
    viewModel { (session: Session, id: PostId) -> MediaViewModel(session, id, get()) }
}
