package pt.aguiarvieira.tromba.core.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.core.model.TimelineSource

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
    private val posts: PostCache,
    private val cache: TimelineCache?
) {
    private val mutex = Mutex()
    private val state = MutableStateFlow<List<TimelineEntry>?>(null)

    val entries: StateFlow<List<TimelineEntry>?> = state.asStateFlow()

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
        update(state.value.orEmpty().withNewestPage(page).trimmed(MAX_ENTRIES))
    }

    suspend fun fill(gap: TimelineEntry.Gap) = mutex.withLock {
        val current = state.value.orEmpty()
        if (gap !in current) return@withLock
        update(current.withGapFilled(gap, backend.timeline(source, gap.cursor)))
    }

    suspend fun savePosition(position: ReadPosition) {
        cache?.savePosition(position)
    }

    private suspend fun update(entries: List<TimelineEntry>) {
        remember(entries)
        state.value = entries
        cache?.save(entries)
    }

    private fun remember(entries: List<TimelineEntry>) {
        entries.forEach { if (it is TimelineEntry.Item) posts.put(it.item.post) }
    }

    private companion object {
        const val MAX_ENTRIES = 800
    }
}

/** Keeps one account's home timeline on the device. */
internal class TimelineCache(private val dao: HomeDao, private val accountKey: String) {
    suspend fun load(): List<TimelineEntry> = try {
        dao.entries(accountKey).map { json.decodeFromString<TimelineEntry>(it) }
    } catch (_: SerializationException) {
        // Written by a version with an incompatible model. It is only a cache.
        emptyList()
    }

    suspend fun save(entries: List<TimelineEntry>) = dao.replace(
        accountKey,
        entries.mapIndexed { index, entry -> HomeEntryRow(accountKey, index, json.encodeToString(entry)) }
    )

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
