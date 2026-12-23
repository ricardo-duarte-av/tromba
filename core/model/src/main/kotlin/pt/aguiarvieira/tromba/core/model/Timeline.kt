package pt.aguiarvieira.tromba.core.model

import kotlinx.serialization.Serializable

@Serializable
public sealed interface TimelineSource {
    @Serializable
    public data object Home : TimelineSource

    /** Public posts by people on the reader's own server. */
    @Serializable
    public data object Local : TimelineSource

    /** Public posts from every server the reader's server knows. */
    @Serializable
    public data object Federated : TimelineSource

    /** Popular posts, best first instead of newest first. */
    @Serializable
    public data object Trending : TimelineSource

    /** @property hashtag without the `#`. */
    @Serializable
    public data class Tagged(val hashtag: String) : TimelineSource

    /** @property list the ID of a [PersonList]. */
    @Serializable
    public data class Listed(val list: String) : TimelineSource

    @Serializable
    public data class ProfilePosts(val id: ProfileId, val filter: Filter = Filter.Posts) : TimelineSource {
        @Serializable
        public enum class Filter { Posts, PostsAndReplies, Media }
    }
}

/** @property next null when there is nothing older. */
@Serializable
public data class Page<out T>(val items: List<T>, val next: Cursor?)

/** @property ancestors oldest first. @property descendants in reading order, each after the post it answers. */
public data class PostThread(val ancestors: List<Post>, val post: Post, val descendants: List<Post>)
