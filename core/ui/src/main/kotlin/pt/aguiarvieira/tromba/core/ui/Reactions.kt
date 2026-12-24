package pt.aguiarvieira.tromba.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.decode.BitmapFactoryDecoder
import coil3.request.ImageRequest

/**
 * How people answered with emojis. Only to look at, so it does not look like buttons.
 *
 * @param all shows every one. Popular posts have dozens, too many for a list.
 */
@Composable
internal fun Reactions(reactions: List<ReactionUi>, all: Boolean, modifier: Modifier = Modifier) {
    val shown = if (all) reactions else reactions.take(MAX_REACTIONS)
    val spoken = reactions.map { reaction ->
        val text = if (reaction.own) R.string.post_reaction_own else R.string.post_reaction
        stringResource(text, reaction.emoji, reaction.count)
    }.joinToString()
    val description = stringResource(R.string.post_reactions, spoken)
    FlowRow(
        modifier.clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        shown.forEach { Reaction(it) }
        if (shown.size < reactions.size) {
            Text(
                "+${reactions.size - shown.size}",
                Modifier.align(Alignment.CenterVertically).padding(horizontal = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Reaction(reaction: ReactionUi) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (reaction.own) colors.secondaryContainer else colors.surfaceContainerHigh,
        contentColor = if (reaction.own) colors.onSecondaryContainer else colors.onSurfaceVariant
    ) {
        Row(
            Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (reaction.imageUrl == null) {
                Text(
                    reaction.emoji,
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                AsyncImage(stillImage(reaction.imageUrl), contentDescription = null, Modifier.size(20.dp))
            }
            Text(reaction.count, style = MaterialTheme.typography.labelLarge, color = LocalContentColor.current)
        }
    }
}

/** Emojis stay still even where the server only has a moving image: a list can hold hundreds of them. */
@Composable
internal fun stillImage(url: String): ImageRequest {
    val context = LocalContext.current
    return remember(context, url) { ImageRequest.Builder(context).data(url).decoderFactory(STILL).build() }
}

private val STILL = BitmapFactoryDecoder.Factory()

private const val MAX_REACTIONS = 12
