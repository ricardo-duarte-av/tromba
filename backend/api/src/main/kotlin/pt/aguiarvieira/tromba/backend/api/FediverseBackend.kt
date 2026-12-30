package pt.aguiarvieira.tromba.backend.api

import java.io.InputStream
import kotlinx.serialization.Serializable
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Filter
import pt.aguiarvieira.tromba.core.model.Hashtag
import pt.aguiarvieira.tromba.core.model.LinkCard
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.NotificationGroup
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.PersonList
import pt.aguiarvieira.tromba.core.model.Poll
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.PostSource
import pt.aguiarvieira.tromba.core.model.PostThread
import pt.aguiarvieira.tromba.core.model.PostingRules
import pt.aguiarvieira.tromba.core.model.Profile
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.ReadingDefaults
import pt.aguiarvieira.tromba.core.model.Relationship
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.Report
import pt.aguiarvieira.tromba.core.model.SearchKind
import pt.aguiarvieira.tromba.core.model.SearchResults
import pt.aguiarvieira.tromba.core.model.ServerAddress
import pt.aguiarvieira.tromba.core.model.ServerHost
import pt.aguiarvieira.tromba.core.model.ServerRule
import pt.aguiarvieira.tromba.core.model.StaffPermission
import pt.aguiarvieira.tromba.core.model.TimelineItem
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.model.Visibility

/** One signed-in account on one server. Every call throws [BackendException] and nothing else, besides cancellation. */
public interface FediverseBackend {
    public suspend fun capabilities(): Capabilities

    public suspend fun ownProfile(): Profile

    public suspend fun profile(id: ProfileId): Profile

    /** @param cursor null for the newest page, otherwise [Page.next] of an earlier one. */
    public suspend fun timeline(source: TimelineSource, cursor: Cursor? = null): Page<TimelineItem>

    public suspend fun thread(id: PostId): PostThread

    /** Sends a file for a post to come, and waits until the server has processed it. @return its ID there. */
    public suspend fun upload(file: Upload): String

    /** @param attemptKey the same for every attempt at one post, so that trying again never posts it twice. */
    public suspend fun publish(post: NewPost, attemptKey: String): Post

    public suspend fun source(id: PostId): PostSource

    /**
     * Replaces everything in a post but its visibility and what it answers or quotes. A poll left out is deleted, and one
     * with other options loses its votes.
     */
    public suspend fun edit(id: PostId, post: NewPost): Post

    public suspend fun delete(id: PostId)

    public suspend fun mark(id: PostId, mark: PostMark, on: Boolean)

    /** @param choices indices into [Poll.options]. */
    public suspend fun vote(pollId: String, choices: List<Int>): Poll

    public suspend fun relationship(id: ProfileId): Relationship

    public suspend fun change(id: ProfileId, change: RelationshipChange, on: Boolean): Relationship

    public suspend fun report(report: Report)

    /** The rules of the reader's own server. */
    public suspend fun rules(): List<ServerRule>

    /** Newest first. */
    public suspend fun notifications(mentionsOnly: Boolean, cursor: Cursor? = null): Page<NotificationGroup>

    /**
     * How many groups the reader has not seen yet, on any device. Null if the server cannot tell. Servers stop counting
     * at some point.
     */
    public suspend fun unreadNotifications(mentionsOnly: Boolean): Int?

    /** @param newestId from [NotificationGroup.newestId]. Everything up to it counts as read from now on. */
    public suspend fun markNotificationsRead(newestId: String)

    /**
     * Replaces the subscription of this sign-in, or ends it when [subscription] is null.
     *
     * @return whether pushes will come. Some servers accept a subscription without being set up to push.
     */
    public suspend fun pushTo(subscription: PushSubscription?): Boolean

    public suspend fun answerFollowRequest(from: ProfileId, accept: Boolean): Relationship

    /** @param resolve also asks other servers, for a full handle or the address of a post. */
    public suspend fun search(query: String, resolve: Boolean): SearchResults

    /** Goes on with one kind of result. @param skip how many of them there were already. */
    public suspend fun searchMore(query: String, kind: SearchKind, skip: Int): SearchResults

    /** People the reader may want to follow. */
    public suspend fun suggestedPeople(): List<Author>

    /** Empty when the server has no trends, as are [trendingLinks] and [followedHashtags]. */
    public suspend fun trendingHashtags(): List<Hashtag>

    public suspend fun trendingLinks(): List<LinkCard>

    public suspend fun followedHashtags(): List<Hashtag>

    public suspend fun hashtag(name: String): Hashtag

    public suspend fun followHashtag(name: String, on: Boolean)

    public suspend fun lists(): List<PersonList>

    public suspend fun listsWith(person: ProfileId): List<PersonList>

    /** @param id null to add a list. */
    public suspend fun saveList(id: String?, title: String, exclusive: Boolean): PersonList

    public suspend fun deleteList(id: String)

