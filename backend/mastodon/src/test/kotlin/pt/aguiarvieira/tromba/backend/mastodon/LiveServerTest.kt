package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.URLProtocol
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import javax.imageio.ImageIO
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.Credentials
import pt.aguiarvieira.tromba.backend.api.FediverseBackend
import pt.aguiarvieira.tromba.backend.api.PushSubscription
import pt.aguiarvieira.tromba.backend.api.Upload
import pt.aguiarvieira.tromba.core.model.Filter
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.model.NewPoll
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.NotificationKind
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.Report
import pt.aguiarvieira.tromba.core.model.SearchKind
import pt.aguiarvieira.tromba.core.model.ServerAddress
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.model.UploadedMedia
import pt.aguiarvieira.tromba.core.model.Visibility

/**
 * Signs in to a real GoToSocial and uses it like the app does. Skipped unless `TROMBA_TEST_SERVER` says where the server
 * from `scripts/gotosocial.sh` listens.
 *
 * Not in virtual time, because the server takes real time.
 */
class LiveServerTest {
    @Before
    fun needsServer() {
        assumeTrue(SERVER != null)
        // So that the follow is there before anything is posted.
        ana
    }

    @Test
    fun `reads what the server can do`() = runBlocking {
        val capabilities = ana.capabilities()
        assertEquals(5_000, capabilities.posting.maxCharacters)
        assertEquals(6, capabilities.posting.maxPollOptions)
        assertTrue(capabilities.filters)
        assertNotNull(capabilities.pushKey)
        assertEquals("ana@gts.test", ana.ownProfile().author.handle)
    }

    @Test
    fun `posts, answers and reacts`() = runBlocking {
        val png = ByteArrayOutputStream()
            .also { ImageIO.write(BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB), "png", it) }
            .toByteArray()
        val media = rui.upload(Upload("black.png", "image/png", png.size.toLong()) { png.inputStream() })
        val post = rui.publish(
            NewPost("Hello @ana #caturday", media = listOf(UploadedMedia(media, "A black rectangle"))),
            attemptKey = "hello"
        )
        assertEquals("A black rectangle", post.attachments.single().description)
        assertEquals(1.5f, post.attachments.single().aspectRatio)

        val mention = ana.notifications(mentionsOnly = true).items.first { it.post?.id == post.id }
        assertEquals(NotificationKind.Mention, mention.kind)
        assertNull(ana.unreadNotifications(mentionsOnly = false))
        ana.markNotificationsRead(mention.newestId)
        assertTrue(ana.timeline(TimelineSource.Home).items.any { it.post.id == post.id })
        assertTrue(ana.timeline(TimelineSource.Local).items.any { it.post.id == post.id })

        PostMark.entries.forEach { ana.mark(post.id, it, on = true) }
        val marked = ana.thread(post.id).post
        assertTrue(marked.favourited && marked.boosted && marked.bookmarked)
        val kinds = rui.notifications(mentionsOnly = false).items.filter { it.post?.id == post.id }.map { it.kind }
        assertTrue("$kinds", NotificationKind.Favourite in kinds && NotificationKind.Boost in kinds)
        PostMark.entries.forEach { ana.mark(post.id, it, on = false) }
        assertFalse(ana.thread(post.id).post.boosted)

        val answer = ana.publish(NewPost("Hi", "Greeting", Visibility.Unlisted, replyTo = post.id), attemptKey = "hi")
        assertEquals("Greeting", answer.contentWarning)
        assertEquals(listOf(answer.id), rui.thread(post.id).descendants.map { it.id })

