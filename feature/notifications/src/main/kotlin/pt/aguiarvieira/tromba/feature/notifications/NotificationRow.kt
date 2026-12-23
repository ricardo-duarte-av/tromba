@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.notifications

import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.NotificationKind
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.Avatar
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.PostCard
import pt.aguiarvieira.tromba.core.ui.RichText
import pt.aguiarvieira.tromba.core.ui.relative

/** Whether the post itself is the news, rather than something that happened to it. */
internal val NotificationKind.showsWholePost: Boolean
    get() = this == NotificationKind.Mention || this == NotificationKind.Quote || this == NotificationKind.NewPost

@Composable
internal fun NotificationRow(
    row: NotificationUi,
    index: Int,
    count: Int,
    actions: PostActions,
    answering: Boolean,
    onAnswer: (Boolean) -> Unit
) {
    val post = row.post
    if (row.kind.showsWholePost && post != null) {
        PostCard(post, "notification:${row.key}", index, count, actions) { Header(row) }
        return
    }
    val content = @Composable {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Header(row)
            if (row.kind != NotificationKind.LostRelationships && row.kind != NotificationKind.ModerationWarning) {
                People(row.people, actions)
            }
            // What a filter collapses can still be opened with a tap.
            if (post != null && post.filteredBy == null) {
                RichText(post.contentWarning ?: post.body, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
            }
            if (row.kind == NotificationKind.FollowRequest) Answer(enabled = !answering, onAnswer)
        }
    }
    val shape = ListItemDefaults.segmentedShapes(index, count).shape
    val person = row.people.singleOrNull()?.takeIf { row.count == 1 }
    when {
        post != null -> Surface({ actions.openPost(post.id) }, shape = shape, content = content)
        person != null -> Surface({ actions.openProfile(person.id) }, shape = shape, content = content)
        else -> Surface(shape = shape, content = content)
    }
}

@Composable
private fun Header(row: NotificationUi) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(row.kind.icon),
            contentDescription = null,
            Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(row.title(), Modifier.weight(1f), style = MaterialTheme.typography.titleSmallEmphasized)
        if (row.isNew) {
            val description = stringResource(R.string.notification_new)
            Badge(Modifier.semantics { contentDescription = description })
        }
        // A whole post says itself when it was written.
        if (!row.kind.showsWholePost) {
            Text(
                row.at.relative(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun People(people: List<AuthorUi>, actions: PostActions) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        people.forEach { person ->
            val description = stringResource(R.string.notification_open_profile, person.name.text.text)
            Avatar(
                person.avatarUrl,
                48.dp,
                Modifier
                    .clip(MaterialTheme.shapes.full)
                    .clickable(role = Role.Button) { actions.openProfile(person.id) }
                    .semantics { contentDescription = description }
            )
        }
    }
}

@Composable
private fun Answer(enabled: Boolean, onAnswer: (Boolean) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { onAnswer(true) }, shapes = ButtonDefaults.shapes(), enabled = enabled) {
            Text(stringResource(R.string.notification_accept))
        }
        OutlinedButton(onClick = { onAnswer(false) }, shapes = ButtonDefaults.shapes(), enabled = enabled) {
            Text(stringResource(R.string.notification_decline))
        }
    }
}

private val NotificationKind.icon
    get() = when (this) {
        NotificationKind.Mention -> TrombaIcons.Reply
        NotificationKind.Quote, NotificationKind.QuotedPostEdited -> TrombaIcons.Quote
        NotificationKind.Favourite -> TrombaIcons.StarFilled
        NotificationKind.Boost -> TrombaIcons.Repeat
        NotificationKind.Follow, NotificationKind.FollowRequest, NotificationKind.SignUp -> TrombaIcons.PersonAdd
        NotificationKind.NewPost -> TrombaIcons.NotificationsFilled
        NotificationKind.PollEnded -> TrombaIcons.Poll
        NotificationKind.BoostedPostEdited -> TrombaIcons.Edit
        NotificationKind.LostRelationships -> TrombaIcons.LinkOff
        NotificationKind.ModerationWarning -> TrombaIcons.Moderation
        NotificationKind.Report -> TrombaIcons.Report
    }

@Composable
private fun NotificationUi.title(): String {
    val name = people.firstOrNull()?.name?.text?.text ?: stringResource(R.string.notification_someone)

    @Composable
    fun grouped(@StringRes one: Int, @PluralsRes more: Int) = if (count > 1) {
        pluralStringResource(more, count - 1, name, count - 1)
    } else {
        stringResource(one, name)
    }
    return when (kind) {
        NotificationKind.Mention -> stringResource(R.string.notification_mention, name)

        NotificationKind.Quote -> stringResource(R.string.notification_quote, name)

        NotificationKind.NewPost -> stringResource(R.string.notification_new_post, name)

        NotificationKind.FollowRequest -> stringResource(R.string.notification_follow_request, name)

        NotificationKind.Favourite ->
            grouped(R.string.notification_favourite, R.plurals.notification_favourite_more)

        NotificationKind.Boost -> grouped(R.string.notification_boost, R.plurals.notification_boost_more)

        NotificationKind.Follow -> grouped(R.string.notification_follow, R.plurals.notification_follow_more)

        NotificationKind.SignUp -> grouped(R.string.notification_sign_up, R.plurals.notification_sign_up_more)

        // Mastodon names the author of the poll as the person.
        NotificationKind.PollEnded ->
            stringResource(if (ownPost) R.string.notification_own_poll else R.string.notification_poll)

        NotificationKind.BoostedPostEdited -> stringResource(R.string.notification_boosted_edited, name)

        NotificationKind.QuotedPostEdited -> stringResource(R.string.notification_quoted_edited, name)

        NotificationKind.LostRelationships -> stringResource(R.string.notification_lost)

        NotificationKind.ModerationWarning -> stringResource(R.string.notification_warning)

        NotificationKind.Report -> stringResource(R.string.notification_report, name)
    }
}
