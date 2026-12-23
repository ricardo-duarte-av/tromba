package pt.aguiarvieira.tromba.core.data

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.TimelineSource

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class InteractionsTest {
    private val backend = FakeBackend("ana")
    private val posts = PostCache()
    private val forgotten = mutableListOf<String>()

    private fun timelineTest(block: suspend TestScope.(Timeline, Interactions) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            backend.pages += Page(listOf(item("2"), item("1")), next = null)
            val timeline = Timeline(backend, TimelineSource.Local, ProfileId("me"), posts, cache = null)
            backgroundScope.launch { timeline.followChanges() }
            timeline.refresh()
            block(timeline, Interactions(backend, posts, backgroundScope) { forgotten += it })
        }

    private fun Timeline.favourited() = entries.value.orEmpty()
        .filterIsInstance<TimelineEntry.Item>()
        .filter { it.item.post.favourited }
        .map { it.item.id.value }

    @Test
    fun `shows a mark at once and takes it back when refused`() = timelineTest { timeline, interactions ->
        val verdict = CompletableDeferred<Boolean>().also { backend.verdict = it }
        val job = interactions.mark(PostId("1"), PostMark.Favourite, on = true)
        assertEquals(listOf("1"), timeline.favourited())
        assertTrue(posts[PostId("1")]!!.favourited)

        verdict.complete(false)
        job.join()
        assertEquals(emptyList<String>(), timeline.favourited())
        assertFalse(posts[PostId("1")]!!.favourited)
        assertTrue(interactions.events.first() is InteractionEvent.Failed)
    }

    @Test
    fun `sends quick taps in order and shows the last`() = timelineTest { timeline, interactions ->
        val verdict = CompletableDeferred<Boolean>().also { backend.verdict = it }
        interactions.mark(PostId("1"), PostMark.Favourite, on = true)
        val last = interactions.mark(PostId("1"), PostMark.Favourite, on = false)
        assertEquals(listOf("Favourite 1 true"), backend.calls)

        verdict.complete(true)
        last.join()
        assertEquals(listOf("Favourite 1 true", "Favourite 1 false"), backend.calls)
        assertEquals(emptyList<String>(), timeline.favourited())
    }

    @Test
    fun `a reply is counted and a deleted post disappears`() = timelineTest { timeline, interactions ->
        assertTrue(interactions.publish(NewPost("hi", replyTo = PostId("1")), "key"))
        assertEquals(1, posts[PostId("1")]!!.replies)

        interactions.delete(PostId("1")).join()
        assertEquals(listOf("item:2"), timeline.entries.value?.map { it.key })
    }

    @Test
    fun `an edit shows everywhere, and its draft goes only once it is accepted`() = timelineTest { timeline, actions ->
        fun texts() = timeline.entries.value.orEmpty().map { (it as TimelineEntry.Item).item.post.contentHtml }

        backend.verdict = CompletableDeferred(false)
        assertFalse(actions.edit(PostId("1"), NewPost("new"), "draft"))
        assertEquals(listOf("", ""), texts())
        assertEquals(emptyList<String>(), forgotten)

        backend.verdict = null
        assertTrue(actions.edit(PostId("1"), NewPost("new"), "draft"))
        assertEquals(listOf("", "new"), texts())
        assertEquals(listOf("draft"), forgotten)
    }

    @Test
    fun `muting hides someone from timelines but not from their profile`() = timelineTest { timeline, interactions ->
        backend.pages += Page(listOf(item("1")), next = null)
        val profile = Timeline(backend, TimelineSource.ProfilePosts(ProfileId("ana")), ProfileId("me"), posts, null)
        backgroundScope.launch { profile.followChanges() }
        profile.refresh()

        interactions.change(ProfileId("ana"), RelationshipChange.Mute, on = true).join()
        assertEquals(emptyList<TimelineEntry>(), timeline.entries.value)
        assertEquals(1, profile.entries.value?.size)
    }
}
