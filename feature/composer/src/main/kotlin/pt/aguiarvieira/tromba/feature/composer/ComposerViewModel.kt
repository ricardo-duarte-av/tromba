package pt.aguiarvieira.tromba.feature.composer

import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.UploadedMedia
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

/** @property id set once the server has the file. */
@Immutable
internal data class AttachedMedia(
    val uri: Uri,
    val description: TextFieldState,
    val id: String? = null,
    val failed: Boolean = false
)

/** @property original the post being answered, for its mentions and visibility. */
@Immutable
internal data class ReplyTarget(val original: Post, val shown: PostUi)

internal data class ComposerState(
    val loading: Boolean = false,
    val error: Int? = null,
    val target: ReplyTarget? = null,
    val media: List<AttachedMedia> = emptyList(),
    val sending: Boolean = false,
    val sent: Boolean = false
)

internal class ComposerViewModel(
    private val session: Session,
    private val replyTo: PostId?,
    timelines: TimelineRepository,
    private val reader: MediaReader
) : ViewModel() {
    private val cache = timelines.posts(session)
    private val interactions = timelines.interactions(session)
    private val mutableState = MutableStateFlow(ComposerState(loading = replyTo != null))
    val state: StateFlow<ComposerState> = mutableState.asStateFlow()

    /** Lets the server recognise a repeated attempt after a lost answer, instead of posting twice. */
    private val attemptKey = UUID.randomUUID().toString()
    private val uploads = mutableMapOf<Uri, Job>()

    init {
        loadTarget()
    }

    fun loadTarget() {
        if (replyTo == null) return
        mutableState.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                val post = cache[replyTo] ?: session.backend.thread(replyTo).post
                val target = ReplyTarget(post, withContext(Dispatchers.Default) { post.toUi() })
                mutableState.update { it.copy(loading = false, target = target) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(loading = false, error = e.userMessage) }
            }
        }
    }

    fun attach(uris: List<Uri>) {
        val attached = mutableState.value.media
        val room = session.account.capabilities.posting.maxMedia - attached.size
        val added = uris.distinct().filter { uri -> attached.none { it.uri == uri } }.take(room.coerceAtLeast(0))
        mutableState.update { state ->
            state.copy(media = state.media + added.map { AttachedMedia(it, TextFieldState()) })
        }
        added.forEach(::upload)
    }

    fun upload(uri: Uri) {
        change(uri) { it.copy(failed = false) }
        uploads[uri] = viewModelScope.launch {
            try {
                val file = reader.read(uri)
                val id = try {
                    session.backend.upload(file)
                } finally {
                    file.onDone()
                }
                change(uri) { it.copy(id = id) }
            } catch (_: BackendException) {
                change(uri) { it.copy(failed = true) }
            } catch (_: IOException) {
                change(uri) { it.copy(failed = true) }
            }
        }
    }

    fun remove(uri: Uri) {
        uploads.remove(uri)?.cancel()
        mutableState.update { state -> state.copy(media = state.media.filterNot { it.uri == uri }) }
    }

    private fun change(uri: Uri, transform: (AttachedMedia) -> AttachedMedia) = mutableState.update { state ->
        state.copy(media = state.media.map { if (it.uri == uri) transform(it) else it })
    }

    /** Adds the reply target and the media to [post]. */
    fun send(post: NewPost) {
        if (mutableState.value.sending) return
        val media = mutableState.value.media.map {
            UploadedMedia(it.id ?: return, it.description.text.toString().trim())
        }
        mutableState.update { it.copy(sending = true) }
        viewModelScope.launch {
            val sent = interactions.publish(post.copy(replyTo = replyTo, media = media), attemptKey)
            mutableState.update { it.copy(sending = false, sent = sent) }
        }
    }
}

val composerModule = module {
    viewModel { parameters ->
        val request = parameters.get<ComposerRequest>()
        ComposerViewModel(request.session, request.replyTo, get(), MediaReader(androidContext()))
    }
}

internal class ComposerRequest(val session: Session, val replyTo: PostId?)
