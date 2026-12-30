package pt.aguiarvieira.tromba.core.model

import kotlinx.serialization.Serializable

@Serializable
public enum class ThemeMode { System, Light, Dark }

@Serializable
public enum class AppColours { Wallpaper, Tromba }

/** Which pictures and videos stay covered until the reader asks. */
@Serializable
public enum class SensitiveMedia {
    /** Whatever the reader chose in their account settings on the server. */
    FromServer,
    HideSensitive,
    ShowAll,
    HideAll
}

@Serializable
public enum class Spoilers { FromServer, Hide, Show }

@Serializable
public enum class Autoplay { Always, UnmeteredOnly, Never }

/** What a gesture on a post does. */
@Serializable
public enum class GestureAction { None, Reply, Quote, Boost, Favourite, Bookmark }

@Serializable
public enum class LinkTarget {
    /** A browser tab on top of the app. */
    InApp,
    Browser
}

/** The reader's choices on this device, for every account. */
@Serializable
public data class Settings(
    val theme: ThemeMode = ThemeMode.System,
    /** Black instead of dark grey in the dark theme. */
    val pureBlack: Boolean = false,
    val colours: AppColours = AppColours.Wallpaper,
    /** Tints each post with colours taken from its author's picture. */
    val authorColours: Boolean = false,
    /** For the text of posts, on top of the system's font size. */
    val postTextScale: Float = 1f,
    val sensitiveMedia: SensitiveMedia = SensitiveMedia.FromServer,
    val spoilers: Spoilers = Spoilers.FromServer,
    /** Videos, GIFs and animated profile pictures. */
    val autoplay: Autoplay = Autoplay.Always,
    val confirmBoosts: Boolean = false,
    val confirmFavourites: Boolean = false,
    /** Shows image descriptions below the media instead of only to screen readers. */
    val showDescriptions: Boolean = false,
    /** Asks before posting media without a description. */
    val remindDescriptions: Boolean = true,
    val homeBoosts: Boolean = true,
    /** Replies to other people. Threads of an author answering themselves always show. */
    val homeReplies: Boolean = true,
    val doubleTap: GestureAction = GestureAction.None,
    /** Dragging a post to the left. */
    val swipeLeft: GestureAction = GestureAction.Reply,
    val swipeRight: GestureAction = GestureAction.Quote,
    val links: LinkTarget = LinkTarget.InApp
) {
    /** @param server what the account's own settings say, used where the reader left it to them. */
    public fun mediaShowing(server: ReadingDefaults): SensitiveMedia =
        if (sensitiveMedia == SensitiveMedia.FromServer) server.media else sensitiveMedia

    public fun expandsSpoilers(server: ReadingDefaults): Boolean = when (spoilers) {
        Spoilers.FromServer -> server.expandSpoilers
        Spoilers.Hide -> false
        Spoilers.Show -> true
    }

    /** Whether the home timeline leaves this item out. */
    public fun hidesOnHome(item: TimelineItem): Boolean {
        if (!homeBoosts && item.boostedBy != null) return true
        val post = item.post
        return !homeReplies && post.replyToId != null && post.replyToAuthorId != post.author.id
    }

    public companion object {
        public const val MIN_TEXT_SCALE: Float = 0.85f
        public const val MAX_TEXT_SCALE: Float = 1.5f
    }
}

/** How the reader's account on the server says to show posts. Never [SensitiveMedia.FromServer]. */
@Serializable
public data class ReadingDefaults(
    val media: SensitiveMedia = SensitiveMedia.HideSensitive,
    val expandSpoilers: Boolean = false
)
