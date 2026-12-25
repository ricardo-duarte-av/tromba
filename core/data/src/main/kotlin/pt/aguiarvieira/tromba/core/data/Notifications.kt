package pt.aguiarvieira.tromba.core.data

import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.backend.api.PushSubscription
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.NotificationGroup

class NotificationRepository internal constructor(
    private val timelines: TimelineRepository,
    private val dao: DeliveryDao
) {
    private val checking = Mutex()
    private val counts = ConcurrentHashMap<String, MutableStateFlow<Int>>()

    private fun count(account: Account) = counts.getOrPut(account.key) { MutableStateFlow(0) }

    /** How many notifications the reader has not seen, on any device. */
    fun unread(account: Account): StateFlow<Int> = count(account).asStateFlow()

    /** Asks every server at once, so that a slow one does not hold up the others. */
    suspend fun refreshUnread(sessions: List<Session>) = coroutineScope {
        sessions.forEach { launch { refreshUnread(it) } }
    }

    /** Fine to fail: it is asked again soon. */
    private suspend fun refreshUnread(session: Session) {
        try {
            count(session.account).value = session.backend.unreadNotifications(mentionsOnly = false) ?: 0
        } catch (_: BackendException) {
            // Keep the last count.
        }
    }

    fun list(session: Session, mentionsOnly: Boolean): NotificationList =
        NotificationList(session.backend, timelines.posts(session), mentionsOnly, count(session.account))

    /**
     * Looks for unread notifications that no earlier check has found, and passes them to [announce], newest first. The
     * first check of an account announces nothing: what was there before is not news.
     *
     * @throws BackendException when the server could not be asked.
     */
    suspend fun check(session: Session, announce: suspend (List<NotificationGroup>) -> Unit) = checking.withLock {
        val key = session.account.key
        val unread = session.backend.unreadNotifications(mentionsOnly = false)
        val newest = if (unread == 0) emptyList() else session.backend.notifications(mentionsOnly = false).items
        val known = dao.announced(key)?.let { Json.decodeFromString<Set<String>>(it) }
        if (known != null) {
            val new = newest.take(unread ?: newest.size).filter { it.newestId !in known }
            if (new.isNotEmpty()) announce(new)
        }
        if (known == null || newest.isNotEmpty()) {
            dao.saveAnnounced(key, Json.encodeToString(newest.map { it.newestId }))
        }
        count(session.account).value = unread ?: 0
    }

    /** Keys of the accounts whose server pushes to this device. */
    val pushed: Flow<List<String>> = dao.pushed()

    /** Regular checks go on if the server turns out not to push. @throws BackendException when it did not answer. */
    suspend fun startPush(session: Session, subscription: PushSubscription) {
        val works = session.backend.pushTo(subscription)
        if (works) dao.savePushed(session.account.key) else pushStopped(session.account.key)
    }

    suspend fun stopPush(session: Session) {
        pushStopped(session.account.key)
        try {
            session.backend.pushTo(null)
        } catch (_: BackendException) {
            // The server gives up by itself once its pushes no longer arrive.
        }
    }

    /** For when pushes to an account can no longer arrive. */
    suspend fun pushStopped(account: String) = dao.deletePushed(account)
}

/** @property groups newest first, null until loaded. @property new how many of the first ones had not been seen. */
data class NotificationsState(val groups: List<NotificationGroup>? = null, val next: Cursor? = null, val new: Int = 0)

/** Loading throws [BackendException] and leaves the state as it was. */
class NotificationList internal constructor(
    private val backend: FediverseBackend,
    private val posts: PostCache,
    private val mentionsOnly: Boolean,
    private val unread: MutableStateFlow<Int>
) {
    private val mutex = Mutex()
    private val mutableState = MutableStateFlow(NotificationsState())
    val state: StateFlow<NotificationsState> = mutableState.asStateFlow()

    /** Shows the newest page. As the reader now sees everything, it also counts as read, except in a partial list. */
    suspend fun refresh() = mutex.withLock {
        val (page, new) = coroutineScope {
            val new = async { backend.unreadNotifications(mentionsOnly) }
            backend.notifications(mentionsOnly) to new.await()
        }
        page.items.forEach { group -> group.post?.let(posts::put) }
        mutableState.value = NotificationsState(page.items, page.next, new ?: 0)
        if (mentionsOnly) return@withLock
        unread.value = 0
        val newest = page.items.firstOrNull()
        if (new != 0 && newest != null) {
            try {
                backend.markNotificationsRead(newest.newestId)
            } catch (_: BackendException) {
                // They will count as new once more.
            }
        }
    }

    suspend fun loadOlder() = mutex.withLock {
        val cursor = mutableState.value.next ?: return@withLock
        val page = backend.notifications(mentionsOnly, cursor)
        page.items.forEach { group -> group.post?.let(posts::put) }
        mutableState.update { state ->
            // A group that goes on across pages keeps its first, newest part.
            state.copy(groups = (state.groups.orEmpty() + page.items).distinctBy { it.key }, next = page.next)
        }
    }

    /** For a follow request that has been answered. */
    fun remove(key: String) = mutableState.update { state ->
        state.copy(groups = state.groups?.filterNot { it.key == key })
    }

    /** Keeps posts in step with what the reader does, on this screen or another. Never returns. */
    suspend fun followChanges(): Nothing = posts.changes.collect { change ->
        mutableState.update { state -> state.copy(groups = state.groups?.after(change)) }
    }
}

private fun List<NotificationGroup>.after(change: AccountChange): List<NotificationGroup> = when (change) {
    is AccountChange.OfPost -> map {
        val post = it.post
        if (post?.id == change.id) it.copy(post = change.transform(post)) else it
    }

    is AccountChange.Deleted -> filterNot { it.post?.id == change.id }

    is AccountChange.Published -> this

    is AccountChange.OfRelationship -> if (change.relationship.hidden) {
        filterNot { group -> group.count == 1 && group.people.singleOrNull()?.id == change.person }
    } else {
        this
    }
}