        val changed = ana.edit(answer.id, NewPost("Good morning", visibility = Visibility.Unlisted))
        assertNotNull(changed.editedAt)
        assertEquals("Good morning", ana.source(answer.id).text)
        ana.delete(answer.id)
        // GoToSocial can leave a note there that something was deleted.
        assertFalse(rui.thread(post.id).descendants.any { "Good morning" in it.contentHtml })
    }

    @Test
    fun `votes in a poll`() = runBlocking {
        val poll = NewPoll(listOf("Tea", "Coffee"), multiple = false, duration = 1.hours)
        val post = rui.publish(NewPost("Which?", poll = poll), attemptKey = "poll")
        val voted = ana.vote(post.poll!!.id, listOf(1))
        assertTrue(voted.voted)
        assertEquals(listOf(1), voted.ownVotes)
        assertEquals(listOf(0, 1), voted.options.map { it.votes })
    }

    @Test
    fun `pages through posts`() = runBlocking {
        val reader = ana.ownProfile().author.id
        val posts = List(45) { ana.publish(NewPost("Number $it"), attemptKey = "number $it").id }
        val first = ana.timeline(TimelineSource.ProfilePosts(reader))
        val second = ana.timeline(TimelineSource.ProfilePosts(reader), first.next)
        val shown = (first.items + second.items).map { it.id }
        assertEquals(shown.distinct(), shown)
        assertTrue(shown.containsAll(posts))
        posts.forEach { ana.delete(it) }
    }

    @Test
    fun `keeps lists`() = runBlocking {
        val person = rui.ownProfile().author.id
        val list = ana.saveList(id = null, "Friends", exclusive = false)
        assertEquals(emptyList<Any>(), ana.timeline(TimelineSource.Listed(list.id)).items)
        ana.setListed(list.id, person, on = true)
        assertEquals(listOf(person), ana.listMembers(list.id).map { it.id })
        assertEquals(listOf(list.id), ana.listsWith(person).map { it.id })
        assertTrue(ana.saveList(list.id, "Close friends", exclusive = true).exclusive)
        ana.timeline(TimelineSource.Listed(list.id))
        ana.setListed(list.id, person, on = false)
        ana.deleteList(list.id)
        assertEquals(emptyList<Any>(), ana.lists())
    }

    @Test
    fun `keeps filters`() = runBlocking {
        val new = Filter(
            "Sports",
            listOf(Filter.Keyword("football", wholeWord = true)),
            setOf(FilterContext.Home),
            FilterAction.Warn
        )
        ana.saveFilter(new, previous = null)
        val saved = ana.filters().single()
        val post = rui.publish(NewPost("More football"), attemptKey = "football")
        val shown = ana.timeline(TimelineSource.Home).items.first { it.post.id == post.id }.post
        assertEquals("Sports", shown.filters.single().title)

        val keywords = listOf(Filter.Keyword("ball", wholeWord = false))
        ana.saveFilter(saved.copy(keywords = keywords, expiresAt = null), saved)
        assertEquals(listOf("ball"), ana.filters().single().keywords.map { it.text })
        ana.deleteFilter(saved.id!!)
        assertEquals(emptyList<Any>(), ana.filters())
    }

    @Test
    fun `finds people, posts and hashtags`() = runBlocking {
        val post = rui.publish(NewPost("Looking for #lighthouses"), attemptKey = "lighthouses")
        assertEquals(listOf("rui@gts.test"), ana.search("rui", resolve = false).people.map { it.handle })
        assertEquals(post.id, ana.search(post.url!!, resolve = true).posts.single().id)
        ana.searchMore("rui", SearchKind.People, skip = 20)
        ana.followHashtag("lighthouses", on = true)
        assertTrue(ana.hashtag("lighthouses").following)
        assertEquals(listOf("lighthouses"), ana.followedHashtags().map { it.name })
        assertEquals(post.id, ana.timeline(TimelineSource.Tagged("lighthouses")).items.single().post.id)
        ana.suggestedPeople()
        ana.trendingHashtags()
        ana.trendingLinks()
        ana.timeline(TimelineSource.Trending)
        Unit
    }

    @Test
    fun `mutes and reports`() = runBlocking {
        val person = ana.ownProfile().author.id
        assertTrue(rui.change(person, RelationshipChange.Mute, on = true).muting)
        assertFalse(rui.change(person, RelationshipChange.Mute, on = false).muting)
        rui.rules()
        rui.report(Report(person, emptyList(), Report.Reason.Spam, "Only a test", forward = false))
        assertFalse(rui.relationship(person).blocking)
    }

    @Test
    fun `takes a push subscription`() = runBlocking {
        val key = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4"
        assertTrue(ana.pushTo(PushSubscription("https://push.test/ana", key, "BTBZMqHH6r4Tts7J_aSIgg")))
        assertFalse(ana.pushTo(null))
    }

    @Test
    fun `forgets the token when signing out`() {
        val credentials = signIn("ana")
        val backend = backends.create(credentials)
        runBlocking {
            backend.ownProfile()
            login.revoke(credentials)
        }
        assertThrows(BackendException.SignedOut::class.java) { runBlocking { backend.ownProfile() } }
    }

    private companion object {
        val SERVER: String? = System.getenv("TROMBA_TEST_SERVER")

        /** Tromba only speaks HTTPS and the server's name is made up, so this leads its requests there. */
        val client = HttpClient(OkHttp) {
            install(
                createClientPlugin("ToTestServer") {
                    onRequest { request, _ ->
                        val server = URI(SERVER!!)
                        request.url.protocol = URLProtocol.HTTP
                        request.url.host = server.host
                        request.url.port = server.port
                    }
                }
            )
        }
        val login = MastodonLogin(client, "Tromba", "https://example.org")
        val backends = MastodonBackendFactory(client)
        val rui: FediverseBackend by lazy { backends.create(signIn("rui")) }

        /** Follows rui, who has to agree first, as everyone new on GoToSocial does. */
        val ana: FediverseBackend by lazy {
            backends.create(signIn("ana")).also { ana ->
                runBlocking {
                    val person = rui.ownProfile().author.id
                    assertTrue(ana.change(person, RelationshipChange.Follow, on = true).requested)
                    val request = rui.notifications(mentionsOnly = false).items.first()
                    assertEquals(NotificationKind.FollowRequest, request.kind)
                    rui.answerFollowRequest(request.people.single().id, accept = true)
                    assertTrue(ana.relationship(person).following)
                }
            }
        }

        fun signIn(name: String): Credentials = runBlocking {
            val pending = login.begin(ServerAddress.parse("@$name@gts.test")!!, "tromba://signed-in")
            login.complete(pending, Browser().allow(pending.authorizeUrl, "$name@gts.test"))
        }
    }

    /** The part of signing in that happens in the browser. Keeps cookies itself, because they are for the made-up name. */
    private class Browser {
        private val http = java.net.http.HttpClient.newHttpClient()
        private val cookies = mutableMapOf<String, String>()

        /** @return where the server sends the app. */
        fun allow(authorizeUrl: String, email: String): String {
            send(URI(authorizeUrl).run { "$rawPath?$rawQuery" })
            send("/auth/sign_in", mapOf("username" to email, "password" to "Only for this test 1!"))
            send("/oauth/authorize")
            val answer = send("/oauth/authorize", emptyMap())
            return answer.headers().firstValue("Location").orElseThrow { AssertionError(answer.body()) }
        }

        private fun send(path: String, form: Map<String, String>? = null): HttpResponse<String> {
            val request = HttpRequest.newBuilder(URI(SERVER + path)).header("Accept", "text/html")
            if (cookies.isNotEmpty()) {
                request.header("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
            }
            if (form != null) {
                val body = form.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
                request.header("Content-Type", "application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
            }
            val answer = http.send(request.build(), HttpResponse.BodyHandlers.ofString())
            answer.headers().allValues("Set-Cookie").forEach { cookie ->
                val pair = cookie.substringBefore(';')
                cookies[pair.substringBefore('=')] = pair.substringAfter('=')
            }
            return answer
        }
    }
}
