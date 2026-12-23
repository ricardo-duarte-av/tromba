package pt.aguiarvieira.tromba.core.data

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import pt.aguiarvieira.tromba.core.model.Visibility
import pt.aguiarvieira.tromba.core.model.WritingTask

/** Everything the reader entered for a post that is not out yet. @property contentWarning null when switched off. */
@Serializable
data class Draft(
    val task: WritingTask,
    val text: String,
    val visibility: Visibility,
    val contentWarning: String? = null,
    val sensitive: Boolean = false,
    val poll: Poll? = null,
    val media: List<Media> = emptyList()
) {
    @Serializable
    data class Poll(val options: List<String>, val multiple: Boolean, val duration: Duration)

    /**
     * @property uri a file on this device, or the preview of something the server already has.
     * @property attachedId what the server calls it when it already belongs to the post being edited.
     */
    @Serializable
    data class Media(val uri: String, val description: String, val attachedId: String? = null)
}

data class SavedDraft(val id: String, val draft: Draft, val savedAt: Instant)

/** Unfinished posts, kept on the device. Changes happen in the order they were asked for and outlive the screen. */
class DraftRepository internal constructor(private val dao: DraftDao, private val scope: CoroutineScope) {
    private val order = Mutex()

    /** Newest first. */
    fun all(session: Session): Flow<List<SavedDraft>> = dao.all(session.account.key).map { rows ->
        rows.mapNotNull { row ->
            decode(row.content)?.let { SavedDraft(row.id, it, Instant.fromEpochMilliseconds(row.savedAt)) }
        }
    }

    suspend fun find(id: String): Draft? = order.withLock { dao.content(id) }?.let(::decode)

    fun save(session: Session, id: String, draft: Draft): Job = enqueue {
        dao.save(id, session.account.key, json.encodeToString(draft), Clock.System.now().toEpochMilliseconds())
    }

    fun delete(id: String): Job = enqueue { dao.delete(id) }

    /** The files that drafts of any account still need. */
    suspend fun mediaInUse(): Set<String> = order.withLock { dao.contents() }
        .mapNotNull(::decode)
        .flatMapTo(mutableSetOf()) { draft -> draft.media.map { it.uri } }

    private fun enqueue(change: suspend () -> Unit): Job =
        scope.launch(start = CoroutineStart.UNDISPATCHED) { order.withLock { change() } }

    private fun decode(content: String): Draft? = try {
        json.decodeFromString(content)
    } catch (_: SerializationException) {
        // Written by a newer version of the app.
        null
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
