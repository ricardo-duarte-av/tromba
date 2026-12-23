package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.model.ServerAddress

class ServerDiscoveryTest {
    /** Answers by `host/path`. A value starting with `->` redirects; anything missing is an HTML 404. */
    private val web = mutableMapOf<String, String>()
    private var offline = false

    private val discovery = ServerDiscovery(
        mastodonClient(
            HttpClient(
                MockEngine { request ->
                    if (offline) throw IOException("no network")
                    val body = web[request.url.host + request.url.encodedPath]
                    when {
                        body == null -> respond(
                            "<html>",
                            HttpStatusCode.NotFound,
                            headersOf(HttpHeaders.ContentType, "text/html")
                        )

                        body.startsWith("->") -> respond(
                            "",
                            HttpStatusCode.MovedPermanently,
                            headersOf(HttpHeaders.Location, body.removePrefix("->"))
                        )

                        else -> respond(body, headers = headersOf(HttpHeaders.ContentType, "application/json"))
                    }
                }
            )
        )
    )

    private fun find(input: String) = runBlocking { discovery.find(ServerAddress.parse(input)!!).value }

    private fun failure(input: String) = assertThrows(BackendException::class.java) { find(input) }

    private fun runServer(host: String) {
        web["$host/api/v2/instance"] = """{"domain":"example.test"}"""
    }

    @Test
    fun `uses a server that runs on its own domain`() {
        runServer("example.test")
        assertEquals("example.test", find("example.test"))
    }

    /** NodeInfo and the API are missing on the bare domain, and host-meta belongs to XMPP. */
    @Test
    fun `follows a domain that only redirects WebFinger`() {
        runServer("social.example.test")
        web["example.test/.well-known/webfinger"] = "->https://social.example.test/.well-known/webfinger"
        web["example.test/.well-known/host-meta"] =
            "<XRD><Link rel='urn:xmpp:alt-connections:xbosh' href='https://example.test/bosh'/></XRD>"
        assertEquals("social.example.test", find("example.test"))
        assertEquals("social.example.test", find("@me@example.test"))
    }

    @Test
    fun `believes the account's own address over a server on the bare domain`() {
        runServer("example.test")
        runServer("social.example.test")
        web["example.test/.well-known/webfinger"] =
            """{"links":[{"rel":"self","type":"application/activity+json","href":"https://social.example.test/u/1"}]}"""
        assertEquals("social.example.test", find("me@example.test"))
    }

    @Test
    fun `falls back to NodeInfo and host-meta`() {
        runServer("social.example.test")
        web["example.test/.well-known/nodeinfo"] =
            """{"links":[{"rel":"http://nodeinfo.diaspora.software/ns/schema/2.0",
                "href":"https://social.example.test/nodeinfo/2.0"}]}"""
        assertEquals("social.example.test", find("example.test"))

        web.remove("example.test/.well-known/nodeinfo")
        web["example.test/.well-known/host-meta"] =
            """<XRD><Link rel="lrdd" template="https://social.example.test/.well-known/webfinger?resource={uri}"/></XRD>"""
        assertEquals("social.example.test", find("example.test"))
    }

    @Test
    fun `never follows delegation to plain HTTP`() {
        runServer("social.example.test")
        web["example.test/.well-known/webfinger"] =
            """{"links":[{"rel":"self","type":"application/activity+json","href":"http://social.example.test/u/1"}]}"""
        assertNull((failure("me@example.test") as BackendException.UnsupportedServer).software)
    }

    @Test
    fun `accepts servers that only have the older API`() {
        web["example.test/api/v1/instance"] = """{"uri":"example.test"}"""
        assertEquals("example.test", find("example.test"))
    }

    @Test
    fun `names the software it cannot talk to, also behind delegation`() {
        web["example.test/.well-known/webfinger"] = "->https://mk.example.test/.well-known/webfinger"
        web["mk.example.test/.well-known/nodeinfo"] =
            """{"links":[{"rel":"http://nodeinfo.diaspora.software/ns/schema/2.0",
                "href":"https://mk.example.test/nodeinfo/2.0"}]}"""
        web["mk.example.test/nodeinfo/2.0"] = """{"software":{"name":"misskey"}}"""
        assertEquals("misskey", (failure("example.test") as BackendException.UnsupportedServer).software)
    }

    @Test
    fun `tells being offline apart from a wrong address`() {
        offline = true
        assertEquals(BackendException.Offline::class.java, failure("example.test").javaClass)
    }
}
