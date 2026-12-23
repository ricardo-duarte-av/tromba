package pt.aguiarvieira.tromba.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerAddressTest {
    @Test
    fun `keeps the username of a full handle`() {
        val expected = mapOf(
            "example.social" to null,
            "https://example.social/@me" to null,
            "me@example.social" to "me",
            " @me@Example.social " to "me",
            "@example.social" to null
        )
        assertEquals(expected, expected.mapValues { (input, _) -> ServerAddress.parse(input)?.username })
        assertEquals(setOf("example.social"), expected.keys.map { ServerAddress.parse(it)?.domain?.value }.toSet())
    }
}
