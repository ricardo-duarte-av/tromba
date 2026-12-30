package pt.aguiarvieira.tromba.core.model

import kotlin.time.Duration
import kotlinx.serialization.Serializable

/** @property media what the server called each upload, in display order. */
public data class NewPost(
    val text: String,
    val contentWarning: String = "",
    val visibility: Visibility = Visibility.Public,
    val replyTo: PostId? = null,
    val quote: PostId? = null,
    val media: List<UploadedMedia> = emptyList(),
    val sensitive: Boolean = false,
    val poll: NewPoll? = null
)

public data class UploadedMedia(val id: String, val description: String)

/** @property duration from now on. @property hideTotals keeps the votes secret until the poll ends. */
public data class NewPoll(
    val options: List<String>,
    val multiple: Boolean,
    val duration: Duration,
    val hideTotals: Boolean = false
)

/** What the reader set out to write. */
@Serializable
public sealed interface WritingTask {
    @Serializable
    public data object New : WritingTask

    @Serializable
    public data class Reply(val to: PostId) : WritingTask

    @Serializable
    public data class Quote(val post: PostId) : WritingTask

    /** Changes a post that is already out. */
    @Serializable
    public data class Edit(val post: PostId) : WritingTask
}

/** An own post the way it was typed, for editing. */
public data class PostSource(val text: String, val contentWarning: String)

/** What a server accepts. The defaults are Mastodon's, for servers that do not say. */
@Serializable
public data class PostingRules(
    val maxCharacters: Int = 500,
    /** Every link counts as this many characters, however long it is. */
    val charactersPerLink: Int = 23,
    val maxMedia: Int = 4,
    val maxDescription: Int = 1_500,
    val maxPollOptions: Int = 4,
    val maxPollOptionLength: Int = 50,
    /** What the reader chose in their account settings. */
    val defaultVisibility: Visibility = Visibility.Public,
    /** The language the server assumes for new posts, as an ISO 639 code, if the reader chose one. */
    val defaultLanguage: String? = null
)
