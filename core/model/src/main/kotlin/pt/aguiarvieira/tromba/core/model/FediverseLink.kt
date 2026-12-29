package pt.aguiarvieira.tromba.core.model

import java.net.URLDecoder

/**
 * Whether a web address has the shape of a post or profile on some fediverse server. Only the reader's server can tell
 * for sure, so this decides which addresses are worth asking it about, and which can go to the browser at once.
 */
public fun looksLikeFediverseLink(url: String): Boolean {
    val (host, path) = ADDRESS.matchEntire(url)?.destructured ?: return false
    if (host.lowercase().removePrefix("www.").removePrefix("m.") in OTHER_SITES) return false
    return PATHS.any { it.matches(path) }
}

/** The first web address in shared text, which browsers often send together with the page's title. */
public fun sharedLink(text: String): String? = SHARED.find(text)?.value

/**
 * The hashtag a Mastodon or Misskey hashtag page shows, without the `#`. Only for addresses the reader chose to open in
 * the app, because other sites have pages at `/tags/` too.
 */
public fun hashtagFromAddress(url: String): String? {
    val name = TAG.matchEntire(url)?.groupValues?.get(1) ?: return null
    return URLDecoder.decode(name.replace("+", "%2B"), Charsets.UTF_8).takeIf { it.isNotBlank() }
}

private val TAG = Regex("""https?://[^/?#@]+/tags/([^/?#]+)/?(?:[?#].*)?""", RegexOption.IGNORE_CASE)

private val SHARED = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)

private val ADDRESS = Regex("""https?://([^/?#@]+)(/[^?#]*)(?:[?#].*)?""", RegexOption.IGNORE_CASE)

/** Big sites that also write names with an @ in front, but are not part of the fediverse. */
private val OTHER_SITES = setOf("youtube.com", "tiktok.com", "medium.com")

private const val NAME = """[\w.-]+(?:@[\w.-]+)?"""

private val PATHS = listOf(
    // Mastodon, GoToSocial, Misskey, Pixelfed and Threads
    """/@$NAME(?:/(?:statuses/|post/)?\w+)?""",
    """(?:/ap)?/users/$NAME(?:/statuses/\w+)?""",
    """/p/$NAME/\d+""",
    // Misskey, Pleroma and Akkoma
    """/(?:notes|notice)/\w+""",
    """/(?:objects|activities)/[\w-]+""",
    // Lemmy and PeerTube
    """/(?:post|comment)/\d+""",
    """/(?:w|videos/watch)/[\w-]+"""
).map { Regex("$it/?") }
