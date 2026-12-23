package pt.aguiarvieira.tromba.feature.notifications

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import pt.aguiarvieira.tromba.core.model.NotificationKind

/** @param name of the newest person. @param count how many people there are. */
internal fun Resources.notificationTitle(kind: NotificationKind, name: String?, count: Int, ownPost: Boolean): String {
    val who = name ?: getString(R.string.notification_someone)

    fun grouped(@StringRes one: Int, @PluralsRes more: Int) = if (count > 1) {
        getQuantityString(more, count - 1, who, count - 1)
    } else {
        getString(one, who)
    }
    return when (kind) {
        NotificationKind.Mention -> getString(R.string.notification_mention, who)

        NotificationKind.Quote -> getString(R.string.notification_quote, who)

        NotificationKind.NewPost -> getString(R.string.notification_new_post, who)

        NotificationKind.FollowRequest -> getString(R.string.notification_follow_request, who)

        NotificationKind.Favourite ->
            grouped(R.string.notification_favourite, R.plurals.notification_favourite_more)

        NotificationKind.Boost -> grouped(R.string.notification_boost, R.plurals.notification_boost_more)

        NotificationKind.Follow -> grouped(R.string.notification_follow, R.plurals.notification_follow_more)

        NotificationKind.SignUp -> grouped(R.string.notification_sign_up, R.plurals.notification_sign_up_more)

        // Mastodon names the author of the poll as the person.
        NotificationKind.PollEnded ->
            getString(if (ownPost) R.string.notification_own_poll else R.string.notification_poll)

        NotificationKind.BoostedPostEdited -> getString(R.string.notification_boosted_edited, who)

        NotificationKind.QuotedPostEdited -> getString(R.string.notification_quoted_edited, who)

        NotificationKind.LostRelationships -> getString(R.string.notification_lost)

        NotificationKind.ModerationWarning -> getString(R.string.notification_warning)

        NotificationKind.Report -> getString(R.string.notification_report, who)
    }
}
