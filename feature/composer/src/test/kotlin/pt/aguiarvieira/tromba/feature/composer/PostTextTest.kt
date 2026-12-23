package pt.aguiarvieira.tromba.feature.composer

import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import pt.aguiarvieira.tromba.core.model.Author
import pt.aguiarvieira.tromba.core.model.Mention
import pt.aguiarvieira.tromba.core.model.Post
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.ProfileId

class PostTextTest {
    @Test
    fun `counts the way servers do`() {
        assertEquals(0, countCharacters("", 23))
        assertEquals(5, countCharacters("olá \uD83D\uDC4B", 23))
        assertEquals(4 + 23, countCharacters("see https://example.social/a/very/long/path?with=things&and=more", 23))
        assertEquals("hi @rui".length, countCharacters("hi @rui@away.test", 23))
        assertEquals("a@b.test".length, countCharacters("a@b.test", 23))
    }

    @Test
    fun `a reply addresses everyone but the reader`() {
        val post = Post(
            PostId("1"),
            url = null,
            author = Author(ProfileId("1"), "rui@away.test", "Rui", avatarUrl = null),
            createdAt = Instant.fromEpochSeconds(0),
            mentions = listOf("ana@home.test", "eva@home.test", "rui@away.test").map { Mention(ProfileId(it), it, "") }
        )
        assertEquals("@rui@away.test @eva ", replyMentions(post, reader = "ana@home.test"))
    }
}
