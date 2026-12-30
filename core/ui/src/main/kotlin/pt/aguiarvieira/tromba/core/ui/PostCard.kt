@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.GestureAction
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Visibility

@Stable
interface PostActions {
    fun openPost(id: PostId)

    fun openProfile(id: ProfileId)

    /** @param sharedKey see [sharedMedia]. */
    fun openMedia(post: PostId, index: Int, sharedKey: String)

    /** Shows a picture that belongs to no post. */
    fun openPicture(url: String, description: String, sharedKey: String)

    /** Who is signed in. */
    val reader: ProfileId

    fun reply(post: PostId)

    fun quote(post: PostId)

    /** Only for the reader's own posts. */
    fun edit(post: PostId)

    fun mark(post: PostId, mark: PostMark, on: Boolean)

    /** The same as [mark], from a gesture that is easy to make by accident, so it can be undone. */
    fun markByGesture(post: PostId, mark: PostMark, on: Boolean) = mark(post, mark, on)

    fun vote(post: PostId, pollId: String, choices: List<Int>)

    /** Asks for confirmation first, as do [block] and [report]. */
    fun mute(person: AuthorUi)

    fun block(person: AuthorUi)

    /** @param post the post to report, or null for the person as a whole. */
    fun report(person: AuthorUi, post: PostId?)

    /** Only for the reader's own posts. Asks first. */
    fun delete(post: PostId)
}

/**
 * One post in a list. [index] and [count] shape the corners of the group it belongs to.
 *
 * @param rowKey unique on the screen, because the same post can be there twice.
 * @param header says why the post is here.
 * @param focused the post a thread is about: larger text that can be selected, and no click.
 */
@Composable
fun PostCard(
    post: PostUi,
    rowKey: String,
    index: Int,
    count: Int,
    actions: PostActions,
    modifier: Modifier = Modifier,
    focused: Boolean = false,
    header: (@Composable () -> Unit)? = null
) {
    val shape = ListItemDefaults.segmentedShapes(index, count).shape
    val content = @Composable {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            header?.invoke()
            post.boostedBy?.let { BoostedBy(it) }
            PostBody(post, rowKey, actions, focused = focused)
        }
    }
    if (focused) {
        Surface(modifier.fillMaxWidth(), shape, MaterialTheme.colorScheme.surfaceBright, content = content)
        return
    }
    val display = LocalPostDisplay.current
    val doubleTap = display.doubleTap.takeIf { it.allowed(post, actions) }
    val card = @Composable {
        val colour by animateColorAsState(MaterialTheme.colorScheme.surface, label = "author colours")
        Swipeable(post, actions, display, shape, modifier) { swipeModifier ->
            Surface(
                swipeModifier
                    .fillMaxWidth()
                    .clip(shape)
                    .combinedClickable(
                        onClick = { actions.openPost(post.id) },
                        // Only when asked for: listening for a second tap delays the first.
                        onDoubleClick = doubleTap?.let { action -> { action.perform(post, actions) } }
                    ),
                shape = shape,
                color = colour,
                content = content
            )
        }
    }
    if (!display.authorColours) {
        card()
        return
    }
    val authorColours = rememberAuthorColours(post.author.avatar(animate = false))
    // The theme stays in place either way, so that nothing inside starts afresh when the colours arrive.
    MaterialExpressiveTheme(
        colorScheme = authorColours ?: MaterialTheme.colorScheme,
        motionScheme = MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = card
    )
}

/**
 * Lets the reader drag a post sideways to act on it. The action shows behind the post, and a tick marks the point
 * from where letting go does it. Screen readers have the same actions on the toolbar.
 */
