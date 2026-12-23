package pt.aguiarvieira.tromba.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ServerHostTest {
    @Test
    fun `accepts the forms people type or paste`() {
        val inputs =
            listOf(
                "example.social",
                "  Example.Social ",
                "https://example.social",
                "https://example.social/about",
                "@me@example.social",
                "me@example.social"
            )
        inputs.forEach { assertEquals(it, "example.social", ServerHost.parse(it)?.value) }
    }

    @Test
    fun `keeps ports and international names`() {
        assertEquals("localhost.test:3000", ServerHost.parse("localhost.test:3000")?.value)
        assertEquals("exämple.social", ServerHost.parse("exämple.social")?.value)
    }

    @Test
    fun `rejects input that is not a host`() {
        listOf("", "mastodon", "two words.social", "-bad.social", "a..b", "https://").forEach {
            assertNull(it, ServerHost.parse(it))
        }
    }
}
