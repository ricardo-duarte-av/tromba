package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlin.io.encoding.Base64
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.model.ServerAddress
import pt.aguiarvieira.tromba.core.model.ServerHost

class MastodonLoginTest {
    private val address = ServerAddress.parse("home.test")!!
    private var oauthMetadata: String? = """{"code_challenge_methods_supported":["S256"]}"""
    private val forms = mutableMapOf<String, String>()

    private val login = MastodonLogin(
        HttpClient(
            MockEngine { request ->
                val path = request.url.encodedPath
                forms[path] = request.body.toByteArray().decodeToString()
                val body = when (path) {

                    "/.well-known/oauth-authorization-server" -> oauthMetadata
                    "/api/v2/instance" -> """{"domain":"short.test"}"""
                    "/oauth/revoke" -> "{}"
                    "/api/v1/apps" -> """{"client_id":"id","client_secret":"secret"}"""
                    "/oauth/token" -> """{"access_token":"token"}"""
                    else -> null
                }
                respond(
                    body.orEmpty(),
                    if (body == null) HttpStatusCode.NotFound else HttpStatusCode.OK,
                    headersOf(HttpHeaders.ContentType, "application/json")
                )
            }
        ),
        appName = "Tromba",
        appWebsite = "https://example.test"
    )

    @Test
    fun `signs in with a matching PKCE challenge`() = runTest {
        val pending = login.begin(address, REDIRECT)
        val query = Url(pending.authorizeUrl).parameters
        val credentials = login.complete(pending, "$REDIRECT?code=abc&state=${query["state"]}")

        assertEquals("token", credentials.accessToken)
        assertEquals("short.test", credentials.handleDomain)
        val form = parseQueryString(forms.getValue("/oauth/token"))
        assertEquals("abc", form["code"])
        val hash = java.security.MessageDigest.getInstance("SHA-256").digest(form["code_verifier"]!!.toByteArray())
        assertEquals(Base64.UrlSafe.encode(hash).trimEnd('='), query["code_challenge"])
    }

    @Test
    fun `revoking identifies the app and the token`() = runTest {
        val pending = login.begin(address, REDIRECT)
        val state = Url(pending.authorizeUrl).parameters["state"]
        login.revoke(login.complete(pending, "$REDIRECT?code=abc&state=$state"))
        assertEquals(
            setOf("token" to "token", "client_id" to "id", "client_secret" to "secret"),
            parseQueryString(forms.getValue("/oauth/revoke")).entries().map { it.key to it.value.single() }.toSet()
        )
    }

    @Test
    fun `asks for moderation only for staff who allow it`() = runTest {
        val usual = login.begin(address, REDIRECT)
        assertEquals("read write push", Url(usual.authorizeUrl).parameters["scope"])

        val staff = login.begin(address, REDIRECT, administration = true)
        val scope = "read write push admin:read admin:write"
        assertEquals(scope, Url(staff.authorizeUrl).parameters["scope"])
        assertEquals(scope, parseQueryString(forms.getValue("/api/v1/apps"))["scopes"])
        login.complete(staff, "$REDIRECT?code=abc&state=${Url(staff.authorizeUrl).parameters["state"]}")
        assertEquals(scope, parseQueryString(forms.getValue("/oauth/token"))["scope"])
    }

    @Test
    fun `works without PKCE on older servers`() = runTest {
        oauthMetadata = null
        val pending = login.begin(address, REDIRECT)
        assertNull(Url(pending.authorizeUrl).parameters["code_challenge"])
    }

    @Test
    fun `asks who is signing in when the server already has an account here`() = runTest {
        suspend fun forced(vararg hosts: String): String? {
            val pending = login.begin(address, REDIRECT, hosts.mapNotNull(ServerHost::parse).toSet())
            return Url(pending.authorizeUrl).parameters["force_login"]
        }
        assertNull(forced())
        assertNull(forced("away.test"))
        assertEquals("true", forced("away.test", "home.test"))
    }

    @Test
    fun `rejects a forged or declined answer`() {
        listOf("code=abc&state=forged", "code=abc").forEach { query ->
            assertThrows(BackendException.LoginRejected::class.java) {
                runTest { login.complete(login.begin(address, REDIRECT), "$REDIRECT?$query") }
            }
        }
        assertThrows(BackendException.LoginRejected::class.java) {
            runTest {
                val pending = login.begin(address, REDIRECT)
                val state = Url(pending.authorizeUrl).parameters["state"]
                login.complete(pending, "$REDIRECT?error=access_denied&state=$state")
            }
        }
    }

    private companion object {
        const val REDIRECT = "app.test://oauth"
    }
}
