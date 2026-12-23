package pt.aguiarvieira.tromba.core.model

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
