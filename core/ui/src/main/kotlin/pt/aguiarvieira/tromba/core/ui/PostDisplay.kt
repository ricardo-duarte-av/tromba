package pt.aguiarvieira.tromba.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.isSpecified
import pt.aguiarvieira.tromba.core.model.Autoplay
import pt.aguiarvieira.tromba.core.model.GestureAction
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.QuotePermission
import pt.aguiarvieira.tromba.core.model.ReadingDefaults
import pt.aguiarvieira.tromba.core.model.SensitiveMedia
import pt.aguiarvieira.tromba.core.model.Settings

/**
 * How posts look and what gestures do, from the reader's settings and their account's. The defaults are those of a
 * reader who changed nothing and has no gestures.
 *
 * @property media never [SensitiveMedia.FromServer].
 * @property autoplay whether videos, GIFs and profile pictures may move right now.
 */
@Immutable
data class PostDisplay(
    val media: SensitiveMedia = SensitiveMedia.HideSensitive,
    val expandSpoilers: Boolean = false,
    val textScale: Float = 1f,
    val authorColours: Boolean = false,
    val showDescriptions: Boolean = false,
    val autoplay: Boolean = true,
    val doubleTap: GestureAction = GestureAction.None,
    val swipeLeft: GestureAction = GestureAction.None,
    val swipeRight: GestureAction = GestureAction.None
) {
    fun hidesMedia(post: PostUi): Boolean = when (media) {
        SensitiveMedia.ShowAll -> post.mediaBlurred
        SensitiveMedia.HideAll -> true
        SensitiveMedia.FromServer, SensitiveMedia.HideSensitive -> post.mediaHidden
    }

    /** Sizes the text of a post. */
    fun scale(style: TextStyle): TextStyle = if (textScale == 1f) {
        style
    } else {
        style.copy(
            fontSize = if (style.fontSize.isSpecified) style.fontSize * textScale else style.fontSize,
            lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * textScale else style.lineHeight
        )
    }
}

/** @param unmetered whether the device is on a connection that costs nothing per byte, such as most Wi-Fi. */
fun Settings.display(server: ReadingDefaults, unmetered: Boolean) = PostDisplay(
    media = mediaShowing(server),
    expandSpoilers = expandsSpoilers(server),
    textScale = postTextScale.coerceIn(Settings.MIN_TEXT_SCALE, Settings.MAX_TEXT_SCALE),
    authorColours = authorColours,
    showDescriptions = showDescriptions,
    autoplay = when (autoplay) {
        Autoplay.Always -> true
        Autoplay.UnmeteredOnly -> unmetered
        Autoplay.Never -> false
    },
    doubleTap = doubleTap,
    swipeLeft = swipeLeft,
    swipeRight = swipeRight
)

val LocalPostDisplay = staticCompositionLocalOf { PostDisplay() }

/** Whether [action] can be done to [post] by [actions]' reader. */
internal fun GestureAction.allowed(post: PostUi, actions: PostActions): Boolean = when (this) {
    GestureAction.None -> false
    GestureAction.Quote -> post.quoting != QuotePermission.No
    GestureAction.Boost -> post.canBoost(actions.reader)
    GestureAction.Reply, GestureAction.Favourite, GestureAction.Bookmark -> true
}

internal fun GestureAction.perform(post: PostUi, actions: PostActions) {
    when (this) {
        GestureAction.None -> Unit
        GestureAction.Reply -> actions.reply(post.id)
        GestureAction.Quote -> actions.quote(post.id)
        GestureAction.Boost -> actions.markByGesture(post.id, PostMark.Boost, !post.boosted)
        GestureAction.Favourite -> actions.markByGesture(post.id, PostMark.Favourite, !post.favourited)
        GestureAction.Bookmark -> actions.markByGesture(post.id, PostMark.Bookmark, !post.bookmarked)
    }
}

/** The person's picture, still unless the reader lets pictures move right now. */
@Composable
@ReadOnlyComposable
fun AuthorUi.shownAvatar(): String? = avatar(LocalPostDisplay.current.autoplay)
