package pt.aguiarvieira.tromba.core.data

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Relationship
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.Report
import pt.aguiarvieira.tromba.core.model.withMark
import pt.aguiarvieira.tromba.core.model.withVote

/** Something worth telling the reader, wherever they are by then. */
sealed interface InteractionEvent {
    data class Failed(val reason: BackendException) : InteractionEvent

    data class Changed(val change: RelationshipChange, val on: Boolean) : InteractionEvent

    data object Reported : InteractionEvent

    data object Published : InteractionEvent

    data object Edited : InteractionEvent

    data object Deleted : InteractionEvent
}

/**
 * What one account does to posts and people.
 *
 * Changes show at once on every screen and are taken back if the server refuses. They outlive the screen they started
 * on, so leaving it cancels nothing.
 *
 * @param forgetDraft called with the draft of a post that is out.
 */
class Interactions internal constructor(
    internal val backend: FediverseBackend,
    private val posts: PostCache,
    private val scope: CoroutineScope,
    private val forgetDraft: (String) -> Unit = {}
) {
    private val queues = ConcurrentHashMap<Any, Mutex>()
    private val newest = ConcurrentHashMap<Any, Any>()
    private val mutableEvents = Channel<InteractionEvent>(Channel.BUFFERED)

    /** For a single collector: each event is delivered once. */
    val events: Flow<InteractionEvent> = mutableEvents.receiveAsFlow()

    fun mark(id: PostId, mark: PostMark, on: Boolean): Job {
        val key = id to mark
        val attempt = Any()
        newest[key] = attempt
        posts.change(id) { it.withMark(mark, on) }
        return enqueue(
            key,
            // A later tap has already decided what to show.
            undo = { if (newest[key] === attempt) posts.change(id) { it.withMark(mark, !on) } }
        ) { backend.mark(id, mark, on) }
    }

    fun vote(post: PostId, pollId: String, choices: List<Int>): Job {
        val before = posts[post]?.poll
        posts.change(post) { it.copy(poll = it.poll?.withVote(choices)) }
        return enqueue(pollId, undo = { posts.change(post) { it.copy(poll = before ?: it.poll) } }) {
            val counted = backend.vote(pollId, choices)
            posts.change(post) { it.copy(poll = counted) }
        }
    }

    fun change(person: ProfileId, change: RelationshipChange, on: Boolean): Job = enqueue(person) {
        val relationship = backend.change(person, change, on)
        posts.announce(AccountChange.OfRelationship(person, relationship))
        // The follow button shows its own result.
        if (change != RelationshipChange.Follow) mutableEvents.send(InteractionEvent.Changed(change, on))
    }

    /** @return whether the server took it. */
    suspend fun answerFollowRequest(from: ProfileId, accept: Boolean): Boolean {
        var answered = false
        enqueue(from) {
            val relationship = backend.answerFollowRequest(from, accept)
            answered = true
            posts.announce(AccountChange.OfRelationship(from, relationship))
        }.join()
        return answered
    }

    /** @param draft identifies this post through every attempt, see [FediverseBackend.publish]. @return success. */
    suspend fun publish(post: NewPost, draft: String): Boolean {
        var published = false
        enqueue(draft) {
            val result = backend.publish(post, draft)
            published = true
            forgetDraft(draft)
            posts.put(result)
            post.replyTo?.let { original -> posts.change(original) { it.copy(replies = it.replies + 1) } }
            posts.announce(AccountChange.Published(result))
            mutableEvents.send(InteractionEvent.Published)
        }.join()
        return published
    }

    /** @return whether the server took it. */
    suspend fun edit(id: PostId, post: NewPost, draft: String): Boolean {
        var edited = false
        enqueue(id) {
            val result = backend.edit(id, post)
            edited = true
            forgetDraft(draft)
            posts.change(id) { result }
            mutableEvents.send(InteractionEvent.Edited)
        }.join()
        return edited
    }

    fun delete(id: PostId): Job = enqueue(id) {
        backend.delete(id)
        posts.announce(AccountChange.Deleted(id))
        mutableEvents.send(InteractionEvent.Deleted)
    }

    /** @return whether the server took it. */
    suspend fun report(report: Report): Boolean {
        var sent = false
        enqueue(report) {
            backend.report(report)
            sent = true
            mutableEvents.send(InteractionEvent.Reported)
        }.join()
        return sent
    }

    /** Runs calls about the same thing in the order they were made, so that the last tap wins. */
    private fun enqueue(key: Any, undo: () -> Unit = {}, call: suspend () -> Unit): Job =
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            queues.getOrPut(key, ::Mutex).withLock {
                try {
                    call()
                } catch (e: BackendException) {
                    undo()
                    mutableEvents.send(InteractionEvent.Failed(e))
                }
            }
        }
}

/** A change that every screen showing the same post or person has to follow. */
sealed interface AccountChange {
    class OfPost(val id: PostId, val transform: (Post) -> Post) : AccountChange

    data class Published(val post: Post) : AccountChange

    data class Deleted(val id: PostId) : AccountChange

    data class OfRelationship(val person: ProfileId, val relationship: Relationship) : AccountChange
}
