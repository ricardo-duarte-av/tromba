package pt.aguiarvieira.tromba.core.model

import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class InteractionTest {
    private val post = Post(
        PostId("1"),
        url = null,
        author = Author(ProfileId("a"), "a@home.test", "A", avatarUrl = null),
        createdAt = Instant.fromEpochSeconds(0),
        boosts = 4
    )

    @Test
    fun `marking counts once and can be undone`() {
        val boosted = post.withMark(PostMark.Boost, on = true)
        assertEquals(5, boosted.boosts)
        assertEquals(boosted, boosted.withMark(PostMark.Boost, on = true))
        assertEquals(post, boosted.withMark(PostMark.Boost, on = false))
    }

    @Test
    fun `a vote is counted once and keeps hidden results hidden`() {
        val poll = Poll(
            "p",
            listOf(Poll.Option("A", 1), Poll.Option("B", null)),
            votes = 1,
            voters = 1,
            multiple = true,
            expired = false,
            expiresAt = null
        )
        val voted = poll.withVote(listOf(0, 1))
        assertEquals(listOf(2, null), voted.options.map { it.votes })
        assertEquals(3, voted.votes)
        assertEquals(2, voted.voters)
        assertEquals(voted, voted.withVote(listOf(0)))
    }
}
