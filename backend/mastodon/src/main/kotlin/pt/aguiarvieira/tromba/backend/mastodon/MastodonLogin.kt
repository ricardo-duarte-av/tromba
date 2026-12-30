package pt.aguiarvieira.tromba.backend.mastodon

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.HttpMethod
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.appendPathSegments
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import java.security.MessageDigest
import java.security.SecureRandom
import kotlin.io.encoding.Base64
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.Credentials
import pt.aguiarvieira.tromba.backend.api.LoginProvider
import pt.aguiarvieira.tromba.backend.api.PendingLogin
import pt.aguiarvieira.tromba.core.model.ServerAddress
import pt.aguiarvieira.tromba.core.model.ServerHost

/** OAuth 2 authorization code flow, with PKCE where the server supports it (Mastodon 4.3 and later). */
public class MastodonLogin(httpClient: HttpClient, private val appName: String, private val appWebsite: String) :
    LoginProvider {
    private val client = mastodonClient(httpClient)
    private val discovery = ServerDiscovery(client)
    private val random = SecureRandom()

    override suspend fun begin(
        address: ServerAddress,
        redirectUri: String,
        signedInTo: Set<ServerHost>,
        administration: Boolean
    ): PendingLogin {
        val host = discovery.find(address)
        val scopes = if (administration) "$SCOPES $ADMIN_SCOPES" else SCOPES
        val app = client.fetch<AppDto> {
            method = HttpMethod.Post
            serverUrl(host, "api/v1/apps")
            setBody(
                FormDataContent(
                    parameters {
                        append("client_name", appName)
                        append("redirect_uris", redirectUri)
                        append("scopes", scopes)
                        append("website", appWebsite)
                    }
                )
            )
        }.first
        val state = randomToken()
        val verifier = if (supportsPkce(host)) randomToken() else null
        val authorizeUrl = URLBuilder(URLProtocol.HTTPS, host.value.substringBefore(':')).apply {
            host.value.substringAfter(':', "").toIntOrNull()?.let { port = it }
            appendPathSegments("oauth", "authorize")
            parameters.append("response_type", "code")
            parameters.append("client_id", app.clientId)
            parameters.append("redirect_uri", redirectUri)
            parameters.append("scope", scopes)
            parameters.append("state", state)
            if (host in signedInTo) parameters.append("force_login", "true")
            if (verifier != null) {
                parameters.append("code_challenge", challenge(verifier))
                parameters.append("code_challenge_method", "S256")
            }
        }.buildString()
        return PendingLogin(
            host = host,
            authorizeUrl = authorizeUrl,
            secrets = buildMap {
                put(CLIENT_ID, app.clientId)
                put(CLIENT_SECRET, app.clientSecret)
                put(REDIRECT_URI, redirectUri)
                put(STATE, state)
                put(SCOPE, scopes)
                verifier?.let { put(VERIFIER, it) }
            }
        )
    }

    override suspend fun complete(pending: PendingLogin, callbackUrl: String): Credentials {
        val query = Url(callbackUrl).parameters
        // Checked first: an answer with the wrong state may have been injected by another app or page.
        if (query["state"] != pending.secrets.getValue(STATE)) {
            throw BackendException.LoginRejected("The answer does not belong to this sign-in")
        }
        val code = query["code"] ?: throw BackendException.LoginRejected(query["error"] ?: "No authorization code")
        val token = client.fetch<TokenDto> {
            method = HttpMethod.Post
            serverUrl(pending.host, "oauth/token")
            setBody(
                FormDataContent(
                    parameters {
                        append("grant_type", "authorization_code")
                        append("code", code)
                        append("client_id", pending.secrets.getValue(CLIENT_ID))
                        append("client_secret", pending.secrets.getValue(CLIENT_SECRET))
                        append("redirect_uri", pending.secrets.getValue(REDIRECT_URI))
                        append("scope", pending.secrets[SCOPE] ?: SCOPES)
                        pending.secrets[VERIFIER]?.let { append("code_verifier", it) }
                    }
                )
            )
        }.first
        return Credentials(
            host = pending.host,
            handleDomain = handleDomain(pending.host),
            accessToken = token.accessToken,
            secrets = pending.secrets.filterKeys { it == CLIENT_ID || it == CLIENT_SECRET }
        )
    }

    override suspend fun revoke(credentials: Credentials) {
        val response = translatingErrors {
            client.post {
                serverUrl(credentials.host, "oauth/revoke")
                setBody(
                    FormDataContent(
                        parameters {
                            append("token", credentials.accessToken)
                            credentials.secrets.forEach { (name, value) -> append(name, value) }
                        }
                    )
                )
            }
        }
        if (!response.status.isSuccess()) throw response.toException()
    }

    private suspend fun handleDomain(host: ServerHost): String {
        val domain = try {
            client.fetch<InstanceDto> { serverUrl(host, "api/v2/instance") }.first.domain
        } catch (_: BackendException) {
            null
        }
        return domain?.takeIf { it.isNotBlank() } ?: host.value
    }

    private suspend fun supportsPkce(host: ServerHost): Boolean = try {
        val metadata = client.fetch<OAuthMetadataDto> {
            serverUrl(host, ".well-known/oauth-authorization-server")
        }.first
        "S256" in metadata.codeChallengeMethods
    } catch (_: BackendException) {
        false
    }

    private fun randomToken(): String = URL_SAFE.encode(ByteArray(32).also(random::nextBytes))

    private companion object {
        // Posting arrives in the next milestone. Asking now saves everyone from signing in again.
        const val SCOPES = "read write push"

        /** Only for staff, who ask for it. The server still checks the role on every request. */
        const val ADMIN_SCOPES = "admin:read admin:write"

        const val CLIENT_ID = "client_id"
        const val CLIENT_SECRET = "client_secret"
        const val REDIRECT_URI = "redirect_uri"
        const val STATE = "state"
        const val VERIFIER = "code_verifier"
        const val SCOPE = "scope"

        val URL_SAFE = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

        fun challenge(verifier: String): String =
            URL_SAFE.encode(MessageDigest.getInstance("SHA-256").digest(verifier.encodeToByteArray()))
    }
}
