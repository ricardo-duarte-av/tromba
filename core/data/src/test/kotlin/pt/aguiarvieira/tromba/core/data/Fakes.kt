package pt.aguiarvieira.tromba.core.data

import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.Capabilities
import pt.aguiarvieira.tromba.backend.api.Credentials
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.backend.api.LoginProvider
import pt.aguiarvieira.tromba.backend.api.PendingLogin
import pt.aguiarvieira.tromba.backend.api.PushSubscription
import pt.aguiarvieira.tromba.backend.api.Upload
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
import pt.aguiarvieira.tromba.core.model.Profile
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Relationship
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.Report
import pt.aguiarvieira.tromba.core.model.SearchKind
import pt.aguiarvieira.tromba.core.model.SearchResults
import pt.aguiarvieira.tromba.core.model.ServerAddress
import pt.aguiarvieira.tromba.core.model.ServerHost
import pt.aguiarvieira.tromba.core.model.ServerRule
import pt.aguiarvieira.tromba.core.model.TimelineItem
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.model.Visibility

internal fun author(name: String) = Author(ProfileId(name), "$name@home.test", name, avatarUrl = null)

internal fun item(id: String) = TimelineItem(
    PostId(id),
    Post(PostId(id), url = null, author = author("ana"), createdAt = Instant.fromEpochSeconds(0))
)

/** The callback URL is simply the name of the person signing in. */
internal class FakeLogin : LoginProvider {
    val revoked = mutableListOf<String>()

    /** What the latest sign-in was told about other accounts. */
    var signedInTo = emptySet<ServerHost>()

    var administration = false

    override suspend fun begin(
        address: ServerAddress,
        redirectUri: String,
        signedInTo: Set<ServerHost>,
        administration: Boolean
    ): PendingLogin {
        this.signedInTo = signedInTo
        this.administration = administration
        return PendingLogin(address.domain, "https://${address.domain}/authorize", mapOf("secret" to "s"))
    }

    override suspend fun complete(pending: PendingLogin, callbackUrl: String) =
        Credentials(pending.host, pending.host.value, accessToken = callbackUrl)

    override suspend fun revoke(credentials: Credentials) {
        revoked += credentials.accessToken
    }
}

internal class FakeBackend(private val name: String) : FediverseBackend {
    val pages = ArrayDeque<Page<TimelineItem>>()

    override suspend fun capabilities() = Capabilities(localTimeline = true, federatedTimeline = false)

    override suspend fun ownProfile() = Profile(author(name), null, null, "", emptyList(), 0, 0, 0)

    override suspend fun profile(id: ProfileId): Profile = error("not used")

    override suspend fun timeline(source: TimelineSource, cursor: Cursor?) = pages.removeFirst()

    override suspend fun thread(id: PostId): PostThread = error("not used")

    val calls = mutableListOf<String>()

    /** Makes the next action wait for a decision: whether the server accepts it. */
    var verdict: CompletableDeferred<Boolean>? = null

    private suspend fun act(call: String) {
        calls += call
        if (verdict?.await() == false) throw BackendException.Rejected()
    }

    override suspend fun upload(file: Upload): String = error("not used")

    override suspend fun publish(post: NewPost, attemptKey: String): Post {
        act("publish")
        return item("new").post.copy(replyToId = post.replyTo)
    }

    override suspend fun source(id: PostId): PostSource = error("not used")

    override suspend fun edit(id: PostId, post: NewPost): Post {
        act("edit ${id.value}")
        return item(id.value).post.copy(contentHtml = post.text)
    }

    override suspend fun delete(id: PostId) = act("delete ${id.value}")

    override suspend fun mark(id: PostId, mark: PostMark, on: Boolean) = act("$mark ${id.value} $on")

    override suspend fun vote(pollId: String, choices: List<Int>): Poll = error("not used")

    override suspend fun relationship(id: ProfileId) = Relationship()

    override suspend fun change(id: ProfileId, change: RelationshipChange, on: Boolean): Relationship {
        act("$change ${id.value} $on")
        return Relationship(muting = change == RelationshipChange.Mute && on)
    }

    override suspend fun report(report: Report) = act("report")

    var notifications = Page(emptyList<NotificationGroup>(), next = null)
    var unread = 0

    override suspend fun notifications(mentionsOnly: Boolean, cursor: Cursor?) = notifications

    override suspend fun unreadNotifications(mentionsOnly: Boolean) = unread

    override suspend fun markNotificationsRead(newestId: String) = act("read $newestId")

    var canPush = true

    override suspend fun pushTo(subscription: PushSubscription?): Boolean {
        act("push ${subscription?.endpoint}")
        return canPush
    }

    override suspend fun answerFollowRequest(from: ProfileId, accept: Boolean): Relationship {
        act("answer ${from.value} $accept")
        return Relationship(followedBy = accept)
    }

    override suspend fun search(query: String, resolve: Boolean) = SearchResults(emptyList(), emptyList(), emptyList())

    override suspend fun searchMore(query: String, kind: SearchKind, skip: Int) = search(query, resolve = false)

    override suspend fun rules() = emptyList<ServerRule>()

    override suspend fun suggestedPeople() = listOf(author("rui"))

    override suspend fun trendingHashtags() = listOf(Hashtag("caturday", recentPeople = 12))

    override suspend fun trendingLinks() = emptyList<LinkCard>()

    override suspend fun followedHashtags() = emptyList<Hashtag>()

    override suspend fun hashtag(name: String) = Hashtag(name)

    override suspend fun followHashtag(name: String, on: Boolean) = Unit

    private var lists = emptyList<PersonList>()
    private var listed = emptySet<ProfileId>()

    override suspend fun lists() = lists

    override suspend fun listsWith(person: ProfileId) = if (person in listed) lists else emptyList()

    override suspend fun saveList(id: String?, title: String, exclusive: Boolean) =
        PersonList(id ?: "1", title, exclusive).also { lists = listOf(it) }

    override suspend fun deleteList(id: String) {
        lists = emptyList()
    }

    override suspend fun listMembers(id: String) = listOf(author("rui")).filter { it.id in listed }

    override suspend fun setListed(id: String, person: ProfileId, on: Boolean) {
        listed = if (on) listed + person else listed - person
    }

    override suspend fun filters(): List<Filter> = error("not used")

    override suspend fun saveFilter(filter: Filter, previous: Filter?) = error("not used")

    override suspend fun deleteFilter(id: String) = error("not used")

    override suspend fun savePostingDefaults(visibility: Visibility, language: String?) = error("not used")
}

internal object FakeSecretBox : SecretBox {
    override fun seal(plain: ByteArray) = plain.reversedArray()

    override fun open(sealed: ByteArray) = sealed.reversedArray()
}
