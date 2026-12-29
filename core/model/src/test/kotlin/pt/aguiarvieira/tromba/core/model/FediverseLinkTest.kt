package pt.aguiarvieira.tromba.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FediverseLinkTest {
    @Test
    fun `recognises posts and profiles of different servers`() = listOf(
        "https://example.social/ap/users/116321700013899979/statuses/117838050133675090",
        "https://example.social/users/ana/statuses/117838050133675090",
        "https://example.social/@ana/117838050133675090",
        "https://example.social/@rui@away.test/117838050133675090?lang=pt#reply",
        "https://example.social/@ana/statuses/01HZX5N8Q2",
        "https://EXAMPLE.social/@ana",
        "https://example.social/@ana/",
        "https://misskey.test/notes/9xk2abc",
        "https://pleroma.test/notice/AbCdEf123",
        "https://akkoma.test/objects/0d7f2c1a-1b2c-4d5e-8f90-123456789abc",
        "https://pixelfed.test/p/ana/123456789",
        "https://lemmy.test/post/12345",
        "https://peertube.test/w/kkGMgK9ZtnKfYAgnEtQxbv"
    ).forEach { assertTrue(it, looksLikeFediverseLink(it)) }

    @Test
    fun `leaves other pages to the browser`() = listOf(
        "https://example.com",
        "https://example.com/",
        "https://example.com/2026/12/23/an-article",
        "https://www.youtube.com/@channel",
        "https://medium.com/@someone/a-long-title-0123456789ab",
        "https://blog.test/@someone/a-long-title-0123456789ab",
        "https://github.com/someone/project/issues/12",
        "https://example.com/?next=/@ana/123",
        "https://example.com/tags/cats",
        "tromba-profile:1",
        "not an address"
    ).forEach { assertFalse(it, looksLikeFediverseLink(it)) }

    @Test
    fun `finds the link in shared text`() {
        assertEquals("https://example.social/@ana/1", sharedLink("https://example.social/@ana/1"))
        val shared = "Ana (@ana@example.social)\nhttps://example.social/@ana/1 "
        assertEquals("https://example.social/@ana/1", sharedLink(shared))
        assertNull(sharedLink("No address here"))
    }

    @Test
    fun `reads the hashtag of a hashtag page`() {
        assertEquals("fediverse", hashtagFromAddress("https://example.social/tags/fediverse"))
        assertEquals("café", hashtagFromAddress("https://example.social/tags/caf%C3%A9/?lang=pt"))
        assertNull(hashtagFromAddress("https://example.social/tags/"))
        assertNull(hashtagFromAddress("https://example.social/tags/fediverse/followers"))
        assertNull(hashtagFromAddress("https://example.social/@ana"))
    }
}