@Composable
private fun Swipeable(
    post: PostUi,
    actions: PostActions,
    display: PostDisplay,
    shape: Shape,
    modifier: Modifier,
    content: @Composable (Modifier) -> Unit
) {
    val left = display.swipeLeft.takeIf { it.allowed(post, actions) }
    val right = display.swipeRight.takeIf { it.allowed(post, actions) }
    var offset by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val threshold = with(density) { SWIPE_THRESHOLD.toPx() }
    val limit = with(density) { SWIPE_LIMIT.toPx() }
    val haptics = LocalHapticFeedback.current
    val draggable = rememberDraggableState { delta ->
        offset = (offset + delta).coerceIn(if (left != null) -limit else 0f, if (right != null) limit else 0f)
        val past = abs(offset) >= threshold
        if (past != armed) {
            armed = past
            if (past) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
        }
    }
    val direction by remember { derivedStateOf { sign(offset) } }
    Box(modifier) {
        val shown = when {
            direction < 0 -> left
            direction > 0 -> right
            else -> null
        }
        if (shown != null) {
            Surface(Modifier.matchParentSize(), shape = shape, color = MaterialTheme.colorScheme.secondaryContainer) {
                Box(
                    Modifier.padding(horizontal = 24.dp),
                    contentAlignment = if (direction < 0) {
                        AbsoluteAlignment.CenterRight
                    } else {
                        AbsoluteAlignment.CenterLeft
                    }
                ) {
                    Icon(
                        painterResource(shown.icon(post)),
                        contentDescription = null,
                        Modifier.graphicsLayer {
                            val progress = (abs(offset) / threshold).coerceAtMost(1f)
                            alpha = progress
                            scaleX = SMALLEST_ICON + (1 - SMALLEST_ICON) * progress
                            scaleY = scaleX
                        }
                    )
                }
            }
        }
        content(
            Modifier
                .absoluteOffset { IntOffset(offset.roundToInt(), 0) }
                .draggable(
                    draggable,
                    Orientation.Horizontal,
                    enabled = left != null || right != null,
                    onDragStopped = {
                        val action = if (offset < 0) left else right
                        if (armed) action?.perform(post, actions)
                        armed = false
                        animate(offset, 0f) { value, _ -> offset = value }
                    }
                )
        )
    }
}

private fun GestureAction.icon(post: PostUi): Int = when (this) {
    GestureAction.None, GestureAction.Reply -> TrombaIcons.Reply
    GestureAction.Quote -> TrombaIcons.Quote
    GestureAction.Boost -> TrombaIcons.Repeat
    GestureAction.Favourite -> if (post.favourited) TrombaIcons.Star else TrombaIcons.StarFilled
    GestureAction.Bookmark -> if (post.bookmarked) TrombaIcons.Bookmark else TrombaIcons.BookmarkFilled
}

private val SWIPE_THRESHOLD = 96.dp
private val SWIPE_LIMIT = 160.dp
private const val SMALLEST_ICON = 0.6f

/** @param compact for a quoted post: smaller author, and no counts. */
@Composable
internal fun PostBody(
    post: PostUi,
    rowKey: String,
    actions: PostActions,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    focused: Boolean = false
) {
    if (post.filteredBy != null) {
        var revealed by rememberSaveable { mutableStateOf(false) }
        if (!revealed) {
            FilterNotice(post.filteredBy, onReveal = { revealed = true }, modifier)
            return
        }
    }
    val display = LocalPostDisplay.current
    var expanded by rememberSaveable { mutableStateOf(post.contentWarning == null || display.expandSpoilers) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AuthorRow(post, compact, display.autoplay, onAvatarClick = { actions.openProfile(post.author.id) })
        if (post.contentWarning != null) {
            RichText(post.contentWarning, style = display.scale(MaterialTheme.typography.titleMediumEmphasized))
            FilledTonalButton(onClick = { expanded = !expanded }) {
                Text(stringResource(if (expanded) R.string.post_hide_content else R.string.post_show_content))
            }
        }
        AnimatedVisibility(expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!post.body.isEmpty) {
                    if (focused) {
                        SelectionContainer {
                            RichText(post.body, style = display.scale(MaterialTheme.typography.bodyLargeEmphasized))
                        }
                    } else {
                        RichText(
                            post.body,
                            style = display.scale(
                                if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge
                            )
                        )
                    }
                }
                if (post.media.isNotEmpty()) {
                    val hidden = display.hidesMedia(post)
                    MediaGrid(post.media, hidden, rowKey, { index, key ->
                        actions.openMedia(post.id, index, key)
                    }, sensitive = post.mediaHidden)
                    // A description would give away what a covered picture shows.
                    if (display.showDescriptions && !hidden) MediaDescriptions(post.media)
                }
                post.poll?.let { poll ->
                    // A quoted poll is only a preview. Voting happens on the post itself.
                    if (poll.canVote && !compact) {
                        PollVoting(poll, onVote = { actions.vote(post.id, poll.id, it) })
                    } else {
                        PollResults(poll)
                    }
                }
                post.quote?.let { QuotedPost(it, rowKey, actions) }
                post.card?.let { LinkCard(it) }
            }
        }
        if (!compact) {
            if (post.reactions.isNotEmpty()) Reactions(post.reactions, all = focused)
            PostToolbar(post, actions)
        }
    }
}

