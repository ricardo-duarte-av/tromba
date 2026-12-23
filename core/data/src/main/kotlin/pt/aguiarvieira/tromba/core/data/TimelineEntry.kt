package pt.aguiarvieira.tromba.core.data

import kotlinx.serialization.Serializable
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.TimelineItem

@Serializable
sealed interface TimelineEntry {
    /** Unique within a timeline and stable across refreshes. */
    val key: String

    /** @property next set on the last item of each loaded page, so that a trimmed list can still load on from there. */
    @Serializable
    data class Item(val item: TimelineItem, val next: Cursor? = null) : TimelineEntry {
        override val key get() = "item:${item.id.value}"
    }

    /** Posts not loaded yet: between two loaded stretches, or older than everything when it is the last entry. */
    @Serializable
    data class Gap(val cursor: Cursor) : TimelineEntry {
        override val key get() = "gap:${cursor.value}"
    }
}

/**
 * Puts the newest page on top. Without any overlap there may be unseen posts in between, which leaves a gap.
 *
 * IDs are only ever compared for equality, because their order means nothing on some servers.
 */
internal fun List<TimelineEntry>.withNewestPage(page: Page<TimelineItem>): List<TimelineEntry> =
    joinPage(before = emptyList(), page = page, after = this)

/** Replaces [gap] with the page loaded from its cursor, leaving a smaller gap if the page did not close it. */
internal fun List<TimelineEntry>.withGapFilled(gap: TimelineEntry.Gap, page: Page<TimelineItem>): List<TimelineEntry> {
    val index = indexOf(gap)
    if (index < 0) return this
    return joinPage(before = take(index), page = page, after = drop(index + 1))
}

private fun joinPage(
    before: List<TimelineEntry>,
    page: Page<TimelineItem>,
    after: List<TimelineEntry>
): List<TimelineEntry> {
    val seen = before.itemIds()
    val fresh = page.items.distinctBy { it.id }.filter { it.id !in seen }
    val freshIds = fresh.mapTo(mutableSetOf()) { it.id }
    val loaded = fresh.mapIndexed { index, item ->
        TimelineEntry.Item(item, next = page.next.takeIf { index == fresh.lastIndex })
    }
    // The page is authoritative for the stretch it covers: older copies, deleted posts and gaps in there all go.
    val overlap = after.indexOfLast { it is TimelineEntry.Item && it.item.id in freshIds }
    val next = page.next
    return when {
        overlap >= 0 -> before + loaded + after.drop(overlap + 1)
        next == null -> before + loaded + after
        else -> before + loaded + TimelineEntry.Gap(next) + after
    }
}

/** Drops the oldest entries beyond [limit], cutting only where a page ended so that loading can resume there. */
internal fun List<TimelineEntry>.trimmed(limit: Int): List<TimelineEntry> {
    if (size <= limit) return this
    val cut = take(limit).indexOfLast { it is TimelineEntry.Item && it.next != null }
    if (cut < 0) return this
    return take(cut + 1) + TimelineEntry.Gap((this[cut] as TimelineEntry.Item).next!!)
}

/** Returns this very list when nothing in it is affected. */
internal fun List<TimelineEntry>.withChange(change: AccountChange, hidesPeople: Boolean): List<TimelineEntry> {
    fun affects(entry: TimelineEntry) = entry is TimelineEntry.Item &&
        when (change) {
            is AccountChange.OfPost -> entry.item.post.id == change.id

            is AccountChange.Deleted -> entry.item.post.id == change.id

            is AccountChange.Published -> false

            is AccountChange.OfRelationship ->
                hidesPeople && change.relationship.hidden &&
                    (entry.item.post.author.id == change.person || entry.item.boostedBy?.id == change.person)
        }
    if (none(::affects)) return this
    return when (change) {
        is AccountChange.OfPost -> map {
            if (it is TimelineEntry.Item && affects(it)) {
                it.copy(item = it.item.copy(post = change.transform(it.item.post)))
            } else {
                it
            }
        }

        else -> filterNot(::affects)
    }
}

private fun List<TimelineEntry>.itemIds(): Set<PostId> =
    mapNotNullTo(mutableSetOf()) { (it as? TimelineEntry.Item)?.item?.id }
