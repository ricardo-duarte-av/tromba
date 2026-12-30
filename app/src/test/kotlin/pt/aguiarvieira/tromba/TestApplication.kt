package pt.aguiarvieira.tromba

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import org.koin.core.module.Module
import org.koin.dsl.module
import org.unifiedpush.android.connector.data.PublicKeySet
import org.unifiedpush.android.connector.keys.KeyManager
import pt.aguiarvieira.tromba.backend.api.BackendFactory
import pt.aguiarvieira.tromba.backend.api.Capabilities
import pt.aguiarvieira.tromba.backend.api.Credentials
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.backend.api.LoginProvider
import pt.aguiarvieira.tromba.backend.api.PendingLogin
import pt.aguiarvieira.tromba.backend.api.PushSubscription
import pt.aguiarvieira.tromba.backend.api.Upload
import pt.aguiarvieira.tromba.core.data.SecretBox
import pt.aguiarvieira.tromba.core.model.Attachment
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Filter
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.model.FilterMatch
import pt.aguiarvieira.tromba.core.model.Hashtag
import pt.aguiarvieira.tromba.core.model.LinkCard
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.NotificationGroup
import pt.aguiarvieira.tromba.core.model.NotificationKind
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
import pt.aguiarvieira.tromba.core.model.Quote
import pt.aguiarvieira.tromba.core.model.QuotePermission
import pt.aguiarvieira.tromba.core.model.Reaction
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
import pt.aguiarvieira.tromba.feature.notifications.BackgroundChecks

/** The app with two invented servers instead of the network. */
class TestApplication : TrombaApplication() {
    internal val home = FakeBackend()
    internal val second = SecondBackend()
    override val overrides = fakes(home, second)
}

/** Robolectric has no Android Keystore either. */
internal fun fakes(backend: FediverseBackend, second: FediverseBackend = SecondBackend()): List<Module> = listOf(
    module {
        single<LoginProvider> { FakeLogin }
        single<BackendFactory> { BackendFactory { if (it.host.value == SECOND_SERVER) second else backend } }
        single<SecretBox> { PlainSecretBox }
        single<BackgroundChecks> { NoChecks }
        single<KeyManager> { MemoryKeyManager() }
    }
)

/** Remembers which accounts have keys, without any keys. */
private class MemoryKeyManager : KeyManager {
    private val accounts = mutableSetOf<String>()

    override fun generate(instance: String) {
        accounts += instance
    }

    override fun exists(instance: String) = instance in accounts

    override fun delete(instance: String) {
        accounts -= instance
    }

    override fun getPublicKeySet(instance: String): PublicKeySet? = null

    override fun decrypt(instance: String, sealed: ByteArray): ByteArray? = null
}

private object NoChecks : BackgroundChecks {
    override fun schedule(every: Duration?) = Unit

    override fun now(account: String) = Unit

    override fun subscribe(account: String, subscription: PushSubscription) = Unit
}

private object PlainSecretBox : SecretBox {
    override fun seal(plain: ByteArray) = plain

    override fun open(sealed: ByteArray) = sealed
}

private object FakeLogin : LoginProvider {
    override suspend fun begin(
        address: ServerAddress,
        redirectUri: String,
        signedInTo: Set<ServerHost>,
        administration: Boolean
    ) = PendingLogin(address.domain, "https://${address.domain}/authorize", emptyMap())

    override suspend fun complete(pending: PendingLogin, callbackUrl: String) =
        Credentials(pending.host, pending.host.value, "token")

    override suspend fun revoke(credentials: Credentials) = Unit
}

internal const val SECOND_SERVER = "second.test"

/** Where the reader is called Rui, and only the local news is on. */
internal class SecondBackend : FakeBackend() {
    override suspend fun ownProfile() = profile(ProfileId("rui"))

    override suspend fun timeline(source: TimelineSource, cursor: Cursor?) =
        super.timeline(TimelineSource.Local, cursor)
}

