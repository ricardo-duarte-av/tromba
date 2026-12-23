package pt.aguiarvieira.tromba.core.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.model.FilterMatch
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.model.Visibility
import pt.aguiarvieira.tromba.core.model.filtersIn

/** Where the reader was: the first visible entry, and how far it was scrolled. */
data class ReadPosition(val entryKey: String, val offset: Int)

/**
 * A timeline as shown on screen. [entries] is null until [restore] or [refresh] has finished.
 *
 * Loading throws [pt.aguiarvieira.tromba.backend.api.BackendException] and leaves the entries as they were.
 */
class Timeline internal constructor(
    private val backend: FediverseBackend,
    private val source: TimelineSource,
    private val reader: ProfileId,
    private val posts: PostCache,
    private val cache: TimelineCache?
) {
    private val mutex = Mutex()
    private val saving = Mutex()
    private val state = MutableStateFlow<List<TimelineEntry>?>(null)

    val entries: StateFlow<List<TimelineEntry>?> = state.asStateFlow()

    /** The reader's filters that apply to [post] in this timeline. */
    fun filtersOn(post: Post): List<FilterMatch> = post.filtersIn(filterContext, reader)

    private val filterContext = when (source) {
        TimelineSource.Home, is TimelineSource.Listed -> FilterContext.Home
        TimelineSource.Local, TimelineSource.Federated -> FilterContext.Public
        TimelineSource.Trending, is TimelineSource.Tagged -> FilterContext.Public
        is TimelineSource.ProfilePosts -> FilterContext.Profile
    }

    /** Shows what was cached last time, if anything, and returns where the reader was. */
    suspend fun restore(): ReadPosition? = mutex.withLock {
        val cached = cache?.load().orEmpty()
        if (state.value != null || cached.isEmpty()) return null
        remember(cached)
        state.value = cached
        cache?.position()
    }

    suspend fun refresh() = mutex.withLock {
        val page = backend.timeline(source)
        // A ranking changes as a whole. Everything else only grows at the top.
        val before = if (source == TimelineSource.Trending) emptyList() else state.value.orEmpty()
        update(before.withNewestPage(page).trimmed(MAX_ENTRIES))
    }

    suspend fun fill(gap: TimelineEntry.Gap) = mutex.withLock {
        if (gap !in state.value.orEmpty()) return@withLock
        val page = backend.timeline(source, gap.cursor)
        // Read again: the reader may have changed a post while the page was loading.
        update(state.value.orEmpty().withGapFilled(gap, page))
    }

    /**
     * Keeps the entries in step with what the reader does, on this screen or another. Never returns.
     *
     * @param onPublished called after the reader wrote something that belongs in this timeline.
     */
    suspend fun followChanges(onPublished: () -> Unit = {}) {
        // Someone's profile still shows their posts after muting them.
        val hidesPeople = source !is TimelineSource.ProfilePosts
        posts.changes.collect { change ->
            if (change is AccountChange.Published && source.includes(change.post)) onPublished()
            val before = state.value ?: return@collect
            val after = before.withChange(change, hidesPeople)
            if (after !== before) {
                state.value = after
                persist()
            }
        }
    }

    suspend fun savePosition(position: ReadPosition) {
        cache?.savePosition(position)
    }

    private suspend fun update(entries: List<TimelineEntry>) {
        remember(entries)
        state.value = entries
        persist()
    }

    /** Always writes the newest entries, whichever of several callers gets here last. */
    private suspend fun persist() {
        if (cache != null) saving.withLock { cache.save(state.value.orEmpty()) }
    }

    private fun remember(entries: List<TimelineEntry>) {
        entries.forEach { if (it is TimelineEntry.Item) posts.put(it.item.post) }
    }

    private fun TimelineSource.includes(own: Post) = when (this) {
        TimelineSource.Home -> true
        TimelineSource.Local, TimelineSource.Federated -> own.visibility == Visibility.Public
        TimelineSource.Trending, is TimelineSource.Tagged, is TimelineSource.Listed -> false
        is TimelineSource.ProfilePosts -> id == own.author.id
    }

    private companion object {
        const val MAX_ENTRIES = 800
    }
}

/** Keeps one account's home timeline on the device. */
internal class TimelineCache(private val dao: HomeDao, private val accountKey: String) {
    suspend fun load(): List<TimelineEntry> = withContext(Dispatchers.Default) {
        try {
            dao.entries(accountKey).map { json.decodeFromString<TimelineEntry>(it) }
        } catch (_: SerializationException) {
            // Written by a version with an incompatible model. It is only a cache.
            emptyList()
        }
    }

    suspend fun save(entries: List<TimelineEntry>) = withContext(Dispatchers.Default) {
        dao.replace(
            accountKey,
            entries.mapIndexed { index, entry ->
                HomeEntryRow(accountKey, index, json.encodeToString<TimelineEntry>(entry))
            }
        )
    }

    suspend fun position(): ReadPosition? = dao.position(accountKey)?.let { ReadPosition(it.entryKey, it.offset) }

    suspend fun savePosition(position: ReadPosition) =
        dao.savePosition(ReadPositionRow(accountKey, position.entryKey, position.offset))

    private companion object {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = false
        }
    }
}
