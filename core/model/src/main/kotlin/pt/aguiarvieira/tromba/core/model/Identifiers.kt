package pt.aguiarvieira.tromba.core.model

import kotlinx.serialization.Serializable

/** Host name of a fediverse server, always lowercase and without scheme or path. */
@Serializable
@JvmInline
public value class ServerHost private constructor(public val value: String) {
    override fun toString(): String = value

    public companion object {
        /** Accepts what people type or paste: `Example.Social`, `https://example.social/about`, `@me@example.social`. */
        public fun parse(input: String): ServerHost? {
            val host =
                input
                    .trim()
                    .substringAfter("://")
                    .substringBefore('/')
                    .substringAfterLast('@')
                    .lowercase()
            return if (HOST_PATTERN.matches(host)) ServerHost(host) else null
        }

        private val HOST_PATTERN =
            Regex(
                """[\p{L}\p{N}]([\p{L}\p{N}-]*[\p{L}\p{N}])?(\.[\p{L}\p{N}]([\p{L}\p{N}-]*[\p{L}\p{N}])?)+(:\d{1,5})?"""
            )
    }
}

/**
 * Post identifier as issued by one server. Formats differ between implementations (snowflake, ULID, AID), so treat it
 * as opaque: never parse it, sort by it or do arithmetic on it.
 */
@Serializable
@JvmInline
public value class PostId(public val value: String)

/** Account identifier as issued by one server. Opaque, like [PostId]. */
@Serializable
@JvmInline
public value class ProfileId(public val value: String)

/** Where the next page starts. Only the backend that issued it can read it. */
@Serializable
@JvmInline
public value class Cursor(public val value: String)
