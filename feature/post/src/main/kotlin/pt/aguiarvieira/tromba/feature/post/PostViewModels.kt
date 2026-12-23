package pt.aguiarvieira.tromba.feature.post

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.ui.MediaUi
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

internal class ThreadViewModel(private val session: Session, private val id: PostId, timelines: TimelineRepository) :
    ViewModel() {
    private val cache = timelines.posts(session)
    private val mutableState = MutableStateFlow(ThreadState())
    val state: StateFlow<ThreadState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            if (mutableState.value.posts.isEmpty()) cache[id]?.let { show(listOf(it)) }
            try {
                val thread = session.backend.thread(id)
                val posts = thread.ancestors + thread.post + thread.descendants
                posts.forEach(cache::put)
                show(posts)
                mutableState.update { it.copy(loading = false) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(loading = false, error = e.userMessage) }
            }
        }
    }

    private suspend fun show(posts: List<Post>) {
        val converted = withContext(Dispatchers.Default) { posts.distinctBy { it.id }.map { it.toUi() } }
        mutableState.update { it.copy(posts = converted) }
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
