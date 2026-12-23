package pt.aguiarvieira.tromba.core.data

import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.NotificationGroup
import pt.aguiarvieira.tromba.core.model.NotificationKind
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.PostId

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationsTest {
    private val backend = FakeBackend("ana")
    private val posts = PostCache()
    private val unread = MutableStateFlow(5)

    private fun group(key: String, post: String) = NotificationGroup(
        key,
        newestId = "id-$key",
        NotificationKind.Favourite,
        Instant.fromEpochSeconds(0),
        listOf(author("rui")),
        count = 1,
        item(post).post
    )

    private fun NotificationList.keys() = state.value.groups?.map { it.key }

    @Test
    fun `seeing everything marks it as read, seeing only mentions does not`() = runTest {
        backend.notifications = Page(listOf(group("b", "2"), group("a", "1")), next = null)
        backend.unread = 1

        val mentions = NotificationList(backend, posts, mentionsOnly = true, unread)
        mentions.refresh()
        assertEquals(emptyList<String>(), backend.calls)
        assertEquals(5, unread.value)

        val all = NotificationList(backend, posts, mentionsOnly = false, unread)
        all.refresh()
        assertEquals(listOf("read id-b"), backend.calls)
        assertEquals(0, unread.value)
        assertEquals(1, all.state.value.new)
    }

    @Test
    fun `older pages join without repeating a group, and deleted posts go`() = runTest(UnconfinedTestDispatcher()) {
        val list = NotificationList(backend, posts, mentionsOnly = false, unread)
        backgroundScope.launch { list.followChanges() }
        backend.notifications = Page(listOf(group("b", "2")), Cursor("older"))
        list.refresh()
        backend.notifications = Page(listOf(group("b", "2"), group("a", "1")), next = null)
        list.loadOlder()
        assertEquals(listOf("b", "a"), list.keys())

        Interactions(backend, posts, backgroundScope).delete(PostId("2")).join()
        assertEquals(listOf("a"), list.keys())
    }
}
