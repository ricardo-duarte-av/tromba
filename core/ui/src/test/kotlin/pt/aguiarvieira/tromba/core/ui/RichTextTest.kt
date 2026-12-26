package pt.aguiarvieira.tromba.core.ui

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.LinkAnnotation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import pt.aguiarvieira.tromba.core.model.CustomEmoji
import pt.aguiarvieira.tromba.core.model.Mention
import pt.aguiarvieira.tromba.core.model.ProfileId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RichTextTest {
    private fun text(html: String) = htmlRichText(html).text.text

    private fun links(rich: RichText) = rich.text.getLinkAnnotations(0, rich.text.length)
        .map { (it.item as LinkAnnotation.Url).url to rich.text.text.substring(it.start, it.end) }

    @Test
    fun `keeps paragraphs, breaks and lists`() {
        assertEquals("One\ntwo\n\nThree", text("<p>One<br>two</p><p>Three</p>"))
        assertEquals("1. a\n2. b", text("<ol><li>a</li><li>b</li></ol>"))
        assertEquals("a & b <c>", text("<p>a &amp; b &lt;c&gt;</p>"))
        assertEquals("", text("<p></p>"))
    }

    @Test
    fun `shortens links the way Mastodon marks them`() {
        val rich = htmlRichText(
            """<a href="https://example.test/a/long/path"><span class="invisible">https://</span>""" +
                """<span class="ellipsis">example.test/a/lo</span><span class="invisible">ng/path</span></a>"""
        )
        assertEquals(listOf("https://example.test/a/long/path" to "example.test/a/lo…"), links(rich))
    }

    @Test
    fun `mentions open in the app and unsafe links do nothing`() {
        val rich = htmlRichText(
            """<a href="https://away.test/@rui">@rui</a> <a href="javascript:alert(1)">x</a> """ +
                """<a href="tromba-profile:1">y</a>""",
            mentions = listOf(Mention(ProfileId("42"), "rui@away.test", "https://away.test/@rui"))
        )
        assertEquals("@rui x y", rich.text.text)
        assertEquals(ProfileId("42"), links(rich).single().first.let(::profileIdFromLink))
        assertNull(profileIdFromLink("https://example.test"))
    }

    @Test
    fun `hashtags open in the app, but only if they look like one`() {
        val rich = htmlRichText(
            """<a href="https://home.test/tags/cafe" class="mention hashtag" rel="tag">#<span>Café</span></a> """ +
                """<a href="https://away.test/tag/x" rel="tag">#../x</a>"""
        )
        val (hashtag, other) = links(rich).map { it.first }
        assertEquals("Café", hashtagFromLink(hashtag))
        assertEquals("https://away.test/tag/x", other)
        assertNull(hashtagFromLink(other))
    }

    @Test
    fun `recognises hashtags from Misskey, which arrive unmarked`() {
        val rich = htmlRichText(
            """<a href="https://away.test/tags/39c3" rel="nofollow noopener" target="_blank">#39c3</a> """ +
                """<a href="https://away.test/tags/caf%C3%A9" rel="nofollow noopener">#Café</a> """ +
                """<a href="https://away.test/tags/dogs" rel="nofollow noopener">#cats</a> """ +
                """<a href="https://away.test/issues/12" rel="nofollow noopener">#12</a>"""
        )
        val targets = links(rich).map { it.first }
        assertEquals(listOf("39c3", "Café", null, null), targets.map(::hashtagFromLink))
        assertEquals(listOf("https://away.test/tags/dogs", "https://away.test/issues/12"), targets.drop(2))
    }

    @Test
    fun `replaces only known emojis`() {
        val rich = plainRichText("Hi :cat: :dog: 12:30:45", listOf(CustomEmoji("cat", "u", "static")))
        assertEquals(mapOf("cat" to "static"), rich.emojis)
        assertEquals("Hi :cat: :dog: 12:30:45", rich.text.text)
    }

    @Test
    fun `hides the quote fallback only when the quote is shown`() {
        val html = """<p class="quote-inline">RE: link</p><p>Text</p>"""
        assertEquals("Text", htmlRichText(html, hideQuoteLink = true).text.text)
        assertEquals("RE: link\n\nText", text(html))
    }

    @Test
    fun `decodes blurhash and rejects broken ones`() {
        val pixels = decodeBlurhash("LEHV6nWB2yk8pyo0adR*.7kCMdnj")!!.toPixelMap()
        // The reference image is a warm grey: every pixel is opaque and mid-toned.
        val centre = pixels[10, 10]
        assertEquals(1f, centre.alpha)
        assertEquals(0.55f, centre.red, 0.2f)
        assertNotNull(decodeBlurhash("00OZZy"))
        listOf("", "abc", "LEHV6nWB2yk8", "LEHV6nWB2yk8pyo0adR*.7kCMdn\"").forEach {
            assertNull(it, decodeBlurhash(it))
        }
    }
}
