@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.core.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.QuotePermission
import pt.aguiarvieira.tromba.core.model.Relationship

/** What the reader can do with a post. Wraps instead of squeezing when text is large. */
@Composable
internal fun PostToolbar(post: PostUi, actions: PostActions) {
    // The buttons have invisible margins. Shifting them lines the icons up with the text above.
    FlowRow(
        Modifier.fillMaxWidth().offset(x = (-12).dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        ReplyButton(post.replies, onClick = { actions.reply(post.id) })
        MarkButton(
            icon = TrombaIcons.Repeat,
            activeIcon = TrombaIcons.Repeat,
            description = stringResource(R.string.post_boost, post.boosts),
            on = post.boosted,
            count = post.boosts,
            enabled = post.canBoost(actions.reader),
            onChange = { actions.mark(post.id, PostMark.Boost, it) }
        )
        MarkButton(
            icon = TrombaIcons.Star,
            activeIcon = TrombaIcons.StarFilled,
            description = stringResource(R.string.post_favourite, post.favourites),
            on = post.favourited,
            count = post.favourites,
            onChange = { actions.mark(post.id, PostMark.Favourite, it) }
        )
        MarkButton(
            icon = TrombaIcons.Bookmark,
            activeIcon = TrombaIcons.BookmarkFilled,
            description = stringResource(R.string.post_bookmark),
            on = post.bookmarked,
            onChange = { actions.mark(post.id, PostMark.Bookmark, it) }
        )
        PostMenu(post, actions)
    }
}

@Composable
private fun PostMenu(post: PostUi, actions: PostActions) = PersonMenu(
    person = post.author,
    url = post.url,
    isReader = post.author.id == actions.reader,
    onMute = { actions.mute(post.author) },
    onBlock = { actions.block(post.author) },
    onReport = { actions.report(post.author, post.id) }
) { item ->
    when (post.quoting) {
        QuotePermission.Yes -> item(TrombaIcons.Quote, stringResource(R.string.menu_quote)) { actions.quote(post.id) }

        QuotePermission.AfterApproval ->
            item(TrombaIcons.Quote, stringResource(R.string.menu_quote_approval)) { actions.quote(post.id) }

        QuotePermission.No -> Unit
    }
    if (post.author.id == actions.reader) {
        if (post.canEdit) {
            item(TrombaIcons.Edit, stringResource(R.string.menu_edit)) { actions.edit(post.id) }
        }
        item(TrombaIcons.Delete, stringResource(R.string.menu_delete)) { actions.delete(post.id) }
    }
}

@Composable
private fun ReplyButton(count: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick) {
            Icon(painterResource(TrombaIcons.Reply), stringResource(R.string.post_reply, count), Modifier.size(20.dp))
        }
        Count(count, MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Silent for screen readers, because the button next to it says it already. */
@Composable
private fun Count(value: String, color: Color) {
    Text(value, Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge, color = color)
}

@Composable
private fun MarkButton(
    icon: Int,
    activeIcon: Int,
    description: String,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    count: String? = null,
    enabled: Boolean = true
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconToggleButton(
            checked = on,
            onCheckedChange = onChange,
            shapes = IconButtonDefaults.toggleableShapes(),
            enabled = enabled
        ) {
            Icon(painterResource(if (on) activeIcon else icon), description, Modifier.size(20.dp))
        }
        if (count != null) {
            Count(count, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The overflow menu of a post or a profile.
 *
 * @param relationship when known, offers to undo a mute or block.
 * @param extras further items, each with an icon, a label and what it does.
 */
@Composable
fun PersonMenu(
    person: AuthorUi,
    url: String?,
    isReader: Boolean,
    onMute: () -> Unit,
    onBlock: () -> Unit,
    onReport: () -> Unit,
    relationship: Relationship? = null,
    extras: (@Composable (item: @Composable (Int, String, () -> Unit) -> Unit) -> Unit)? = null
) {
    if (url == null && isReader && extras == null) return
    var open by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(TrombaIcons.More), stringResource(R.string.menu_more))
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            val item = @Composable { icon: Int, label: String, onClick: () -> Unit ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        open = false
                        onClick()
                    },
                    leadingIcon = { Icon(painterResource(icon), contentDescription = null) }
                )
            }
            extras?.invoke(item)
            if (url != null) {
                item(TrombaIcons.Share, stringResource(R.string.menu_share)) { context.share(url) }
                item(TrombaIcons.OpenInBrowser, stringResource(R.string.menu_open_browser)) {
                    uriHandler.openUri(browserLink(url))
                }
            }
            if (!isReader) {
                if (url != null) HorizontalDivider()
                val mute = if (relationship?.muting == true) R.string.menu_unmute else R.string.menu_mute
                val block = if (relationship?.blocking == true) R.string.menu_unblock else R.string.menu_block
                item(TrombaIcons.Mute, stringResource(mute, person.handle), onMute)
                item(TrombaIcons.Block, stringResource(block, person.handle), onBlock)
                item(TrombaIcons.Report, stringResource(R.string.menu_report), onReport)
            }
        }
    }
}

private fun Context.share(url: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    startActivity(Intent.createChooser(send, null))
}
