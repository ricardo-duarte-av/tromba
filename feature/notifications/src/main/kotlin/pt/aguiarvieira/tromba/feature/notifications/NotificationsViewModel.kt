package pt.aguiarvieira.tromba.feature.notifications

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import org.unifiedpush.android.connector.keys.DefaultKeyManager
import org.unifiedpush.android.connector.keys.KeyManager
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.NotificationRepository
import pt.aguiarvieira.tromba.core.data.NotificationsState
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.model.FilterMatch
import pt.aguiarvieira.tromba.core.model.NotificationGroup
import pt.aguiarvieira.tromba.core.model.NotificationKind
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.filtersIn
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

/** @property count how many people, of which [people] are the newest. */
@Immutable
internal data class NotificationUi(
    val key: String,
    val kind: NotificationKind,
    val at: Instant,
    val people: List<AuthorUi>,
    val count: Int,
    val post: PostUi?,
    val ownPost: Boolean,
    val isNew: Boolean
)

/** @property rows null until loaded. */
@Immutable
internal data class NotificationsUiState(
    val rows: List<NotificationUi>? = null,
    val refreshing: Boolean = false,
    val loadingOlder: Boolean = false,
    val hasOlder: Boolean = false,
    val error: Int? = null,
    /** Requests being answered. */
    val answering: Set<String> = emptySet()
)

internal class NotificationsViewModel(
    private val session: Session,
    private val mentionsOnly: Boolean,
    notifications: NotificationRepository,
    timelines: TimelineRepository,
    private val announcer: Announcer
) : ViewModel() {
    private val list = notifications.list(session, mentionsOnly)
    private val interactions = timelines.interactions(session)
    private val mutableState = MutableStateFlow(NotificationsUiState())
    val state: StateFlow<NotificationsUiState> = mutableState.asStateFlow()

    val unread: StateFlow<Int> = notifications.unread(session.account)

    private var converted = emptyMap<NotificationGroup, NotificationUi>()

    init {
        viewModelScope.launch { list.followChanges() }
        viewModelScope.launch {
            list.state.map { it to toRows(it) }.flowOn(Dispatchers.Default).collect { (source, rows) ->
                mutableState.update { it.copy(rows = rows, hasOlder = source.next != null) }
            }
        }
        refresh()
    }

    fun refresh() {
        if (mutableState.value.refreshing) return
        mutableState.update { it.copy(refreshing = true) }
        viewModelScope.launch {
            val error = attempt { list.refresh() }
            if (error == null && !mentionsOnly) announcer.clear(session.account.key)
            mutableState.update { it.copy(refreshing = false, error = error) }
        }
    }

    /** Waits for a tap after an error instead of hammering the server. */
    fun loadOlder(retry: Boolean = false) {
        val state = mutableState.value
        if (!state.hasOlder || state.loadingOlder || state.refreshing || (state.error != null && !retry)) return
        mutableState.update { it.copy(loadingOlder = true, error = null) }
        viewModelScope.launch {
            val error = attempt { list.loadOlder() }
            mutableState.update { it.copy(loadingOlder = false, error = error) }
        }
    }

    fun answer(request: NotificationUi, accept: Boolean) {
        val person = request.people.firstOrNull() ?: return
        if (request.key in mutableState.value.answering) return
        mutableState.update { it.copy(answering = it.answering + request.key) }
        viewModelScope.launch {
            if (interactions.answerFollowRequest(person.id, accept)) list.remove(request.key)
            mutableState.update { it.copy(answering = it.answering - request.key) }
        }
    }

    private fun toRows(state: NotificationsState): List<NotificationUi>? {
        val previous = converted
        val current = mutableMapOf<NotificationGroup, NotificationUi>()
        val rows = state.groups?.mapIndexedNotNull { index, group ->
            val filters = group.post?.let(::filtersOn).orEmpty()
            if (filters.any { it.action == FilterAction.Hide }) return@mapIndexedNotNull null
            val row = previous[group] ?: group.toUi()
            current[group] = row
            row.copy(isNew = index < state.new)
        }
        converted = current
        return rows
    }

    private fun filtersOn(post: Post): List<FilterMatch> =
        post.filtersIn(FilterContext.Notifications, session.account.profileId)

    private fun NotificationGroup.toUi() = NotificationUi(
        key = key,
        kind = kind,
        at = at,
        people = people.take(MAX_PEOPLE).map { it.toUi() },
        count = count,
        post = post?.toUi(filtersOn = ::filtersOn),
        ownPost = post?.author?.id == session.account.profileId,
        isNew = false
    )

    private suspend fun attempt(block: suspend () -> Unit): Int? = try {
        block()
        null
    } catch (e: BackendException) {
        e.userMessage
    }

    private companion object {
        const val MAX_PEOPLE = 6
    }
}

internal class NotificationsRequest(val session: Session, val mentionsOnly: Boolean)

val notificationsModule = module {
    viewModel { parameters ->
        parameters.get<NotificationsRequest>().run {
            NotificationsViewModel(session, mentionsOnly, get(), get(), get())
        }
    }
    viewModel { DeliveryViewModel(get()) }
    single { Announcer(androidContext()) }
    // The one that PushService uses too.
    single<KeyManager> { DefaultKeyManager(androidContext()) }
    single { Delivery(androidContext(), get(), get(), get(), get(), get()) }
    single<BackgroundChecks> { WorkManagerChecks(androidContext()) }
}
