package pt.aguiarvieira.tromba.core.ui

import android.icu.text.CompactDecimalFormat
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import pt.aguiarvieira.tromba.core.model.Attachment
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterMatch
import pt.aguiarvieira.tromba.core.model.LinkCard
import pt.aguiarvieira.tromba.core.model.Poll
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Quote
import pt.aguiarvieira.tromba.core.model.QuotePermission
import pt.aguiarvieira.tromba.core.model.TimelineItem
import pt.aguiarvieira.tromba.core.model.Visibility

/** A post with everything slow already done. Create with [toUi], off the main thread. */
@Immutable
data class PostUi(
    val id: PostId,
    val author: AuthorUi,
    val createdAt: Instant,
    val edited: Boolean,
    val visibility: Visibility,
    val boostedBy: RichText?,
    val contentWarning: RichText?,
    val body: RichText,
    val media: List<MediaUi>,
    /** Covered by default: sensitive, or blurred by a filter. */
    val mediaHidden: Boolean,
    /** Covered by a filter, which no setting uncovers. */
    val mediaBlurred: Boolean,
    val poll: PollUi?,
    val card: CardUi?,
    val quote: QuoteUi?,
    val replies: String,
    val boosts: String,
    val favourites: String,
    val boosted: Boolean,
    val favourited: Boolean,
    val bookmarked: Boolean,
    /** Its web page, for sharing. */
    val url: String?,
    val quoting: QuotePermission,
    /** Whether its author may change it now. */
    val canEdit: Boolean,
    /** Names of the filters that collapse it, or null to show it. */
    val filteredBy: String?,
    val reactions: List<ReactionUi>
) {
    /** Boosts of followers-only posts stay among the followers, so only the author can make them. */
    fun canBoost(reader: ProfileId): Boolean = when (visibility) {
        Visibility.Public, Visibility.Unlisted -> true
        Visibility.Followers -> author.id == reader
        Visibility.Direct -> false
    }
}

@Immutable
data class AuthorUi(
    val id: ProfileId,
    val name: RichText,
    val handle: String,
    val avatarUrl: String?,
    val bot: Boolean,
    val locked: Boolean,
    /** A still version of [avatarUrl], or null when that one never moves. */
    val avatarStaticUrl: String? = null
) {
    /** @param animate whether an animated picture may move. */
    fun avatar(animate: Boolean): String? = if (animate) avatarUrl else avatarStaticUrl ?: avatarUrl
}

/** @property emoji the emoji itself, or the name of a custom one, which [imageUrl] shows. */
@Immutable
data class ReactionUi(val emoji: String, val imageUrl: String?, val count: String, val own: Boolean)

/** @property aspectRatio always known, so that the row has its final height before anything loads. */
@Immutable
data class MediaUi(
    val id: String,
    val kind: Attachment.Kind,
    val url: String,
    val thumbnailUrl: String?,
    val description: String?,
    val aspectRatio: Float,
    val placeholder: ImageBitmap?
)

@Immutable
data class PollUi(
    val id: String,
    val options: List<Option>,
    val votes: Int,
    val expired: Boolean,
    val expiresAt: Instant?,
    val multiple: Boolean,
    val canVote: Boolean
) {
    /** @property share between 0 and 1, or null while results are hidden. */
    @Immutable
    data class Option(val title: RichText, val share: Float?, val percent: String?, val own: Boolean)
}

@Immutable
data class CardUi(
    val url: String,
    val title: String,
    val provider: String,
    val imageUrl: String?,
    val aspectRatio: Float?
)

@Immutable
sealed interface QuoteUi {
    data class Shown(val post: PostUi) : QuoteUi

    data object Nested : QuoteUi

    data object Pending : QuoteUi

    data object Unavailable : QuoteUi
}

fun LinkCard.toUi() = CardUi(url, title.ifBlank { url }, provider.ifBlank { host(url) }, imageUrl, aspectRatio)

fun TimelineItem.toUi(filtersOn: (Post) -> List<FilterMatch>): PostUi = post.toUi(boostedBy, filtersOn)

