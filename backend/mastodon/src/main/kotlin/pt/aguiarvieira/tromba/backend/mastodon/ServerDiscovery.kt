package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.request
import io.ktor.http.Url
import io.ktor.http.isSuccess
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.model.ServerAddress
import pt.aguiarvieira.tromba.core.model.ServerHost

/**
 * Finds the host a server really runs on, starting from the domain people have in their handle.
 *
 * Domains delegate in different ways and often implement only one of them. WebFinger is the one that federation itself
 * depends on, so it comes first; the others cover proxies that answer WebFinger without redirecting.
 */
internal class ServerDiscovery(private val client: HttpClient) {
    suspend fun find(address: ServerAddress): ServerHost {
        val domain = address.domain
        val candidates = sequenceOf<suspend () -> ServerHost?>(
            { address.username?.let { hostOfAccount(domain, it) } },
            { domain },
            { webFingerRedirect(domain) },
            { nodeInfoHost(domain) },
            { hostMetaHost(domain) }
        )
        val rejected = mutableSetOf<ServerHost>()
        var software: String? = null
        for (candidate in candidates) {
            val host = quietly { candidate() } ?: continue
            if (host in rejected) continue
            if (quietly { servesApi(host) } == true) return host
            rejected += host
            software = software ?: quietly { softwareName(host) }
        }
        // Tells a wrong address apart from having no connection at all.
        if (software == null) translatingErrors { client.get { serverUrl(domain, "") } }
        throw BackendException.UnsupportedServer(software)
    }

    /** The server names the account's own ActivityPub address, which is on the host we are looking for. */
    private suspend fun hostOfAccount(domain: ServerHost, username: String): ServerHost? =
        webFinger(domain, username).links
            .firstOrNull { it.rel == "self" && "json" in it.type }
            ?.href
            ?.let(::hostOf)

    /** Works for an unknown account too: the redirect itself reveals the host, whatever it answers. */
    private suspend fun webFingerRedirect(domain: ServerHost): ServerHost? = translatingErrors {
        client.get { webFingerUrl(domain, domain.value) }
    }.request.url.let { hostOf(it.toString()) }

    private suspend fun webFinger(domain: ServerHost, username: String): WebFingerDto {
        val response = translatingErrors { client.get { webFingerUrl(domain, username) } }
        if (!response.status.isSuccess()) throw response.toException()
        // Served as application/jrd+json, which JSON content negotiation does not recognise.
        return translatingErrors { mastodonJson.decodeFromString(response.bodyAsText()) }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.webFingerUrl(domain: ServerHost, username: String) {
        serverUrl(domain, ".well-known/webfinger")
        url.parameters["resource"] = "acct:$username@$domain"
    }

    private suspend fun nodeInfoHost(domain: ServerHost): ServerHost? = nodeInfoUrl(domain)?.let(::hostOf)

    private suspend fun hostMetaHost(domain: ServerHost): ServerHost? {
        val response = translatingErrors { client.get { serverUrl(domain, ".well-known/host-meta") } }
        // The same file also serves other protocols, so only the WebFinger link counts.
        val link = XRD_LINK.findAll(response.bodyAsText()).firstOrNull { LRDD in it.value } ?: return null
        return TEMPLATE.find(link.value)?.groupValues?.get(1)?.let(::hostOf)
    }

    private suspend fun servesApi(host: ServerHost): Boolean = try {
        client.fetch<InstanceDto> { serverUrl(host, "api/v2/instance") }
        true
    } catch (_: BackendException.NotFound) {
        client.fetch<InstanceDto> { serverUrl(host, "api/v1/instance") }
        true
    }

    private suspend fun softwareName(host: ServerHost): String? {
        val url = nodeInfoUrl(host) ?: return null
        val owner = hostOf(url) ?: return null
        return client.fetch<NodeInfoDto> { serverUrl(owner, Url(url).encodedPath.trimStart('/')) }.first.software.name
    }

    private suspend fun nodeInfoUrl(host: ServerHost): String? =
        client.fetch<NodeInfoIndexDto> { serverUrl(host, ".well-known/nodeinfo") }.first.links
            .lastOrNull { "nodeinfo.diaspora.software" in it.rel }
            ?.href

    /** Only accepts HTTPS, so that delegation can never lead to an unencrypted server. */
    private fun hostOf(url: String): ServerHost? =
        if (url.startsWith("https://", ignoreCase = true)) ServerHost.parse(url) else null

    /** Any step may fail simply because the domain does not support it. */
    private suspend fun <T> quietly(block: suspend () -> T): T? = try {
        block()
    } catch (_: BackendException) {
        null
    }

    private companion object {
        val XRD_LINK = Regex("<Link[^>]*>")
        val TEMPLATE = Regex("""template=["']([^"']+)["']""")
        val LRDD = Regex("""rel=["']lrdd["']""")

        operator fun String.contains(regex: Regex) = regex.containsMatchIn(this)
    }
}
