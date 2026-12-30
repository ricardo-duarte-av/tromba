package pt.aguiarvieira.tromba.core.model

import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsTest {
    private val ana = Author(ProfileId("ana"), "ana@home.test", "Ana", avatarUrl = null)
    private val rui = Author(ProfileId("rui"), "rui@away.test", "Rui", avatarUrl = null)

    private fun post(replyTo: Author? = null) = Post(
        PostId("1"),
        url = null,
        author = ana,
        createdAt = Instant.fromEpochSeconds(0),
        replyToId = replyTo?.let { PostId("0") },
        replyToAuthorId = replyTo?.id
    )

    @Test
    fun `home leaves out boosts and replies to others, but keeps threads`() {
        val settings = Settings(homeBoosts = false, homeReplies = false)
        assertTrue(settings.hidesOnHome(TimelineItem(PostId("b"), post(), boostedBy = rui)))
        assertTrue(settings.hidesOnHome(TimelineItem(PostId("1"), post(replyTo = rui))))
        assertFalse(settings.hidesOnHome(TimelineItem(PostId("1"), post(replyTo = ana))))
        assertFalse(settings.hidesOnHome(TimelineItem(PostId("1"), post())))
        assertFalse(Settings().hidesOnHome(TimelineItem(PostId("b"), post(replyTo = rui), boostedBy = rui)))
    }

    @Test
    fun `follows the account where the reader left it to the server`() {
        val server = ReadingDefaults(SensitiveMedia.ShowAll, expandSpoilers = true)
        assertEquals(SensitiveMedia.ShowAll, Settings().mediaShowing(server))
        assertTrue(Settings().expandsSpoilers(server))
        val own = Settings(sensitiveMedia = SensitiveMedia.HideAll, spoilers = Spoilers.Hide)
        assertEquals(SensitiveMedia.HideAll, own.mediaShowing(server))
        assertFalse(own.expandsSpoilers(server))
    }
}