internal open class FakeBackend : FediverseBackend {
    private val ana = Author(ProfileId("ana"), "ana@home.test", "Ana", avatarUrl = null)
    private val rui = Author(ProfileId("rui"), "rui@away.test", "Rui", avatarUrl = null, bot = true)

    private fun post(id: String, author: Author, html: String) = Post(
        id = PostId(id),
        url = "https://home.test/$id",
        author = author,
        createdAt = Clock.System.now() - 5.minutes,
        contentHtml = html,
        replies = 2,
        boosts = 1_234,
        favourites = 7
    )

    private val posts = listOf(
        TimelineItem(
            PostId("b"),
            post("1", rui, "<p>Boosted by a friend</p>").copy(
                quoting = QuotePermission.Yes,
                reactions = listOf(Reaction("🎉", null, 3), Reaction("nya", "https://home.test/nya.png", 1, own = true))
            ),
            ana
        ),
        TimelineItem(
            PostId("2"),
            post("2", ana, "<p>With a picture</p>").copy(
                attachments = listOf(
                    Attachment(
                        "m",
                        Attachment.Kind.Image,
                        "https://home.test/m.png",
                        null,
                        "A red boat",
                        1.6f,
                        "LEHV6nWB2yk8pyo0adR*.7kCMdnj"
                    )
                )
            )
        ),
        TimelineItem(
            PostId("3"),
            post("3", rui, "<p>The ending</p>").copy(
                contentWarning = "Spoiler",
                visibility = Visibility.Followers
            )
        ),
        TimelineItem(
            PostId("4"),
            post("4", ana, "<p>Tea or coffee?</p>").copy(
                visibility = Visibility.Followers,
                poll = Poll(
                    "p",
                    listOf(Poll.Option("Tea", 3), Poll.Option("Coffee", 1)),
                    votes = 4,
                    voters = 4,
                    multiple = false,
                    expired = true,
                    expiresAt = null,
                    ownVotes = listOf(0)
                ),
                quote = Quote.Shown(post("5", rui, "<p>A quoted thought</p>"))
            )
        )
    )

    override suspend fun capabilities() = Capabilities(localTimeline = true, federatedTimeline = true)

    override suspend fun ownProfile() = profile(ana.id)

    override suspend fun profile(id: ProfileId) = Profile(
        author = (if (id == ana.id) ana else rui).copy(avatarUrl = "https://home.test/avatar.png"),
        url = null,
        headerUrl = "https://home.test/banner.png",
        noteHtml = "<p>About ${id.value}</p>",
        fields = listOf(
            Profile.Field("Site", "<a href=\"https://home.test\">home.test</a>", verified = true),
            Profile.Field("Best post", "<a href=\"https://away.test/@ana/1234567890\">my best</a>", verified = false)
        ),
        posts = 12,
        followers = 3_400,
        following = 56
    )

    override suspend fun timeline(source: TimelineSource, cursor: Cursor?) = when (source) {
        TimelineSource.Home -> Page(posts, next = null)

        TimelineSource.Local -> Page(listOf(TimelineItem(PostId("l"), post("l", ana, "<p>Local news</p>"))), null)

        TimelineSource.Federated -> Page(
            listOf(
                filtered("f1", "<p>Ball games</p>", FilterAction.Warn),
                filtered("f2", "<p>Never shown</p>", FilterAction.Hide)
            ),
            next = null
        )

        else -> Page(posts.takeLast(1), next = null)
    }

    private fun filtered(id: String, html: String, action: FilterAction) = TimelineItem(
        PostId(id),
        post(id, rui, html).copy(filters = listOf(FilterMatch("Sports", action, setOf(FilterContext.Public))))
    )

    override suspend fun upload(file: Upload) = "upload"

    /** What was written here, oldest first. */
    val published = mutableListOf<String>()

