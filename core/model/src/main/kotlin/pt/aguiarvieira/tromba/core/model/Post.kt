package pt.aguiarvieira.tromba.core.model

import kotlin.time.Instant
import kotlinx.serialization.Serializable

/** One row of a timeline: a post, and who boosted it into view if anyone did. */
@Serializable
public data class TimelineItem(
    /** Identifies the row. For a boost this is the boost itself, so it differs from `post.id`. */
    val id: PostId,
    val post: Post,
    val boostedBy: Author? = null
)

@Serializable
public data class Post(
    val id: PostId,
    val url: String?,
    val author: Author,
    val createdAt: Instant,
    val editedAt: Instant? = null,
    val contentHtml: String = "",
    val contentWarning: String = "",
    val sensitive: Boolean = false,
    val visibility: Visibility = Visibility.Public,
    val replyToId: PostId? = null,
    /** Whose post [replyToId] is. */
    val replyToAuthorId: ProfileId? = null,
    val emojis: List<CustomEmoji> = emptyList(),
    val mentions: List<Mention> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val poll: Poll? = null,
    val card: LinkCard? = null,
    val quote: Quote? = null,
    val replies: Int = 0,
    val boosts: Int = 0,
    val favourites: Int = 0,
    val boosted: Boolean = false,
    val favourited: Boolean = false,
    val bookmarked: Boolean = false,
    /** Whether the reader may quote it. */
    val quoting: QuotePermission = QuotePermission.No,
    /** The reader's own filters that match it, wherever they apply. See [filtersIn]. */
    val filters: List<FilterMatch> = emptyList(),
    /** On servers where people answer with emojis. Left out while they would only repeat [favourites]. */
    val reactions: List<Reaction> = emptyList()
)

/**
 * @property emoji the emoji itself, or the name of a custom one.
 * @property imageUrl a still image of a custom emoji, if it is known.
 * @property own whether the reader is among them.
 */
@Serializable
public data class Reaction(val emoji: String, val imageUrl: String?, val count: Int, val own: Boolean = false)

@Serializable
public enum class QuotePermission { No, AfterApproval, Yes }

@Serializable
public enum class Visibility { Public, Unlisted, Followers, Direct }

@Serializable
public data class Author(
    val id: ProfileId,
    /** Always complete, as in `user@example.social`, also for people on the reader's own server. */
    val handle: String,
    val displayName: String,
    val avatarUrl: String?,
    val emojis: List<CustomEmoji> = emptyList(),
    /** A still version of [avatarUrl], when that one is animated. */
    val avatarStaticUrl: String? = null,
    val bot: Boolean = false,
    val locked: Boolean = false
)

@Serializable
public data class CustomEmoji(val shortcode: String, val url: String, val staticUrl: String)

@Serializable
public data class Mention(val id: ProfileId, val handle: String, val url: String)

@Serializable
public data class Attachment(
    val id: String,
    val kind: Kind,
    val url: String,
    val previewUrl: String?,
    val description: String?,
    /** Width divided by height, or null when the server does not know it. */
    val aspectRatio: Float?,
    val blurhash: String?
) {
    @Serializable
    public enum class Kind { Image, Gif, Video, Audio, Unknown }
}

@Serializable
public data class Poll(
    val id: String,
    val options: List<Option>,
    val votes: Int,
    val voters: Int?,
    val multiple: Boolean,
    val expired: Boolean,
    val expiresAt: Instant?,
    /** Also true for the reader's own polls, which they cannot vote in. */
    val voted: Boolean = false,
    val ownVotes: List<Int> = emptyList()
) {
    /** @property votes null while the server hides results until the poll ends. */
    @Serializable
    public data class Option(val title: String, val votes: Int?)
}

@Serializable
public data class LinkCard(
    val url: String,
    val title: String,
    val description: String,
    val provider: String,
    val imageUrl: String?,
    val aspectRatio: Float?
)

@Serializable
public sealed interface Quote {
    @Serializable
    public data class Shown(val post: Post) : Quote

    /** Loaded on demand: a quote inside a quote. */
    @Serializable
    public data class Reference(val id: PostId) : Quote

    /** The reader's own quote, until the author of the quoted post approves it. */
    @Serializable
    public data object Pending : Quote

    /** Deleted, rejected, or by someone the reader blocked or muted. */
    @Serializable
    public data object Unavailable : Quote
}
