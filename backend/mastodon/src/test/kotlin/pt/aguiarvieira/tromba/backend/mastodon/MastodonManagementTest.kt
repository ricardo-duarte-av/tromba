package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.aguiarvieira.tromba.backend.api.Credentials
import pt.aguiarvieira.tromba.backend.api.WebPage
import pt.aguiarvieira.tromba.core.model.AccountAction
import pt.aguiarvieira.tromba.core.model.AccountOrigin
import pt.aguiarvieira.tromba.core.model.AccountStatus
import pt.aguiarvieira.tromba.core.model.DomainBlock
import pt.aguiarvieira.tromba.core.model.DomainSeverity
import pt.aguiarvieira.tromba.core.model.ProfileChange
import pt.aguiarvieira.tromba.core.model.ProfileField
import pt.aguiarvieira.tromba.core.model.QuotePolicy
import pt.aguiarvieira.tromba.core.model.Report
import pt.aguiarvieira.tromba.core.model.ServerHost
import pt.aguiarvieira.tromba.core.model.StaffPermission
import pt.aguiarvieira.tromba.core.model.TrendCandidate
import pt.aguiarvieira.tromba.core.model.TrendKind
import pt.aguiarvieira.tromba.core.model.Visibility

class MastodonManagementTest {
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

    private fun MockRequestHandleScope.json(body: String) =
        respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))

    private fun MockRequestHandleScope.missing() = respond("", HttpStatusCode.NotFound)

    private fun HttpRequestData.text() = (body as OutgoingContent.ByteArrayContent).bytes().decodeToString()

    private val HttpRequestData.call get() = "${method.value} ${url.encodedPath}"

    @Test
    fun `everyone may invite, which makes nobody staff`() = runTest {
        val capabilities = backend {
            if (it.url.encodedPath.endsWith("/accounts/verify_credentials")) {
                json("""{"id":"1","role":{"permissions":"65536"}}""")
            } else {
                json("{}")
            }
        }.capabilities()
        assertEquals(emptySet<StaffPermission>(), capabilities.staff)
        assertTrue(capabilities.invites)
        assertFalse(capabilities.administration)
    }

    @Test
    fun `reads what moderators may do, and whether this sign-in allows it`() = runTest {
        suspend fun capabilities(scopes: String) = backend {
            when {
                it.url.encodedPath.endsWith("/accounts/verify_credentials") ->
                    json("""{"id":"1","role":{"permissions":"1040"}}""")

                it.url.encodedPath.endsWith("/apps/verify_credentials") -> json("""{"scopes":$scopes}""")

                else -> json("{}")
            }
        }.capabilities()

        val moderator = capabilities("""["read","write","admin:read","admin:write"]""")
        assertEquals(setOf(StaffPermission.ManageReports, StaffPermission.ManageUsers), moderator.staff)
        assertTrue(moderator.administration)
        assertFalse(capabilities("""["read","write","push"]""").administration)
    }

    @Test
    fun `edits the profile through the newer API, filling in blank fields to remove the rest`() = runTest {
        val backend = backend {
            json(
                """{"id":"1","display_name":"Ana","note":"Hello","fields":[{"name":"Site","value":"x"}],
                    "show_media":true,"avatar":"https://home.test/missing.png"}"""
            )
        }
        val profile = backend.accountManagement!!.profile()
        assertEquals("Hello", profile.note)
        assertEquals(listOf(ProfileField("Site", "x")), profile.fields)
        assertNull(profile.avatarUrl)
        assertEquals(true, profile.showMedia)

        backend.accountManagement!!.saveProfile(ProfileChange(fields = listOf(ProfileField(" Site ", "y")), bot = true))
        val save = requests.first { it.method.value == "PATCH" }
        assertEquals("PATCH /api/v1/profile", save.call)
        assertEquals(
            """{"fields_attributes":[{"name":"Site","value":"y"},{"name":"","value":""},""" +
                """{"name":"","value":""},{"name":"","value":""}],"bot":true}""",
            save.text()
        )
    }

    @Test
    fun `older servers keep the text of the profile in its source`() = runTest {
        val backend = backend {
            if (it.url.encodedPath == "/api/v1/profile") {
                missing()
            } else {
                json(
                    """{"id":"1","note":"<p>Hello</p>","source":{"note":"Hello","privacy":"unlisted",
                        "sensitive":true,"quote_policy":"followers","fields":[]}}"""
                )
            }
        }
        val management = backend.accountManagement!!
        assertEquals("Hello", management.profile().note)
        management.saveProfile(ProfileChange(displayName = "Ana"))
        assertEquals("PATCH /api/v1/accounts/update_credentials", requests.last { it.method.value == "PATCH" }.call)

        val defaults = management.postingDefaults()
        assertEquals(Visibility.Unlisted, defaults.visibility)
        assertTrue(defaults.sensitive)
        assertEquals(QuotePolicy.Followers, defaults.quotePolicy)
        management.savePostingDefaults(defaults.copy(quotePolicy = QuotePolicy.Nobody))
        assertEquals(
            """{"source":{"privacy":"unlisted","sensitive":true,"quote_policy":"nobody"}}""",
            requests.last().text()
        )
    }

    @Test
    fun `lists accounts by status and by handle`() = runTest {
        val administration = backend {
            json(
                """[{"id":"7","username":"rui","domain":"away.test","created_at":"2026-01-01T00:00:00Z",
                    "silenced":true,"account":{"id":"7","acct":"rui@away.test","username":"rui"}}]"""
            )
        }.administration!!
        val account = administration.accounts(AccountOrigin.Remote, AccountStatus.Silenced, "@rui@away.test")
            .items.single()
        assertEquals("rui@away.test", account.author.handle)
        assertTrue(account.silenced)
        assertFalse(account.local)
        val query = requests.single().url.parameters
        assertEquals("remote", query["origin"])
        assertEquals("silenced", query["status"])
        assertEquals("rui", query["username"])
        assertEquals("away.test", query["by_domain"])
    }

    @Test
    fun `acts on an account for a report`() = runTest {
        backend { json("{}") }.administration!!.act("7", AccountAction.Silence, "", report = "3", notify = true)
        val request = requests.single()
        assertEquals("POST /api/v1/admin/accounts/7/action", request.call)
        assertEquals("""{"type":"silence","report_id":"3","send_email_notification":true}""", request.text())
    }

    @Test
    fun `reads a report with the accounts involved`() = runTest {
        fun account(id: String, domain: String?) =
            """{"id":"$id","username":"u$id","domain":${domain?.let { "\"$it\"" }},
                "created_at":"2026-01-01T00:00:00Z","account":{"id":"$id","acct":"u$id"}}"""
        val report = backend {
            json(
                """{"id":"3","action_taken":false,"category":"violation","comment":"Rude","forwarded":true,
                    "created_at":"2026-01-01T00:00:00Z","account":${account("1", null)},
                    "target_account":${account("2", "away.test")},"assigned_account":null,
                    "statuses":[],"rules":[{"id":"9","text":"Be kind"}]}"""
            )
        }.administration!!.report("3")
        assertEquals(Report.Reason.Rules, report.reason)
        assertEquals("u1@short.test", report.reporter.author.handle)
        assertTrue(report.reporter.local)
        assertEquals("away.test", report.target.domain)
        assertNull(report.assignedTo)
        assertEquals("Be kind", report.rules.single().text)
    }

    @Test
    fun `blocks a domain with its options`() = runTest {
        backend { json("""{"id":"5","domain":"bad.test","severity":"noop","reject_media":true}""") }
            .administration!!
            .saveDomainBlock(DomainBlock("bad.test ", DomainSeverity.None, rejectMedia = true))
        val request = requests.single()
        assertEquals("POST /api/v1/admin/domain_blocks", request.call)
        assertEquals(
            """{"domain":"bad.test","severity":"noop","reject_media":true,"reject_reports":false,""" +
                """"private_comment":"","public_comment":"","obfuscate":false}""",
            request.text()
        )
    }

    @Test
    fun `reads counts that come as strings`() = runTest {
        val administration = backend {
            when {
                it.url.encodedPath.endsWith("/measures") -> json(
                    """[{"key":"new_users","total":"12","previous_total":"4",
                        "data":[{"date":"2026-01-01T00:00:00Z","value":"5"},{"date":"2026-01-02T00:00:00Z","value":"7"}]}]"""
                )

                else -> json("""[{"key":"languages","data":[{"key":"pt","human_key":"Portuguese","value":"30"}]}]""")
            }
        }.administration!!
        val measure = administration.measures(listOf("new_users"), days = 30).single()
        assertEquals(12, measure.total)
        assertEquals(4L, measure.previous)
        assertEquals(listOf(5L, 7L), measure.days)
        val share = administration.dimensions(listOf("languages"), days = 30, limit = 5).single().shares.single()
        assertEquals("Portuguese", share.label)
        assertEquals(30, share.value)
    }

    @Test
    fun `reads links that want to trend, with their own IDs`() = runTest {
        val link = backend {
            json("""[{"id":"4","url":"https://news.test/a","title":"A","requires_review":true}]""")
        }.administration!!.trends(TrendKind.Links).items.single() as TrendCandidate.OfLink
        assertEquals("4", link.id)
        assertEquals("A", link.card.title)
        assertTrue(link.requiresReview)
    }

    @Test
    fun `points to pages of the website for the rest`() {
        val backend = backend { missing() }
        assertEquals("https://home.test/admin/action_logs", backend.webPage(WebPage.AuditLog))
        assertEquals("https://home.test/statuses_cleanup", backend.webPage(WebPage.StatusesCleanup))
    }
}
