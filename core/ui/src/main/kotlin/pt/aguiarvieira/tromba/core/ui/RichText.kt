package pt.aguiarvieira.tromba.core.ui

import android.net.Uri
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import coil3.compose.AsyncImage
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import pt.aguiarvieira.tromba.core.model.CustomEmoji
import pt.aguiarvieira.tromba.core.model.Mention
import pt.aguiarvieira.tromba.core.model.ProfileId

/** Text that is ready to draw. @property emojis image URL by shortcode, for the emojis that occur in [text]. */
@Immutable
data class RichText(val text: AnnotatedString, val emojis: Map<String, String> = emptyMap()) {
    val isEmpty get() = text.isEmpty()
}

/** Links to people open inside the app. The app's `UriHandler` has to recognise them with [profileIdFromLink]. */
private const val PROFILE_SCHEME = "tromba-profile:"

fun profileIdFromLink(uri: String): ProfileId? =
    if (uri.startsWith(PROFILE_SCHEME)) ProfileId(uri.removePrefix(PROFILE_SCHEME)) else null

/** Hashtags open inside the app too. */
private const val HASHTAG_SCHEME = "tromba-hashtag:"

/** @return the name without the `#`. */
fun hashtagFromLink(uri: String): String? =
    if (uri.startsWith(HASHTAG_SCHEME)) uri.removePrefix(HASHTAG_SCHEME) else null

private const val BROWSER_SCHEME = "tromba-browser:"

/** For when the reader asked for the browser: opens there even what the app could show itself. */
fun browserLink(page: String): String = BROWSER_SCHEME + page

fun pageFromBrowserLink(uri: String): String? =
    if (uri.startsWith(BROWSER_SCHEME)) uri.removePrefix(BROWSER_SCHEME) else null

/** Plain text with custom emojis, such as a display name. */
fun plainRichText(text: String, emojis: List<CustomEmoji>): RichText =
    RichTextBuilder(emojis, emptyList(), hideQuoteLink = false).fromPlain(text)

/**
 * Converts post HTML. Slow enough to matter while scrolling, so call it off the main thread.
 *
 * @param hideQuoteLink drops the link to the quoted post that servers add for apps without quote support.
 */
fun htmlRichText(
    html: String,
    emojis: List<CustomEmoji> = emptyList(),
    mentions: List<Mention> = emptyList(),
    hideQuoteLink: Boolean = false
): RichText {
    if (html.isEmpty()) return RichText(AnnotatedString(""))
    val body = Jsoup.parseBodyFragment(html).body()
    return RichTextBuilder(emojis, mentions, hideQuoteLink).fromHtml(body)
}

private class RichTextBuilder(emojis: List<CustomEmoji>, mentions: List<Mention>, private val hideQuoteLink: Boolean) {
    // Still images: hundreds of animated ones in a timeline would cost far too much.
    private val emojiUrls = emojis.associate { it.shortcode to it.staticUrl }
    private val mentionsByUrl = mentions.filter { it.url.isNotEmpty() }.associate { it.url to it.id }
    private val used = mutableMapOf<String, String>()

    fun fromPlain(text: String): RichText = build { appendWithEmojis(text) }

    fun fromHtml(body: Element): RichText = build { appendChildren(body) }

    private fun build(content: AnnotatedString.Builder.() -> Unit): RichText {
        val text = buildAnnotatedString(content)
        val end = text.text.indexOfLast { !it.isWhitespace() } + 1
        return RichText(if (end == text.length) text else text.subSequence(0, end), used)
    }

    private fun AnnotatedString.Builder.appendWithEmojis(text: String) {
        if (emojiUrls.isEmpty() || ':' !in text) {
            append(text)
            return
        }
        var position = 0
        for (match in SHORTCODE.findAll(text)) {
            val shortcode = match.groupValues[1]
            val url = emojiUrls[shortcode] ?: continue
            append(text.substring(position, match.range.first))
            appendInlineContent(shortcode, match.value)
            used[shortcode] = url
            position = match.range.last + 1
        }
        append(text.substring(position))
    }

    private fun AnnotatedString.Builder.appendChildren(element: Element) = element.childNodes().forEach {
        appendNode(it)
    }

