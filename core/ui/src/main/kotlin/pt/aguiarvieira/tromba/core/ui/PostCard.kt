package pt.aguiarvieira.tromba.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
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
    } else {
        Surface({ actions.openPost(post.id) }, modifier.fillMaxWidth(), shape = shape, content = content)
    }
}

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
    var expanded by rememberSaveable { mutableStateOf(post.contentWarning == null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AuthorRow(post, compact, onAvatarClick = { actions.openProfile(post.author.id) })
        if (post.contentWarning != null) {
            RichText(post.contentWarning, style = MaterialTheme.typography.titleMediumEmphasized)
            FilledTonalButton(onClick = { expanded = !expanded }) {
                Text(stringResource(if (expanded) R.string.post_hide_content else R.string.post_show_content))
            }
        }
        AnimatedVisibility(expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!post.body.isEmpty) {
                    if (focused) {
                        SelectionContainer { RichText(post.body, style = MaterialTheme.typography.bodyLargeEmphasized) }
                    } else {
                        RichText(
                            post.body,
                            style = if (compact) {
                                MaterialTheme.typography.bodyMedium
                            } else {
                                MaterialTheme.typography.bodyLarge
                            }
                        )
                    }
                }
                if (post.media.isNotEmpty()) {
                    MediaGrid(post.media, post.mediaHidden, rowKey, { index, key ->
                        actions.openMedia(post.id, index, key)
                    })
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
private fun AuthorRow(post: PostUi, compact: Boolean, onAvatarClick: () -> Unit) {
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (compact) {
            // Too small to be a target of its own, so a tap opens the quoted post like anywhere else on it.
            Avatar(post.author.avatarUrl, 32.dp)
        } else {
            val description = stringResource(R.string.author_open_profile, post.author.name.text.text)
            Avatar(
                post.author.avatarUrl,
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
