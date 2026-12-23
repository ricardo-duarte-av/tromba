package pt.aguiarvieira.tromba.core.model

import kotlin.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class FilterTest {
    @Test
    fun `a filter applies in its contexts and never to own posts`() {
        val filter = FilterMatch("Sports", FilterAction.Warn, setOf(FilterContext.Home))
        val post = Post(
            PostId("1"),
            url = null,
            author = Author(ProfileId("ana"), "ana@home.test", "Ana", avatarUrl = null),
            createdAt = Instant.fromEpochSeconds(0),
            filters = listOf(filter)
        )
        assertEquals(listOf(filter), post.filtersIn(FilterContext.Home, ProfileId("rui")))
        assertEquals(emptyList<FilterMatch>(), post.filtersIn(FilterContext.Thread, ProfileId("rui")))
        assertEquals(emptyList<FilterMatch>(), post.filtersIn(FilterContext.Home, ProfileId("ana")))
    }
}