    public suspend fun listMembers(id: String): List<Author>

    /** The reader has to follow [person]. */
    public suspend fun setListed(id: String, person: ProfileId, on: Boolean)

    public suspend fun filters(): List<Filter>

    /** @param previous the filter being changed, or null to add one. */
    public suspend fun saveFilter(filter: Filter, previous: Filter?)

    public suspend fun deleteFilter(id: String)

    /**
     * Changes what new posts get when they do not say, in the reader's account settings. Read them back from
     * [Capabilities.posting].
     *
     * @param language an ISO 639 code, or null to leave it as it is.
     */
    public suspend fun savePostingDefaults(visibility: Visibility, language: String?)

    /** Null when the server lets apps change nothing more of the reader's account. */
    public val accountManagement: AccountManagement? get() = null

    /** Null when the server has no administration for apps. Shown only to staff: see [Capabilities.staff]. */
    public val administration: ServerAdministration? get() = null

    /** The address of [page] on the server's website, or null when it has no such page. */
    public fun webPage(page: WebPage): String? = null
}

/** What the server can do. UI must ask this instead of looking at server software or version. */
@Serializable
public data class Capabilities(
    val localTimeline: Boolean,
    val federatedTimeline: Boolean,
    /** Whether the server keeps filters. */
    val filters: Boolean = true,
    /** Whether filters can hide just the media of a post. */
    val blurFilters: Boolean = false,
    /** The key the server signs its pushes with (VAPID), when it says. */
    val pushKey: String? = null,
    val posting: PostingRules = PostingRules(),
    /** How the reader's account says to show posts. */
    val reading: ReadingDefaults = ReadingDefaults(),
    /** What the reader's role allows. Empty for everyone but moderators and administrators. */
    val staff: Set<StaffPermission> = emptySet(),
    /** Whether this sign-in may use [FediverseBackend.administration]. Staff have to allow it when signing in. */
    val administration: Boolean = false,
    /** Whether the reader's role lets them invite people. */
    val invites: Boolean = false
)

/** Where a server sends Web Push messages. The keys are URL-safe Base64. */
public data class PushSubscription(val endpoint: String, val publicKey: String, val auth: String)

/** @property size in bytes, when known. @property onDone to call when the file is no longer needed. */
public class Upload(
    public val name: String,
    public val mimeType: String,
    public val size: Long?,
    public val onDone: () -> Unit = {},
    public val open: () -> InputStream
)

/** Signs in through the server's own web page, so the app never sees a password. */
public interface LoginProvider {
    /**
     * Prepares sign-in, following delegation from the entered domain to the host that runs the server. Open [PendingLogin.authorizeUrl] in a browser and keep the result until it calls back.
     *
     * @param signedInTo servers that already have an account in the app. Their page has to ask who is signing in,
     *   because the browser still knows the previous account and would sign that one in again.
     * @param administration also asks for permission to moderate and administer, for staff.
     */
    public suspend fun begin(
        address: ServerAddress,
        redirectUri: String,
        signedInTo: Set<ServerHost> = emptySet(),
        administration: Boolean = false
    ): PendingLogin

    public suspend fun complete(pending: PendingLogin, callbackUrl: String): Credentials

    /** Makes the server forget the token. */
    public suspend fun revoke(credentials: Credentials)
}

/** @property secrets private to the provider. Contains credentials: store encrypted, never log. */
@Serializable
public class PendingLogin(
    public val host: ServerHost,
    public val authorizeUrl: String,
    public val secrets: Map<String, String>
)

/**
 * Deliberately not a data class, so that logging one cannot print the token.
 *
 * @property handleDomain the part after the `@` in local handles. Often differs from [host].
 * @property secrets private to the provider that issued them.
 */
@Serializable
public class Credentials(
    public val host: ServerHost,
    public val handleDomain: String,
    public val accessToken: String,
    public val secrets: Map<String, String> = emptyMap()
)

public fun interface BackendFactory {
    public fun create(credentials: Credentials): FediverseBackend
}

public sealed class BackendException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** No usable connection to the server. */
    public class Offline(cause: Throwable) : BackendException("Could not reach the server", cause)

    /** The token was revoked or has expired: the account has to sign in again. */
    public class SignedOut : BackendException("The server no longer accepts this sign-in")

    public class NotFound : BackendException("Not found")

    public class RateLimited : BackendException("Too many requests")

    /** The server understood and said no: not allowed, or not valid. */
    public class Rejected : BackendException("The server refused")

    /** The person declined, or the answer did not belong to this sign-in. */
    public class LoginRejected(reason: String) : BackendException(reason)

    /** Nothing this app can talk to. [software] is null when no fediverse server was found at all. */
    public class UnsupportedServer(public val software: String?) :
        BackendException("Unsupported server software: $software")

    public class Unexpected(message: String, cause: Throwable? = null) : BackendException(message, cause)
}
