package pt.aguiarvieira.tromba.core.ui

import android.icu.text.CompactDecimalFormat
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Instant
import pt.aguiarvieira.tromba.core.model.Attachment
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.Poll
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Quote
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
    val mediaHidden: Boolean,
    val poll: PollUi?,
    val card: CardUi?,
    val quote: QuoteUi?,
    val replies: String,
    val boosts: String,
    val favourites: String,
    val boosted: Boolean,
    val favourited: Boolean,
    val bookmarked: Boolean,
    val canBoost: Boolean,
    /** Its web page, for sharing. */
    val url: String?
)

@Immutable
data class AuthorUi(
    val id: ProfileId,
    val name: RichText,
    val handle: String,
    val avatarUrl: String?,
    val bot: Boolean,
    val locked: Boolean
)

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

    data object Unavailable : QuoteUi
}

fun TimelineItem.toUi(): PostUi = post.toUi(boostedBy)

fun Post.toUi(boostedBy: Author? = null, nested: Boolean = false): PostUi {
    val quote = quote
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
        mediaHidden = sensitive,
        poll = poll?.toUi(this),
        // A card would only repeat what the media or the quote already shows.
        card = card?.takeIf { attachments.isEmpty() && quote == null }?.let {
            CardUi(
                it.url,
                it.title.ifBlank {
                    it.url
                },
                it.provider.ifBlank { host(it.url) },
                it.imageUrl,
                it.aspectRatio
            )
        },
        quote = when (quote) {
            null -> null
            is Quote.Shown -> if (nested) QuoteUi.Nested else QuoteUi.Shown(quote.post.toUi(nested = true))
            is Quote.Reference -> QuoteUi.Nested
            Quote.Unavailable -> QuoteUi.Unavailable
        },
        replies = compactNumber(replies),
        boosts = compactNumber(boosts),
        favourites = compactNumber(favourites),
        boosted = boosted,
        favourited = favourited,
        bookmarked = bookmarked,
        canBoost = visibility == Visibility.Public || visibility == Visibility.Unlisted,
        url = url
    )
}

fun Author.toUi() = AuthorUi(id, plainRichText(displayName, emojis), handle, avatarUrl, bot, locked)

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