/** @param filtersOn which filters apply to a post where it is shown. Also asked about the post it quotes. */
fun Post.toUi(
    boostedBy: Author? = null,
    filtersOn: (Post) -> List<FilterMatch> = { emptyList() },
    nested: Boolean = false
): PostUi {
    val quote = quote
    val filters = filtersOn(this)
    return PostUi(
        id = id,
        author = author.toUi(),
        createdAt = createdAt,
        edited = editedAt != null,
        visibility = visibility,
        boostedBy = boostedBy?.let { plainRichText(it.displayName, it.emojis) },
        contentWarning = contentWarning.takeIf { it.isNotBlank() }?.let { plainRichText(it, emojis) },
        body = htmlRichText(contentHtml, emojis, mentions, hideQuoteLink = quote != null),
        media = attachments.map { it.toUi() },
        mediaHidden = sensitive || filters.any { it.action == FilterAction.Blur },
        mediaBlurred = filters.any { it.action == FilterAction.Blur },
        poll = poll?.toUi(this),
        // A card would only repeat what the media or the quote already shows.
        card = card?.takeIf { attachments.isEmpty() && quote == null }?.toUi(),
        quote = when (quote) {
            null -> null

            is Quote.Shown -> if (nested) {
                QuoteUi.Nested
            } else {
                QuoteUi.Shown(
                    quote.post.toUi(null, filtersOn, nested = true)
                )
            }

            is Quote.Reference -> QuoteUi.Nested

            Quote.Pending -> QuoteUi.Pending

            Quote.Unavailable -> QuoteUi.Unavailable
        },
        replies = compactNumber(replies),
        boosts = compactNumber(boosts),
        favourites = compactNumber(favourites),
        boosted = boosted,
        favourited = favourited,
        bookmarked = bookmarked,
        url = url,
        quoting = quoting,
        canEdit = poll?.canBeKept ?: true,
        filteredBy = filters.filter { it.action != FilterAction.Blur }.map { it.title }.distinct()
            .takeIf { it.isNotEmpty() }?.joinToString(),
        reactions = reactions.map { ReactionUi(it.emoji, it.imageUrl, compactNumber(it.count), it.own) }
    )
}

/** An edit sends the poll again with the time it has left. Servers want some minutes, and an ended one would reopen. */
private val Poll.canBeKept: Boolean
    get() = !expired && expiresAt.let { it != null && it - Clock.System.now() > MIN_POLL_TIME }

fun Author.toUi() = AuthorUi(id, plainRichText(displayName, emojis), handle, avatarUrl, bot, locked, avatarStaticUrl)

private fun Attachment.toUi() = MediaUi(
    id = id,
    kind = kind,
    url = url,
    // The preview of a video is a still frame. Without one, its own URL would not load as an image.
    thumbnailUrl = previewUrl ?: url.takeIf { kind == Attachment.Kind.Image },
    description = description,
    aspectRatio = aspectRatio ?: DEFAULT_ASPECT_RATIO,
    placeholder = blurhash?.let(::decodeBlurhash)
)

private fun Poll.toUi(post: Post): PollUi {
    // With several choices the shares are of people, not of votes. Not every server counts people.
    val total = if (multiple) voters ?: votes else votes
    return PollUi(
        id = id,
        options = options.mapIndexed { index, option ->
            val share = option.votes?.let { if (total > 0) (it.toFloat() / total).coerceAtMost(1f) else 0f }
            PollUi.Option(
                title = plainRichText(option.title, post.emojis),
                share = share,
                percent = share?.let { "${(it * 100).roundToInt()}%" },
                own = index in ownVotes
            )
        },
        votes = votes,
        expired = expired,
        expiresAt = expiresAt,
        multiple = multiple,
        canVote = !expired && !voted
    )
}

/** Shortens large counts, as in 1.2K. */
fun compactNumber(value: Int): String =
    CompactDecimalFormat.getInstance(Locale.getDefault(), CompactDecimalFormat.CompactStyle.SHORT).format(value)

private fun host(url: String) = url.substringAfter("://").substringBefore('/').removePrefix("www.")

private const val DEFAULT_ASPECT_RATIO = 16f / 9f
private val MIN_POLL_TIME = 6.minutes