@Composable
private fun FilterNotice(filters: String, onReveal: () -> Unit, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Icon(painterResource(TrombaIcons.Filter), contentDescription = null, Modifier.size(20.dp), tint = color)
        Text(
            stringResource(R.string.post_filtered, filters),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = color
        )
        TextButton(onClick = onReveal) { Text(stringResource(R.string.post_filtered_show)) }
    }
}

@Composable
private fun BoostedBy(name: RichText) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(TrombaIcons.Repeat), contentDescription = null, Modifier.size(16.dp), tint = color)
        Text(
            stringResource(R.string.post_boosted_by, name.text.text),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AuthorRow(post: PostUi, compact: Boolean, animate: Boolean, onAvatarClick: () -> Unit) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (compact) {
            // Too small to be a target of its own, so a tap opens the quoted post like anywhere else on it.
            Avatar(post.author.avatar(animate), 32.dp)
        } else {
            val description = stringResource(R.string.author_open_profile, post.author.name.text.text)
            Avatar(
                post.author.avatar(animate),
                48.dp,
                Modifier
                    .clip(MaterialTheme.shapes.full)
                    .clickable(role = Role.Button, onClick = onAvatarClick)
                    .semantics { contentDescription = description }
            )
        }
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                RichText(
                    post.author.name,
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    maxLines = 1
                )
                if (post.author.bot) SmallIcon(TrombaIcons.Bot, stringResource(R.string.author_bot), secondary)
            }
            Text(
                "@${post.author.handle}",
                style = MaterialTheme.typography.bodySmall,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(post.createdAt.relative(), style = MaterialTheme.typography.labelMedium, color = secondary)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (post.edited) {
                    Text(
                        stringResource(R.string.post_edited),
                        style = MaterialTheme.typography.labelSmall,
                        color = secondary
                    )
                }
                VisibilityIcon(post.visibility, secondary)
            }
        }
    }
}

@Composable
private fun VisibilityIcon(visibility: Visibility, tint: Color) {
    when (visibility) {
        Visibility.Public -> Unit
        Visibility.Unlisted -> SmallIcon(TrombaIcons.Unlisted, stringResource(R.string.visibility_unlisted), tint)
        Visibility.Followers -> SmallIcon(TrombaIcons.Lock, stringResource(R.string.visibility_followers), tint)
        Visibility.Direct -> SmallIcon(TrombaIcons.Direct, stringResource(R.string.visibility_direct), tint)
    }
}

@Composable
private fun SmallIcon(icon: Int, description: String, tint: Color) {
    Icon(painterResource(icon), description, Modifier.size(16.dp), tint = tint)
}

@Composable
fun Avatar(url: String?, size: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(MaterialTheme.shapes.full)) {
        Surface(Modifier.matchParentSize(), color = MaterialTheme.colorScheme.surfaceContainerHighest) {}
        AsyncImage(url, contentDescription = null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
    }
}