    override suspend fun publish(post: NewPost, attemptKey: String): Post {
        published += post.text
        return post("new", ana, "<p>${post.text}</p>").copy(
            replyToId = post.replyTo,
            quote = post.quote?.let { id -> Quote.Shown(posts.first { it.post.id == id }.post) }
        )
    }

    override suspend fun source(id: PostId) = PostSource("With a picture", contentWarning = "")

    override suspend fun edit(id: PostId, post: NewPost) =
        posts.first { it.post.id == id }.post.copy(contentHtml = "<p>${post.text}</p>")

    override suspend fun delete(id: PostId) = Unit

    override suspend fun mark(id: PostId, mark: PostMark, on: Boolean) = Unit

    override suspend fun vote(pollId: String, choices: List<Int>): Poll = posts.firstNotNullOf { it.post.poll }

    override suspend fun relationship(id: ProfileId) = Relationship(followedBy = true)

    override suspend fun change(id: ProfileId, change: RelationshipChange, on: Boolean) = Relationship(
        following = change == RelationshipChange.Follow && on,
        muting = change == RelationshipChange.Mute && on,
        blocking = change == RelationshipChange.Block && on
    )

    override suspend fun report(report: Report) = Unit

    private var unread = 2
    private val notifications = listOf(
        NotificationKind.FollowRequest to null,
        NotificationKind.Mention to post("mention", rui, "<p>Hello Ana</p>"),
        NotificationKind.Favourite to post("2", ana, "<p>With a picture</p>")
    ).map { (kind, post) ->
        val count = if (kind == NotificationKind.Favourite) 3 else 1
        NotificationGroup("$kind", "$kind", kind, Clock.System.now(), listOf(rui), count, post)
    }

    override suspend fun notifications(mentionsOnly: Boolean, cursor: Cursor?) =
        Page(notifications.filter { !mentionsOnly || it.kind == NotificationKind.Mention }, next = null)

    override suspend fun unreadNotifications(mentionsOnly: Boolean) = unread

    override suspend fun markNotificationsRead(newestId: String) {
        unread = 0
    }

    override suspend fun pushTo(subscription: PushSubscription?) = true

    override suspend fun answerFollowRequest(from: ProfileId, accept: Boolean) = Relationship(followedBy = accept)

    private var filters = emptyList<Filter>()

    override suspend fun search(query: String, resolve: Boolean) = SearchResults(
        people = listOf(rui),
        hashtags = emptyList(),
        posts = listOf(post("found", rui, "<p>Found $query</p>")),
        morePosts = true
    )

    override suspend fun searchMore(query: String, kind: SearchKind, skip: Int) = SearchResults(
        people = emptyList(),
        hashtags = emptyList(),
        posts = listOf(post("found more", rui, "<p>Found $query again after $skip</p>"))
    )

    override suspend fun rules() = listOf(ServerRule("1", "Be kind"), ServerRule("2", "No spoilers"))

    override suspend fun suggestedPeople() = listOf(rui)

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

    override suspend fun listMembers(id: String) = listOf(rui).filter { it.id in listed }

    override suspend fun setListed(id: String, person: ProfileId, on: Boolean) {
        listed = if (on) listed + person else listed - person
    }

    override suspend fun filters() = filters

    override suspend fun saveFilter(filter: Filter, previous: Filter?) {
        filters = filters - setOfNotNull(previous) + filter.copy(id = "filter")
    }

    override suspend fun deleteFilter(id: String) {
        filters = filters.filterNot { it.id == id }
    }

    override suspend fun savePostingDefaults(visibility: Visibility, language: String?) = Unit

    override suspend fun thread(id: PostId) = PostThread(
        ancestors = emptyList(),
        post = posts.map { it.post }.find { it.id == id } ?: post(id.value, rui, "<p>From another server</p>"),
        descendants = listOf(post("reply", rui, "<p>A reply</p>"))
    )
}
