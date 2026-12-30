package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import java.io.IOException
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.Credentials
import pt.aguiarvieira.tromba.backend.api.PushSubscription
import pt.aguiarvieira.tromba.backend.api.Upload
import pt.aguiarvieira.tromba.core.model.Attachment
import pt.aguiarvieira.tromba.core.model.Filter
import pt.aguiarvieira.tromba.core.model.FilterAction
import pt.aguiarvieira.tromba.core.model.FilterContext
import pt.aguiarvieira.tromba.core.model.FilterMatch
import pt.aguiarvieira.tromba.core.model.Hashtag
import pt.aguiarvieira.tromba.core.model.NewPoll
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.NotificationKind
import pt.aguiarvieira.tromba.core.model.PersonList
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.PostSource
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Quote
import pt.aguiarvieira.tromba.core.model.QuotePermission
import pt.aguiarvieira.tromba.core.model.Reaction
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.Report
import pt.aguiarvieira.tromba.core.model.SensitiveMedia
import pt.aguiarvieira.tromba.core.model.ServerHost
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.model.UploadedMedia
import pt.aguiarvieira.tromba.core.model.Visibility

class MastodonBackendTest {
    private val requests = mutableListOf<HttpRequestData>()

    private fun backend(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
        MastodonBackendFactory(
            HttpClient(
                MockEngine { request ->
                    requests += request
                    handler(request)
                }
            )
        ).create(Credentials(ServerHost.parse("home.test")!!, "short.test", "token"))

    private fun MockRequestHandleScope.json(body: String, vararg headers: Pair<String, String>) = respond(
        body,
        headers = headersOf(
            *(headers.toList() + (HttpHeaders.ContentType to "application/json"))
                .map { it.first to listOf(it.second) }
                .toTypedArray()
        )
    )

    @Test
    fun `maps a complete post`() = runTest {
        val item = backend { json("[$FULL_STATUS]") }.timeline(TimelineSource.Home).items.single()
        val post = item.post

        assertNull(item.boostedBy)
        assertEquals("ana@short.test", post.author.handle)
        assertEquals(Visibility.Unlisted, post.visibility)
        assertEquals("rui@away.test", post.mentions.single().handle)
        assertEquals(1.5f, post.attachments.single().aspectRatio)
        assertEquals(Attachment.Kind.Image, post.attachments.single().kind)
        assertEquals(listOf(3, null), post.poll?.options?.map { it.votes })
        assertEquals("quoted", (post.quote as Quote.Shown).post.id.value)
        assertTrue(post.favourited)
    }

    @Test
    fun `accepts the sparse posts other servers send`() = runTest {
        val post = backend {
            json(
                """[{"id":"01ULID","created_at":"2026-01-01T00:00:00Z","account":{"id":"1","acct":"b@away.test"},
                    "content":null,"emojis":null,"media_attachments":null,"sensitive":null,"visibility":"local",
                    "quote":{"quoted_status_id":"9"},"unknown_field":{"a":1}}]"""
            )
        }.timeline(TimelineSource.Home).items.single().post

        assertEquals("", post.contentHtml)
        assertEquals(Visibility.Followers, post.visibility)
        assertEquals(Quote.Reference(PostId("9")), post.quote)
    }

    @Test
    fun `a boost keeps its own row id`() = runTest {
        val item = backend {
            json(
                """[{"id":"boost","created_at":"2026-01-01T00:00:00Z","account":{"id":"2","acct":"rui@away.test"},
                    "reblog":$FULL_STATUS}]"""
            )
        }.timeline(TimelineSource.Home).items.single()

        assertEquals("boost", item.id.value)
        assertEquals("full", item.post.id.value)
        assertEquals("rui@away.test", item.boostedBy?.handle)
    }

    @Test
    fun `next page reuses the cursor but never leaves the server`() = runTest {
        val link = listOf(
            """<https://evil.test/steal?max_id=abc%3D&foo=1>; rel="next"""",
            """<https://home.test/x?min_id=1>; rel="prev""""
        ).joinToString()
        val backend = backend { json("[]", HttpHeaders.Link to link) }

        val page = backend.timeline(TimelineSource.Local)
        backend.timeline(TimelineSource.Local, page.next)

        val url = requests.last().url
        assertEquals("home.test", url.host)
        assertEquals("abc=", url.parameters["max_id"])
        assertEquals("true", url.parameters["local"])
        assertNull(url.parameters["foo"])
        assertNull(url.parameters["min_id"])
    }

    @Test
    fun `no link header means no next page`() = runTest {
        assertNull(backend { json("[]") }.timeline(TimelineSource.Home).next)
    }

    @Test
    fun `sends actions the way Mastodon expects them`() = runTest {
        val backend = backend {
            when {
                "relationships" in it.url.encodedPath -> json("""[{"id":"7","following":true}]""")
                "votes" in it.url.encodedPath -> json("""{"id":"p","voted":true,"own_votes":[1]}""")
                "accounts" in it.url.encodedPath -> json("""{"id":"7","blocking":true}""")
                else -> json("{}")
            }
        }
        fun lastBody() = (requests.last().body as OutgoingContent.ByteArrayContent).bytes().decodeToString()

        backend.mark(PostId("1"), PostMark.Boost, on = true)
        assertEquals("POST /api/v1/statuses/1/reblog", requests.last().run { "${method.value} ${url.encodedPath}" })
        backend.mark(PostId("1"), PostMark.Bookmark, on = false)
        assertEquals("/api/v1/statuses/1/unbookmark", requests.last().url.encodedPath)

        assertTrue(backend.vote("p", listOf(1)).voted)
        assertEquals("""{"choices":[1]}""", lastBody())

        assertTrue(backend.relationship(ProfileId("7")).following)
        assertEquals("7", requests.last().url.parameters["id[]"])
        assertTrue(backend.change(ProfileId("7"), RelationshipChange.Block, on = true).hidden)
        assertEquals("/api/v1/accounts/7/block", requests.last().url.encodedPath)

        backend.report(Report(ProfileId("7"), listOf(PostId("1")), Report.Reason.Illegal, "why", forward = true))
        assertEquals(
            """{"account_id":"7","status_ids":["1"],"comment":"why","forward":true,"category":"legal"}""",
            lastBody()
        )
        backend.report(
            Report(ProfileId("7"), emptyList(), Report.Reason.Rules, "", forward = false, rules = listOf("2"))
        )
        assertTrue(""""category":"violation","rule_ids":["2"]""" in lastBody())
    }

    @Test
    fun `publishes with processed media and descriptions`() = runTest {
        var checks = 0
        val backend = backend {
            val path = it.url.encodedPath
            when {
                path.endsWith("/v2/media") -> json("""{"id":"m","url":null}""")

                it.method == HttpMethod.Get -> json(
                    if (++checks < 3) """{"id":"m"}""" else """{"id":"m","url":"https://home.test/m.mp4"}"""
                )

                path.endsWith("/statuses") -> json(FULL_STATUS)

                else -> json("{}")
            }
        }
        val id = backend.upload(Upload("a \"b\".mp4", "video/mp4", size = 3) { "abc".byteInputStream() })
        assertEquals("m", id)
        assertEquals(3, checks)

        requests.clear()
        val post = NewPost(
            "Hi",
            visibility = Visibility.Followers,
            replyTo = PostId("9"),
            media = listOf(UploadedMedia(id, "A boat"), UploadedMedia("n", ""))
        )
        assertEquals("full", backend.publish(post, "key").id.value)
        assertEquals(listOf("PUT", "POST"), requests.map { it.method.value })
        assertEquals("key", requests.last().headers["Idempotency-Key"])
        assertEquals(
            """{"status":"Hi","in_reply_to_id":"9","visibility":"private","sensitive":false,"media_ids":["m","n"]}""",
            (requests.last().body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
        )
    }

    @Test
    fun `an edit sends everything back, because Mastodon removes what is missing`() = runTest {
        val backend = backend {
            json(
                if (it.url.encodedPath.endsWith(
                        "/source"
                    )
                ) {
                    """{"id":"1","text":"Hi","spoiler_text":"cw"}"""
                } else {
                    FULL_STATUS
                }
            )
        }
        assertEquals(PostSource("Hi", "cw"), backend.source(PostId("1")))

        val poll = NewPoll(listOf("A", "B"), multiple = false, 10.minutes, hideTotals = true)
        backend.edit(PostId("1"), NewPost("Ho", media = listOf(UploadedMedia("m", "")), poll = poll))
        assertEquals("PUT /api/v1/statuses/1", requests.last().run { "${method.value} ${url.encodedPath}" })
        assertEquals(
            """{"status":"Ho","spoiler_text":"","sensitive":false,"media_ids":["m"],""" +
                """"media_attributes":[{"id":"m","description":""}],""" +
                """"poll":{"options":["A","B"],"expires_in":600,"multiple":false,"hide_totals":true}}""",
            (requests.last().body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
        )
    }

    @Test
    fun `reads grouped notifications`() = runTest {
        val backend = backend {
            json(
                """{"accounts":[{"id":"1","acct":"ana"},{"id":"2","acct":"rui@away.test"}],"statuses":[$FULL_STATUS],
                    "notification_groups":[
                    {"group_key":"f","type":"favourite","notifications_count":9,"most_recent_notification_id":196014,
                     "sample_account_ids":["2","1"],"status_id":"full"},
                    {"group_key":"x","type":"from_the_future","most_recent_notification_id":"3"}]}""",
                HttpHeaders.Link to """<https://home.test/api/v2/notifications?max_id=7>; rel="next""""
            )
        }
        val page = backend.notifications(mentionsOnly = true)
        assertEquals("mention", requests.last().url.parameters["types[]"])
        val group = page.items.single()
        assertEquals(NotificationKind.Favourite, group.kind)
        assertEquals("196014", group.newestId)
        assertEquals(listOf("rui@away.test", "ana@short.test"), group.people.map { it.handle })
        assertEquals("full", group.post?.id?.value)

        backend.notifications(mentionsOnly = false, page.next)
        assertEquals("7", requests.last().url.parameters["max_id"])
    }

    @Test
    fun `reads single notifications from servers that do not group`() = runTest {
        val backend = backend {
            if ("/v2/" in it.url.encodedPath) {
                respond("", HttpStatusCode.NotFound)
            } else {
                json("""[{"id":"5","type":"follow","account":{"id":"2","acct":"rui@away.test"}}]""")
            }
        }
        assertEquals("5", backend.notifications(mentionsOnly = false).items.single().newestId)
        assertEquals(null, backend.unreadNotifications(mentionsOnly = false))
    }

    @Test
    fun `searches and reads hashtags`() = runTest {
        val backend = backend {
            when {
                "search" in it.url.encodedPath ->
                    json(
                        """{"accounts":[{"id":"1","acct":"ana"}],"statuses":[$FULL_STATUS],"hashtags":[{"name":"a"}]}"""
                    )

                "trends" in it.url.encodedPath -> respond("", HttpStatusCode.NotFound)

                else -> json(
                    """{"name":"Café","following":true,
                        "history":[{"accounts":"3"},{"accounts":"4"},{"accounts":"100"}]}"""
                )
            }
        }
        val found = backend.search("a & b", resolve = true)
        assertEquals("a & b", requests.last().url.parameters["q"])
        assertEquals(listOf(1, 1, 1), listOf(found.people.size, found.hashtags.size, found.posts.size))
        assertEquals(emptyList<Hashtag>(), backend.trendingHashtags())
        assertEquals(Hashtag("Café", recentPeople = 7, following = true), backend.hashtag("Café"))
        assertEquals("/api/v1/tags/Caf%C3%A9", requests.last().url.encodedPath)
    }

    @Test
    fun `changes a list and its members`() = runTest {
        val backend = backend { json("""{"id":"7","title":"Friends","exclusive":true}""") }
        fun lastBody() = (requests.last().body as OutgoingContent.ByteArrayContent).bytes().decodeToString()

        assertEquals(PersonList("7", "Friends", exclusive = true), backend.saveList("7", "Friends", exclusive = true))
        assertEquals(HttpMethod.Put, requests.last().method)
        backend.setListed("7", ProfileId("2"), on = false)
        assertEquals(HttpMethod.Delete, requests.last().method)
        assertEquals("""{"account_ids":["2"]}""", lastBody())
    }

    @Test
    fun `subscribes to push`() = runTest {
        var answer = """{"id":1,"server_key":"abc"}"""
        val backend = backend { json(answer) }
        val subscription = PushSubscription("https://push.test/1", "key", "secret")
        assertTrue(backend.pushTo(subscription))
        val body = (requests.last().body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
        assertTrue(
            """"endpoint":"https://push.test/1","keys":{"p256dh":"key","auth":"secret"},"standard":true""" in body
        )
        assertTrue(""""mention":true""" in body)

        answer = """{"id":1,"server_key":""}"""
        assertFalse("a server without a key cannot push", backend.pushTo(subscription))
        assertEquals(HttpMethod.Delete, requests.last().method)
    }

    @Test
    fun `changing a filter keeps, adds and removes words`() = runTest {
        val backend = backend {
            json(
                """[{"id":"5","title":"Old","context":["home"],"filter_action":"warn","expires_at":"2030-01-01T00:00:00Z",
                    "keywords":[{"id":"1","keyword":"a","whole_word":true},{"id":"2","keyword":"b"}],"statuses":[]}]"""
            )
        }
        val old = backend.filters().single()
        val change = old.copy(
            title = "New",
            action = FilterAction.Blur,
            keywords = old.keywords.take(1) + Filter.Keyword("c", wholeWord = false)
        )
        fun lastBody() = (requests.last().body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
        val words = """"keywords_attributes":[{"id":"1","keyword":"a","whole_word":true},""" +
            """{"keyword":"c","whole_word":false},{"id":"2","_destroy":true}]}"""

        backend.saveFilter(change, old)
        assertEquals("PUT /api/v2/filters/5", requests.last().run { "${method.value} ${url.encodedPath}" })
        assertEquals("""{"title":"New","context":["home"],"filter_action":"blur",$words""", lastBody())

        backend.saveFilter(change.copy(expiresAt = null), old)
        assertEquals(
            """{"title":"New","context":["home"],"filter_action":"blur","expires_in":null,$words""",
            lastBody()
        )

        backend.saveFilter(change, previous = null)
        assertEquals("POST /api/v2/filters", requests.last().run { "${method.value} ${url.encodedPath}" })
    }

    @Test
    fun `understands quote permissions and filters`() = runTest {
        fun status(extra: String) =
            """{"id":"1","created_at":"2026-01-01T00:00:00Z","account":{"id":"1","acct":"b"},$extra}"""
        val posts = backend {
            json(
                "[" + listOf(
                    status(""""quote_approval":{"automatic":[],"manual":["public"],"current_user":"manual"}"""),
                    status(""""quote_approval":{"current_user":"unknown"},"quote":{"state":"pending"}"""),
                    status(
                        """"filtered":[{"filter":{"id":"3","title":"Sports","context":["home","account","new"],
                            "filter_action":"hide"},"keyword_matches":["ball"]}]"""
                    )
                ).joinToString() + "]"
            )
        }.timeline(TimelineSource.Home).items.map { it.post }

        assertEquals(QuotePermission.AfterApproval, posts[0].quoting)
        assertEquals(QuotePermission.No, posts[1].quoting)
        assertEquals(Quote.Pending, posts[1].quote)
        assertEquals(
            listOf(FilterMatch("Sports", FilterAction.Hide, setOf(FilterContext.Home, FilterContext.Profile))),
            posts[2].filters
        )
    }

    @Test
    fun `reads how the account says to show posts and what new ones get`() = runTest {
        val capabilities = backend {
            if ("preferences" in it.url.encodedPath) {
                json(
                    """
                    {"posting:default:language":"pt","reading:expand:media":"show_all","reading:expand:spoilers":true}
                    """.trimIndent()
                )
            } else {
                json("{}")
            }
        }.capabilities()
        assertEquals("pt", capabilities.posting.defaultLanguage)
        assertEquals(SensitiveMedia.ShowAll, capabilities.reading.media)
        assertTrue(capabilities.reading.expandSpoilers)
    }

    @Test
    fun `saves what new posts get, leaving out what stays`() = runTest {
        val backend = backend { json("{}") }
        backend.savePostingDefaults(Visibility.Followers, language = null)
        val request = requests.last()
        assertEquals("PATCH /api/v1/accounts/update_credentials", "${request.method.value} ${request.url.encodedPath}")
        val body = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
        assertEquals("""{"source":{"privacy":"private"}}""", body)
    }

    @Test
    fun `reads what the server accepts`() = runTest {
        val rules = backend {
            if ("preferences" in it.url.encodedPath) {
                json("""{"posting:default:visibility":"unlisted"}""")
            } else {
                json("""{"configuration":{"statuses":{"max_characters":5000},"polls":{"max_options":10}}}""")
            }
        }.capabilities().posting
        assertEquals(5_000, rules.maxCharacters)
        assertEquals(10, rules.maxPollOptions)
        assertEquals(4, rules.maxMedia)
        assertEquals(Visibility.Unlisted, rules.defaultVisibility)
    }

    @Test
    fun `reads the limits of servers with only the older API, and that they have no filters`() = runTest {
        val capabilities = backend {
            if (it.url.encodedPath == "/api/v1/instance") {
                json(
                    """{"uri":"home.test","configuration":{"statuses":{"max_characters":8192,"max_media_attachments":16,
                        "characters_reserved_per_url":28},"polls":{"max_options":10,"max_characters_per_option":150},
                        "reactions":{"max_reactions":1}},"rules":[]}"""
                )
            } else {
                respond("", HttpStatusCode.NotFound)
            }
        }.capabilities()

        assertEquals(8_192, capabilities.posting.maxCharacters)
        assertEquals(16, capabilities.posting.maxMedia)
        assertEquals(28, capabilities.posting.charactersPerLink)
        assertEquals(10, capabilities.posting.maxPollOptions)
        assertFalse(capabilities.filters)
        assertTrue(capabilities.localTimeline)
    }

    @Test
    fun `keeps offering filters when asking for them fails`() = runTest {
        val capabilities = backend {
            if ("filters" in it.url.encodedPath) respond("", HttpStatusCode.BadGateway) else json("{}")
        }.capabilities()
        assertTrue(capabilities.filters)
    }

    @Test
    fun `reads reactions, with images for the server's own emojis`() = runTest {
        fun status(id: String, favourites: Int, reactions: String) =
            """{"id":"$id","created_at":"2026-01-01T00:00:00Z","account":{"id":"1","acct":"b"},
                "favourites_count":$favourites,"reactions":$reactions}"""
        val backend = backend {
            if (it.url.encodedPath.endsWith("/custom_emojis")) {
                json(
                    """[{"shortcode":"nya","url":"https://home.test/nya.gif","static_url":"https://home.test/nya.png"}]"""
                )
            } else {
                val mixed = """[{"count":1,"me":true,"name":"nya"},{"count":3,"me":false,"name":"❤"},
                    {"count":1,"me":false,"name":"wave@away.test","url":"https://away.test/wave.gif"}]"""
                val hearts = """[{"count":2,"me":false,"name":"❤"}]"""
                json("[${status("1", 5, mixed)},${status("2", 2, hearts)}]")
            }
        }
        val posts = backend.timeline(TimelineSource.Home).items.map { it.post }
        backend.timeline(TimelineSource.Home)

        assertEquals(
            listOf(
                Reaction("❤", null, 3),
                Reaction("nya", "https://home.test/nya.png", 1, own = true),
                Reaction("wave", "https://away.test/wave.gif", 1)
            ),
            posts[0].reactions
        )
        // The favourites already say it.
        assertEquals(emptyList<Reaction>(), posts[1].reactions)
        assertEquals(1, requests.count { it.url.encodedPath.endsWith("/custom_emojis") })
    }

    @Test
    fun `reads a quote that is just the quoted post`() = runTest {
        val post = backend {
            json(
                """[{"id":"1","created_at":"2026-01-01T00:00:00Z","account":{"id":"1","acct":"b"},"quote":
                    {"id":"2","created_at":"2026-01-01T00:00:00Z","account":{"id":"1","acct":"b"},"quote":null}}]"""
            )
        }.timeline(TimelineSource.Home).items.single().post
        assertEquals("2", (post.quote as Quote.Shown).post.id.value)
    }

    @Test
    fun `finds the push key of older servers, and none where it is empty`() = runTest {
        val key = "B".repeat(87)
        suspend fun pushKey(instance: String, app: String) = backend {
            when {
                it.url.encodedPath.endsWith("/apps/verify_credentials") -> json("""{"vapid_key":"$app"}""")
                it.url.encodedPath.endsWith("/instance") -> json(instance)
                else -> json("{}")
            }
        }.capabilities().pushKey

        assertEquals(key, pushKey("""{"configuration":{"vapid":{"public_key":"$key="}}}""", app = ""))
        assertEquals(key, pushKey("""{"configuration":{}}""", app = "$key="))
        assertNull(pushKey("""{"configuration":{"vapid":{"public_key":""}}}""", app = ""))
    }

    @Test
    fun `translates failures`() {
        fun failure(handler: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData) =
            assertThrows(BackendException::class.java) { runTest { backend(handler).ownProfile() } }

        assertTrue(failure { respond("", HttpStatusCode.Unauthorized) } is BackendException.SignedOut)
        assertTrue(failure { respond("", HttpStatusCode.UnprocessableEntity) } is BackendException.Rejected)
        assertTrue(failure { respond("", HttpStatusCode.TooManyRequests) } is BackendException.RateLimited)
        assertTrue(failure { respond("", HttpStatusCode.BadGateway) } is BackendException.Unexpected)
        assertTrue(failure { throw IOException("down") } is BackendException.Offline)
        assertTrue(failure { json("{ not json") } is BackendException.Unexpected)
        assertTrue(
            failure {
                respond("<html>", headers = headersOf(HttpHeaders.ContentType, "text/html"))
            } is BackendException.Unexpected
        )
    }

    private companion object {
        const val FULL_STATUS = """{
            "id":"full","created_at":"2026-01-02T03:04:05.678Z","url":"https://home.test/@ana/full",
            "account":{"id":"1","acct":"ana","username":"ana","display_name":"Ana","avatar":"https://home.test/a.png"},
            "content":"<p>Hello</p>","spoiler_text":"","visibility":"unlisted","favourited":true,
            "mentions":[{"id":"2","acct":"rui@away.test","url":"https://away.test/@rui"}],
            "media_attachments":[{"id":"m","type":"image","url":"https://home.test/m.png",
                "meta":{"original":{"width":300,"height":200}}}],
            "poll":{"id":"p","options":[{"title":"A","votes_count":3},{"title":"B","votes_count":null}]},
            "quote":{"state":"accepted","quoted_status":{"id":"quoted","created_at":"2026-01-01T00:00:00Z",
                "account":{"id":"3","acct":"eva"}}}}"""
    }
}
