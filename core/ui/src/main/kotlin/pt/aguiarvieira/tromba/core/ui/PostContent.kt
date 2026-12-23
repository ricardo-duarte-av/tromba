package pt.aguiarvieira.tromba.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons

@Composable
internal fun PollResults(poll: PollUi, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        poll.options.forEach { PollOption(it) }
        PollStatus(poll)
    }
}

/** One choice, or several where the poll allows it. */
@Composable
internal fun PollVoting(poll: PollUi, onVote: (List<Int>) -> Unit, modifier: Modifier = Modifier) {
    var chosen by rememberSaveable(poll.id) { mutableStateOf(emptyList<Int>()) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(if (poll.multiple) Modifier else Modifier.selectableGroup()) {
            poll.options.forEachIndexed { index, option ->
                val selected = index in chosen
                val target = if (poll.multiple) {
                    Modifier.toggleable(selected, role = Role.Checkbox) {
                        chosen = if (it) chosen + index else chosen - index
                    }
                } else {
                    Modifier.selectable(selected, role = Role.RadioButton) { chosen = listOf(index) }
                }
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).then(target).heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (poll.multiple) {
                        Checkbox(selected, onCheckedChange = null)
                    } else {
                        RadioButton(selected, onClick = null)
                    }
                    RichText(option.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        FilledTonalButton(onClick = { onVote(chosen) }, enabled = chosen.isNotEmpty()) {
            Text(stringResource(R.string.poll_vote))
        }
        PollStatus(poll)
    }
}

@Composable
private fun PollStatus(poll: PollUi) {
    val votes = pluralStringResource(R.plurals.poll_votes, poll.votes, compactNumber(poll.votes))
    val status = when {
        poll.expired -> stringResource(R.string.poll_closed)
        poll.expiresAt != null -> stringResource(R.string.poll_ends, poll.expiresAt.relative())
        else -> null
    }
    Text(
        listOfNotNull(votes, status).joinToString(" · "),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PollOption(option: PollUi.Option) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .semantics(mergeDescendants = true) {}
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(option.share ?: 0f)
                .background(MaterialTheme.colorScheme.secondaryContainer)
        )
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RichText(option.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            if (option.own) {
                Icon(
                    painterResource(TrombaIcons.Check),
                    stringResource(R.string.poll_own_vote),
                    Modifier.size(18.dp)
                )
            }
            option.percent?.let { Text(it, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

@Composable
internal fun LinkCard(card: CardUi, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    OutlinedCard(
        onClick = { uriHandler.openUri(card.url) },
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large
    ) {
        val wide = (card.aspectRatio ?: 0f) >= WIDE_CARD
        if (card.imageUrl != null && wide) {
            AsyncImage(
                model = card.imageUrl,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().aspectRatio(WIDE_CARD_IMAGE),
                contentScale = ContentScale.Crop
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (card.imageUrl != null && !wide) {
                AsyncImage(
                    model = card.imageUrl,
                    contentDescription = null,
                    modifier = Modifier.size(80.dp),
                    contentScale = ContentScale.Crop
                )
            }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    card.provider,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    card.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun QuotedPost(quote: QuoteUi, rowKey: String, actions: PostActions, modifier: Modifier = Modifier) {
    when (quote) {
        is QuoteUi.Shown -> OutlinedCard(
            onClick = { actions.openPost(quote.post.id) },
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large
        ) {
            PostBody(quote.post, "$rowKey:quote", actions, Modifier.padding(12.dp), compact = true)
        }

        QuoteUi.Nested -> QuoteNotice(stringResource(R.string.post_quote_nested), modifier)

        QuoteUi.Pending -> QuoteNotice(stringResource(R.string.post_quote_pending), modifier)

        QuoteUi.Unavailable -> QuoteNotice(stringResource(R.string.post_quote_unavailable), modifier)
    }
}

@Composable
private fun QuoteNotice(text: String, modifier: Modifier) {
    OutlinedCard(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
        Text(
            text,
            Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private const val WIDE_CARD = 1.3f
private const val WIDE_CARD_IMAGE = 1.91f
