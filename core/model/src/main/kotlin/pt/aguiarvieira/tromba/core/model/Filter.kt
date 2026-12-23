package pt.aguiarvieira.tromba.core.model

import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** One of the reader's filters, on a post it matches. The server does the matching. */
@Serializable
public data class FilterMatch(val title: String, val action: FilterAction, val contexts: Set<FilterContext>)

@Serializable
public enum class FilterAction {
    /** Collapses the post behind the title of the filter. */
    Warn,

    /** Hides the media only. */
    Blur,

    /** Leaves the post out completely. */
    Hide
}

/** Where a filter applies. */
@Serializable
public enum class FilterContext { Home, Notifications, Public, Thread, Profile }

/** The filters to apply to a post shown in [context]. What [reader] wrote is never filtered. */
public fun Post.filtersIn(context: FilterContext, reader: ProfileId): List<FilterMatch> =
    if (author.id == reader) emptyList() else filters.filter { context in it.contexts }

/** A filter as the reader set it up. IDs are null for what the server does not have yet. */
public data class Filter(
    val title: String,
    val keywords: List<Keyword>,
    val contexts: Set<FilterContext>,
    val action: FilterAction,
    val expiresAt: Instant? = null,
    val id: String? = null
) {
    public data class Keyword(val text: String, val wholeWord: Boolean, val id: String? = null)
}
