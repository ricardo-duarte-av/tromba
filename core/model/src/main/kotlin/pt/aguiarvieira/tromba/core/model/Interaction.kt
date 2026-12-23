package pt.aguiarvieira.tromba.core.model

/** Something the reader can switch on and off on a post. */
public enum class PostMark { Favourite, Boost, Bookmark }

public fun Post.has(mark: PostMark): Boolean = when (mark) {
    PostMark.Favourite -> favourited
    PostMark.Boost -> boosted
    PostMark.Bookmark -> bookmarked
}

/** The post as it looks once the server has accepted the change. Does nothing when [mark] is already [on]. */
public fun Post.withMark(mark: PostMark, on: Boolean): Post {
    if (has(mark) == on) return this
    val change = if (on) 1 else -1
    return when (mark) {
        PostMark.Favourite -> copy(favourited = on, favourites = (favourites + change).coerceAtLeast(0))
        PostMark.Boost -> copy(boosted = on, boosts = (boosts + change).coerceAtLeast(0))
        PostMark.Bookmark -> copy(bookmarked = on)
    }
}

/** The poll as it looks once the server has counted the reader's [choices]. */
public fun Poll.withVote(choices: List<Int>): Poll = if (voted) {
    this
} else {
    copy(
        options = options.mapIndexed { index, option ->
            if (index in choices) option.copy(votes = option.votes?.plus(1)) else option
        },
        votes = votes + choices.size,
        voters = voters?.plus(1),
        voted = true,
        ownVotes = choices
    )
}

/** How the reader stands to another person. @property requested a follow that waits for approval. */
public data class Relationship(
    val following: Boolean = false,
    val requested: Boolean = false,
    val followedBy: Boolean = false,
    val muting: Boolean = false,
    val blocking: Boolean = false
) {
    /** Whether the reader asked not to see this person. */
    val hidden: Boolean get() = muting || blocking
}

public enum class RelationshipChange { Follow, Mute, Block }

/** @property forward also tell the moderators of the server the person is on. */
public data class Report(
    val person: ProfileId,
    val posts: List<PostId>,
    val reason: Reason,
    val comment: String,
    val forward: Boolean,
    /** IDs of the [ServerRule]s it breaks, for [Reason.Rules]. */
    val rules: List<String> = emptyList()
) {
    public enum class Reason { Spam, Illegal, Rules, Other }

    public companion object {
        public const val MAX_COMMENT_LENGTH: Int = 1_000
    }
}

/** What people on a server have to keep to. */
public data class ServerRule(val id: String, val text: String)
