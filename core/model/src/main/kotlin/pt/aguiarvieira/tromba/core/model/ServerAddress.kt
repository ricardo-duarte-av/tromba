package pt.aguiarvieira.tromba.core.model

/**
 * What someone enters to sign in. The domain is the one in their handle, which may only delegate to the host the server
 * runs on: `me@example.social` can live on `mastodon.example.social`. Never send API requests to [domain] directly.
 *
 * @property username known when a full handle was entered. Gives the most reliable way to find the server.
 */
public data class ServerAddress(val domain: ServerHost, val username: String? = null) {
    public companion object {
        public fun parse(input: String): ServerAddress? {
            val domain = ServerHost.parse(input) ?: return null
            val username = input.trim()
                .takeUnless { "://" in it }
                ?.removePrefix("@")
                ?.substringBefore('@', missingDelimiterValue = "")
                ?.takeIf { it.isNotEmpty() }
            return ServerAddress(domain, username)
        }
    }
}
