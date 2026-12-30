package pt.aguiarvieira.tromba.core.feed

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.ReadPosition
import pt.aguiarvieira.tromba.core.data.Timeline
import pt.aguiarvieira.tromba.core.data.TimelineEntry
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.TimelineItem
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

@Immutable
sealed interface FeedRow {
    val key: String

    /** @property groupIndex position in a group of [groupCount], reduced to what decides the corner shapes. */
    data class Post(override val key: String, val post: PostUi, val groupIndex: Int, val groupCount: Int) : FeedRow

    data class Gap(val gap: TimelineEntry.Gap, val last: Boolean) : FeedRow {
        override val key get() = gap.key
    }
}

/** @property rows null until something can be shown. @property error a message to show, if the last load failed. */
@Immutable
data class FeedState(
    val rows: List<FeedRow>? = null,
    val startIndex: Int = 0,
    val startOffset: Int = 0,
    val refreshing: Boolean = false,
    val loadingGaps: Set<String> = emptySet(),
    @param:StringRes val error: Int? = null
)

/**
 * Runs one timeline for a view model: loading, errors, and conversion into rows that are ready to draw.
 *
 * @param leftOut which items the reader chose not to see here. They stay in the timeline, so changing it takes no load.
 */
class FeedController(
    private val timeline: Timeline,
    private val scope: CoroutineScope,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val leftOut: Flow<(TimelineItem) -> Boolean> = flowOf { _: TimelineItem -> false }
) {
    private val mutableState = MutableStateFlow(FeedState(refreshing = true))
    val state: StateFlow<FeedState> = mutableState.asStateFlow()

    private var converted = emptyMap<TimelineEntry, PostUi>()

    init {
        scope.launch { timeline.followChanges(onPublished = ::refreshSoon) }
        scope.launch {
            val position = timeline.restore()
            // Only now, so that the first rows on screen already come with the right scroll position.
            launch { showEntries(position) }
            load()
        }
    }

    fun refresh() {
        if (mutableState.value.refreshing) return
        mutableState.update { it.copy(refreshing = true) }
        scope.launch { load() }
    }

    /** Servers deliver a new post to timelines in the background, usually well within this time. */
    private fun refreshSoon() {
        scope.launch {
            delay(DELIVERY_TIME)
            refresh()
        }
    }

    private suspend fun load() {
        val error = attempt { timeline.refresh() }
        mutableState.update { it.copy(refreshing = false, error = error) }
    }

    fun fill(gap: TimelineEntry.Gap) {
        if (gap.key in mutableState.value.loadingGaps) return
        mutableState.update { it.copy(loadingGaps = it.loadingGaps + gap.key, error = null) }
        scope.launch {
            val error = attempt { timeline.fill(gap) }
            mutableState.update { it.copy(loadingGaps = it.loadingGaps - gap.key, error = error) }
        }
    }

    /** Loads older posts as the end comes near. Waits for a tap after an error instead of hammering the server. */
    fun loadOlder() {
        val state = mutableState.value
        val last = state.rows?.lastOrNull() as? FeedRow.Gap ?: return
        if (state.error == null && !state.refreshing) fill(last.gap)
    }

    fun savePosition(entryKey: String, offset: Int) {
        scope.launch { timeline.savePosition(ReadPosition(entryKey, offset)) }
    }

    private suspend fun showEntries(position: ReadPosition?) {
        var first = true
        combine(timeline.entries.filterNotNull(), leftOut, ::toRows).flowOn(dispatcher).collect { rows ->
            mutableState.update {
                if (!first) return@update it.copy(rows = rows)
                val index = rows.indexOfFirst { row -> row.key == position?.entryKey }
                it.copy(
                    rows = rows,
                    startIndex = index.coerceAtLeast(0),
                    startOffset = if (index >= 0) position!!.offset else 0
                )
            }
            first = false
        }
    }

    private fun toRows(entries: List<TimelineEntry>, leftOut: (TimelineItem) -> Boolean): List<FeedRow> {
        // Most entries survive a refresh. Converting only new ones keeps refreshing cheap, however long the list is.
        val previous = converted
        val current = HashMap<TimelineEntry, PostUi>(entries.size)
        val visible = entries.filterNot { it is TimelineEntry.Item && (it.isHidden || leftOut(it.item)) }
        val rows = visible.mapIndexed { index, entry ->
            when (entry) {
                is TimelineEntry.Gap -> FeedRow.Gap(entry, last = index == visible.lastIndex)

                is TimelineEntry.Item -> {
                    val post = previous[entry] ?: entry.item.toUi(timeline::filtersOn)
                    current[entry] = post
                    val starts = visible.getOrNull(index - 1) !is TimelineEntry.Item
                    val ends = visible.getOrNull(index + 1) !is TimelineEntry.Item
                    FeedRow.Post(
                        key = entry.key,
                        post = post,
                        groupIndex = if (starts) {
                            0
                        } else if (ends) {
                            2
                        } else {
                            1
                        },
                        groupCount = if (starts && ends) 1 else 3
                    )
                }
            }
        }
        converted = current
        return rows
    }

    private val TimelineEntry.Item.isHidden
        get() = timeline.filtersOn(item.post).any { it.action == FilterAction.Hide }

    private suspend fun attempt(block: suspend () -> Unit): Int? = try {
        block()
        null
    } catch (e: BackendException) {
        e.userMessage
    }

    private companion object {
        val DELIVERY_TIME = 1.seconds
    }
}
