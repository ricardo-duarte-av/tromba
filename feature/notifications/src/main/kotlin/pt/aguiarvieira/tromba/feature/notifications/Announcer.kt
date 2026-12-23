package pt.aguiarvieira.tromba.feature.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import androidx.annotation.StringRes
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.transformations
import coil3.toBitmap
import coil3.transform.CircleCropTransformation
import pt.aguiarvieira.tromba.core.data.Account
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.model.NotificationGroup
import pt.aguiarvieira.tromba.core.model.NotificationKind
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.filtersIn
import pt.aguiarvieira.tromba.core.ui.toUi

/** Android's own notifications. Each kind has a channel, so the reader can silence it in the system settings. */
internal class Announcer(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** A group that has grown replaces what was shown for it. @param nameAccount when there are several. */
    suspend fun show(account: Account, groups: List<NotificationGroup>, nameAccount: Boolean) {
        createChannels()
        // Oldest first, so that the newest ends up on top.
        groups.asReversed().forEach { group ->
            val filters = group.post?.filtersIn(FilterContext.Notifications, account.profileId).orEmpty()
            if (filters.any { it.action == FilterAction.Hide }) return@forEach
            val person = group.people.firstOrNull()
            val tag = tag(account.key) + group.key
            val post = group.post?.takeIf { filters.isEmpty() }?.toUi()
            val text = (post?.contentWarning ?: post?.body)?.text?.text
            val target = NotificationTarget(
                account = account.key,
                post = group.post?.id,
                person = person?.id?.takeIf { group.kind == NotificationKind.Follow && group.count == 1 }
            )
            val notification = Notification.Builder(context, group.kind.channel.name)
                .setSmallIcon(TrombaIcons.NotificationsFilled)
                .setLargeIcon(person?.avatarUrl?.let { picture(it) }?.let(Icon::createWithBitmap))
                .setContentTitle(
                    context.resources.notificationTitle(
                        group.kind,
                        person?.toUi()?.name?.text?.text,
                        group.count,
                        ownPost = group.post?.author?.id == account.profileId
                    )
                )
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setSubText(account.handle.takeIf { nameAccount })
                .setWhen(group.at.toEpochMilliseconds())
                .setShowWhen(true)
                .setAutoCancel(true)
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        0,
                        target.intent(context).setIdentifier(tag),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                    )
                )
                .build()
            manager.notify(tag, ID, notification)
        }
    }

    /** For when the reader has seen them in the app, or signed out. */
    fun clear(account: String) = manager.activeNotifications
        .filter { it.tag?.startsWith(tag(account)) == true }
        .forEach { manager.cancel(it.tag, it.id) }

    fun createChannels() = manager.createNotificationChannels(
        Channel.entries.map {
            NotificationChannel(it.name, context.getString(it.label), NotificationManager.IMPORTANCE_DEFAULT)
        }
    )

    private fun tag(account: String) = "$account/"

    private suspend fun picture(url: String): Bitmap? {
        val size = context.resources.getDimensionPixelSize(android.R.dimen.notification_large_icon_width)
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(size)
            .allowHardware(false)
            .transformations(CircleCropTransformation())
            .build()
        return SingletonImageLoader.get(context).execute(request).image?.toBitmap()
    }

    private companion object {
        const val ID = 1
    }
}

/** The names are stored by Android: renaming one loses the reader's settings for it. */
private enum class Channel(@param:StringRes val label: Int) {
    Mentions(R.string.channel_mentions),
    Followers(R.string.channel_followers),
    Boosts(R.string.channel_boosts),
    Favourites(R.string.channel_favourites),
    Posts(R.string.channel_posts),
    Polls(R.string.channel_polls),
    Edits(R.string.channel_edits),
    Moderation(R.string.channel_moderation)
}

private val NotificationKind.channel
    get() = when (this) {
        NotificationKind.Mention, NotificationKind.Quote -> Channel.Mentions
        NotificationKind.Follow, NotificationKind.FollowRequest -> Channel.Followers
        NotificationKind.Boost -> Channel.Boosts
        NotificationKind.Favourite -> Channel.Favourites
        NotificationKind.NewPost -> Channel.Posts
        NotificationKind.PollEnded -> Channel.Polls
        NotificationKind.BoostedPostEdited, NotificationKind.QuotedPostEdited -> Channel.Edits
        NotificationKind.LostRelationships, NotificationKind.ModerationWarning -> Channel.Moderation
        NotificationKind.SignUp, NotificationKind.Report -> Channel.Moderation
    }

/** What to open for a tapped notification. With neither a post nor a person, the list of notifications. */
data class NotificationTarget(val account: String, val post: PostId? = null, val person: ProfileId? = null) {
    /** Starts the app's launcher activity. */
    fun intent(context: Context): Intent = Intent(ACTION)
        .setComponent(context.packageManager.getLaunchIntentForPackage(context.packageName)?.component)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        .putExtra(ACCOUNT, account)
        .putExtra(POST, post?.value)
        .putExtra(PERSON, person?.value)

    companion object {
        private const val ACTION = "pt.aguiarvieira.tromba.OPEN_NOTIFICATION"
        private const val ACCOUNT = "account"
        private const val POST = "post"
        private const val PERSON = "person"
        private val ID = Regex("[A-Za-z0-9_-]+")

        /** Other apps can start that activity too, so IDs are only taken if they cannot change a request's path. */
        fun from(intent: Intent): NotificationTarget? {
            if (intent.action != ACTION) return null
            fun id(name: String) = intent.getStringExtra(name)?.takeIf(ID::matches)
            return NotificationTarget(
                account = intent.getStringExtra(ACCOUNT) ?: return null,
                post = id(POST)?.let(::PostId),
                person = id(PERSON)?.let(::ProfileId)
            )
        }
    }
}