    private fun AnnotatedString.Builder.appendNode(node: Node) {
        when (node) {
            is TextNode -> appendWithEmojis(if (node.isInPre()) node.wholeText else node.text())
            is Element -> appendElement(node)
        }
    }

    private fun AnnotatedString.Builder.appendElement(element: Element) {
        if (element.hasClass("invisible") || (hideQuoteLink && element.hasClass("quote-inline"))) return
        when (element.normalName()) {
            "br" -> append('\n')

            "p", "pre", "blockquote", "ul", "ol", "div" -> appendBlock(element)

            "li" -> {
                val parent = element.parent()
                append(if (parent?.normalName() == "ol") "${element.elementSiblingIndex() + 1}. " else "•  ")
                appendChildren(element)
                append('\n')
            }

            "h1", "h2", "h3", "h4", "h5", "h6" -> appendBlock(element, SpanStyle(fontWeight = FontWeight.Bold))

            "a" -> appendLink(element)

            "strong", "b" -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { appendChildren(element) }

            "em", "i" -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { appendChildren(element) }

            "del", "s" -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { appendChildren(element) }

            "u" -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { appendChildren(element) }

            "code" -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { appendChildren(element) }

            "script", "style" -> Unit

            else -> {
                appendChildren(element)
                // Mastodon shortens links with this class and leaves the dots to the app.
                if (element.hasClass("ellipsis")) append('…')
            }
        }
    }

    private fun AnnotatedString.Builder.appendBlock(element: Element, base: SpanStyle? = null) {
        val style = when (element.normalName()) {
            "pre" -> SpanStyle(fontFamily = FontFamily.Monospace)
            "blockquote" -> SpanStyle(fontStyle = FontStyle.Italic)
            else -> base
        }
        val start = length
        if (style == null) appendChildren(element) else withStyle(style) { appendChildren(element) }
        if (length > start) append("\n\n")
    }

    private fun AnnotatedString.Builder.appendLink(element: Element) {
        val href = element.attr("href")
        val target = mentionsByUrl[href]?.let { PROFILE_SCHEME + it.value }
            ?: hashtag(element)?.let { HASHTAG_SCHEME + it }
            // Never lets a post open anything but a web page.
            ?: href.takeIf(::isWebLink)
        if (target == null) {
            appendChildren(element)
        } else {
            withLink(LinkAnnotation.Url(target)) { appendChildren(element) }
        }
    }

    /** Servers mark hashtags in different ways. The text decides, so that a link is never disguised as a hashtag. */
    private fun hashtag(element: Element): String? {
        val name = HASHTAG.matchEntire(element.text().trim())?.groupValues?.get(1) ?: return null
        val marked = element.hasClass("hashtag") || element.attr("rel") == "tag"
        return name.takeIf { marked || isHashtagPage(element.attr("href"), name) }
    }

    /** Misskey marks hashtags only with `rel`, which Mastodon replaces when it passes the post on. */
    private fun isHashtagPage(href: String, name: String): Boolean {
        if (!isWebLink(href)) return false
        val path = Uri.parse(href).pathSegments.takeLast(2)
        return path.size == 2 && path[0] in HASHTAG_PATHS && path[1].equals(name, ignoreCase = true)
    }

    private fun isWebLink(href: String) = href.startsWith("https://", true) || href.startsWith("http://", true)

    private fun TextNode.isInPre() = generateSequence(parent()) { it.parent() }.any { it.nodeName() == "pre" }

    private companion object {
        val SHORTCODE = Regex(":([A-Za-z0-9_]+):")
        val HASHTAG = Regex("""#([\p{L}\p{M}\p{N}_·・\u200c]+)""")
        val HASHTAG_PATHS = setOf("tag", "tags")
    }
}

@Composable
fun RichText(
    richText: RichText,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    maxLines: Int = Int.MAX_VALUE
) {
    val inlineContent = remember(richText.emojis) {
        richText.emojis.mapValues { (shortcode, url) ->
            InlineTextContent(Placeholder(1.25.em, 1.25.em, PlaceholderVerticalAlign.TextCenter)) {
                AsyncImage(model = stillImage(url), contentDescription = shortcode)
            }
        }
    }
    Text(
        text = richText.text,
        modifier = modifier,
        style = style,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        inlineContent = inlineContent
    )
}
