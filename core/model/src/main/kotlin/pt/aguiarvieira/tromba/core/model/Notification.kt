package pt.aguiarvieira.tromba.core.model

import kotlin.time.Instant

/**
 * Something that happened, or the same thing done by several people.
 *
 * @property newestId of the newest notification in the group, for marking everything up to it as read.
 * @property people the newest first. Can be fewer than [count].
 */
public data class NotificationGroup(
    val key: String,
    val newestId: String,
    val kind: NotificationKind,
    val at: Instant,
    val people: List<Author>,
    val count: Int,
    val post: Post?
)

public enum class NotificationKind {
    Mention,
    Quote,
    Favourite,
    Boost,
    Follow,
    FollowRequest,

    /** By someone the reader asked to be told about. */
    NewPost,
    PollEnded,

    /** A post the reader boosted. */
    BoostedPostEdited,

    /** The group carries the reader's own quote, not the post that changed. */
    QuotedPostEdited,

    /** Follows that ended because of a block or a moderator's decision. */
    LostRelationships,
    ModerationWarning,
    SignUp,
    Report
}
