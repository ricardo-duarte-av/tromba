package pt.aguiarvieira.tromba.feature.composer

import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Immutable
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Draft
import pt.aguiarvieira.tromba.core.data.DraftRepository
import pt.aguiarvieira.tromba.core.data.SavedDraft
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.model.NewPoll
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.Poll
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.Quote
import pt.aguiarvieira.tromba.core.model.UploadedMedia
import pt.aguiarvieira.tromba.core.model.WritingTask
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

/**
 * @property id set once the server has the file.
 * @property attached whether it already belongs to the post being edited.
 */
@Immutable
internal data class AttachedMedia(
    val uri: Uri,
    val description: TextFieldState = TextFieldState(),
    val id: String? = null,
    val attached: Boolean = false,
    val failed: Boolean = false
)

/**
 * @property editor null until everything it starts with is known.
 * @property target the post being answered or quoted.
 */
internal data class ComposerState(
    val error: Int? = null,
    val task: WritingTask = WritingTask.New,
    val target: PostUi? = null,
    val editor: EditorState? = null,
    val media: List<AttachedMedia> = emptyList(),
    val sending: Boolean = false,
    val sent: Boolean = false
)

/** @param requested what to write, unless a draft called [draftId] says otherwise. */
internal class ComposerViewModel(
    private val session: Session,
    private val requested: WritingTask,
    private val draftId: String,
    timelines: TimelineRepository,
    private val drafts: DraftRepository,
    private val reader: MediaReader
) : ViewModel() {
    private val cache = timelines.posts(session)
    private val interactions = timelines.interactions(session)
    private val mutableState = MutableStateFlow(ComposerState())
    val state: StateFlow<ComposerState> = mutableState.asStateFlow()

    val otherDrafts: Flow<List<SavedDraft>> = drafts.all(session).map { all -> all.filterNot { it.id == draftId } }

    private val uploads = mutableMapOf<Uri, Job>()

    /** What the editor holds before anything is written, and what it held when it opened. */
    private var blank: Draft? = null
    private var opened: Draft? = null
    private var saved: Draft? = null

    /** Nothing may be saved any more: the post is out, or the reader decided what to do with the draft. */
    private var settled = false

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                val draft = drafts.find(draftId)
                open(draft?.task ?: requested, draft)
                // Files that no draft needs any more. Reading a file again after a restart takes a lasting permission.
                reader.releaseAllBut(drafts.mediaInUse() + mutableState.value.media.map { it.uri.toString() })
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
    }

    private suspend fun open(task: WritingTask, draft: Draft?) {
        val start = start(task)
        val shown = start.target?.let { withContext(Dispatchers.Default) { it.toUi() } }
        val content = draft ?: start.blank
        blank = start.blank
        opened = content
        saved = draft
        val media = content.media.map {
            AttachedMedia(
                it.uri.toUri(),
                TextFieldState(it.description),
                it.attachedId,
                attached =
                    it.attachedId != null
            )
        }
        mutableState.update {
            it.copy(task = task, target = shown, editor = EditorState(content, start.poll), media = media)
        }
        media.filterNot { it.attached }.forEach { upload(it.uri) }
    }

    private suspend fun start(task: WritingTask): Start {
        val rules = session.account.capabilities.posting
        return when (task) {
            WritingTask.New -> Start(Draft(task, text = "", visibility = rules.defaultVisibility))

            is WritingTask.Reply -> {
                val target = post(task.to)
                Start(replyDraft(task, target, session.account.handle, rules), target)
            }

            is WritingTask.Quote -> {
                val target = post(task.post)
                Start(quoteDraft(task, target, rules), target)
            }

            is WritingTask.Edit -> {
                val source = session.backend.source(task.post)
                // Not from the cache: sending back outdated media would undo a change made elsewhere.
                val original = session.backend.thread(task.post).post
                Start(
                    editDraft(task, original, source),
                    target = (original.quote as? Quote.Shown)?.post,
                    poll = original.poll?.let(::KeptPoll)
                )
            }
        }
    }

    private class Start(val blank: Draft, val target: Post? = null, val poll: KeptPoll? = null)

    private suspend fun post(id: PostId): Post = cache[id] ?: session.backend.thread(id).post

    private fun content(): Draft? = mutableState.value.run { editor?.toDraft(task, media) }

    /** Whether there is something to lose. Reads state, so that a composition calling this follows every change. */
    fun isChanged(state: ComposerState): Boolean = state.editor?.toDraft(state.task, state.media) != opened

    /** Whether the reader has entered anything at all, now or before. */
    fun isBlank(state: ComposerState): Boolean = state.editor?.toDraft(state.task, state.media) == blank

    /** Called whenever the screen goes away, because Android may end the app any time after that. */
    fun saveDraft() {
        if (settled || mutableState.value.sending) return
        val content = content() ?: return
        if (content == saved) return
        if (content == blank) drafts.delete(draftId) else drafts.save(session, draftId, content)
        saved = content
    }

    override fun onCleared() = saveDraft()

    fun discard() {
        settled = true
        drafts.delete(draftId)
    }

    /**
     * Leaves what was written to another account of the reader's. A screen for that account finds it under the same
     * draft, and uploads the media anew. This one is of no more use then.
     *
     * @return whether that was possible.
     */
    fun handOver(to: Session): Boolean {
        val state = mutableState.value
        if (settled || state.sending || state.task != WritingTask.New) return false
        val content = content() ?: return false
        settled = true
        uploads.values.forEach { it.cancel() }
        // Changes to drafts happen in order, so the other screen cannot look too early.
        if (content == blank) {
            drafts.delete(draftId)
        } else {
            // Unless the reader chose one here, who can see posts is up to the settings of each account.
            val visibility = content.visibility.takeIf { it != blank?.visibility }
                ?: to.account.capabilities.posting.defaultVisibility
            drafts.save(to, draftId, content.copy(visibility = visibility))
        }
        return true
    }

    fun deleteDraft(id: String) {
        drafts.delete(id)
    }

    fun attach(uris: List<Uri>) {
        val attached = mutableState.value.media
        val room = session.account.capabilities.posting.maxMedia - attached.size
        val added = uris.distinct().filter { uri -> attached.none { it.uri == uri } }.take(room.coerceAtLeast(0))
        added.forEach(reader::keepAccess)
        mutableState.update { state -> state.copy(media = state.media + added.map { AttachedMedia(it) }) }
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

    fun send() {
        val state = mutableState.value
        val editor = state.editor ?: return
        if (state.sending) return
        val media = state.media.map { UploadedMedia(it.id ?: return, it.description.text.toString().trim()) }
        // Kept until the server has the post, even if this screen is closed or the app ends meanwhile.
        saveDraft()
        mutableState.update { it.copy(sending = true) }
        val task = state.task
        val post = NewPost(
            text = editor.text.text.toString().trim(),
            contentWarning = editor.warningText.trim(),
            visibility = editor.visibility,
            replyTo = (task as? WritingTask.Reply)?.to,
            quote = (task as? WritingTask.Quote)?.post,
            media = media,
            sensitive = editor.sensitive && media.isNotEmpty(),
            poll = editor.keptPoll?.toPoll() ?: editor.poll?.toPoll()
        )
        viewModelScope.launch {
            val sent = if (task is WritingTask.Edit) {
                interactions.edit(task.post, post, draftId)
            } else {
                interactions.publish(post, draftId)
            }
            settled = sent
            mutableState.update { it.copy(sending = false, sent = sent) }
        }
    }
}

/** The poll of a post being edited. Any change to it would throw away the votes, so it goes back as it is. */
internal class KeptPoll(private val poll: Poll) {
    /** Never leaves the poll out, because that would delete it. One without a usable end is refused by the server. */
    fun toPoll() = NewPoll(
        options = poll.options.map { it.title },
        multiple = poll.multiple,
        duration = (poll.expiresAt ?: Instant.DISTANT_FUTURE) - Clock.System.now(),
        // Only a poll that hides its results leaves them out for its own author.
        hideTotals = poll.options.any { it.votes == null }
    )
}

val composerModule = module {
    viewModel { parameters ->
        val request = parameters.get<ComposerRequest>()
        ComposerViewModel(request.session, request.task, request.draft, get(), get(), MediaReader(androidContext()))
    }
}

internal class ComposerRequest(val session: Session, val task: WritingTask, val draft: String)
