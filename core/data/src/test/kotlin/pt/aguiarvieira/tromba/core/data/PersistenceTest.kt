package pt.aguiarvieira.tromba.core.data

import androidx.room3.Room
import androidx.sqlite.driver.AndroidSQLiteDriver
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.backend.api.PushSubscription
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.NotificationGroup
import pt.aguiarvieira.tromba.core.model.NotificationKind
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.ServerAddress
import pt.aguiarvieira.tromba.core.model.ServerHost
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.model.Visibility
import pt.aguiarvieira.tromba.core.model.WritingTask

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PersistenceTest {
    private val database = Room.inMemoryDatabaseBuilder<TrombaDatabase>(RuntimeEnvironment.getApplication())
        .setDriver(AndroidSQLiteDriver())
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private val login = FakeLogin()
    private val backends = mutableMapOf<String, FakeBackend>()
    private val accounts = AccountRepository(
        database.accounts(),
        FakeSecretBox,
        login,
        { credentials -> backends.getOrPut(credentials.accessToken) { FakeBackend(credentials.accessToken) } },
        scope
    )
    private val drafts = DraftRepository(database.drafts(), scope)
    private val timelines = TimelineRepository(database.home(), drafts, scope)

    @After
    fun close() {
        scope.cancel()
        database.close()
    }

    private suspend fun signIn(name: String): Session {
        accounts.beginLogin(ServerAddress.parse("home.test")!!, "app://oauth")
        accounts.completeLogin(name)
        return activeSession(name)
    }

    private suspend fun activeSession(name: String) = accounts.session.filterIsInstance<SessionState.Active>()
        .first { it.session.account.displayName == name }.session

    @Test
    fun `background checks announce each unread notification once`() = runBlocking {
        val session = signIn("ana")
        val backend = backends.getValue("ana")
        val notifications = NotificationRepository(timelines, database.delivery())
        val announced = mutableListOf<String>()
        suspend fun check(unread: Int, vararg ids: String) {
            backend.unread = unread
            backend.notifications = Page(ids.map { notification(it) }, next = null)
            announced.clear()
            notifications.check(session) { groups -> announced += groups.map { it.newestId } }
        }

        check(unread = 1, "1")
        assertEquals("what was there before is not news", emptyList<String>(), announced)
        check(unread = 3, "3", "2", "1")
        assertEquals(listOf("3", "2"), announced)
        assertEquals(3, notifications.unread(session.account).value)
        check(unread = 3, "3", "2", "1")
        assertEquals(emptyList<String>(), announced)
        check(unread = 1, "5", "4", "3")
        assertEquals("4 was read elsewhere", listOf("5"), announced)

        val subscription = PushSubscription("https://push.test/1", "key", "auth")
        backend.canPush = false
        notifications.startPush(session, subscription)
        assertEquals(emptyList<String>(), notifications.pushed.first())
        backend.canPush = true
        notifications.startPush(session, subscription)
        assertEquals(listOf(session.account.key), notifications.pushed.first())
        accounts.signOut(session.account)
        assertEquals(emptyList<String>(), notifications.pushed.first())
    }

    private fun notification(id: String) = NotificationGroup(
        key = "group-$id",
        newestId = id,
        kind = NotificationKind.Mention,
        at = Instant.fromEpochSeconds(0),
        people = emptyList(),
        count = 1,
        post = null
    )

    @Test
    fun `signs in, switches and signs out`() = runBlocking {
        val ana = signIn("ana")
        assertEquals(emptySet<ServerHost>(), login.signedInTo)
        signIn("rui")
        assertEquals(setOf(ServerHost.parse("home.test")), login.signedInTo)
        val handles = listOf("ana@home.test", "rui@home.test")
        assertEquals(handles, accounts.accounts.first().map { it.handle })
        assertEquals(handles, accounts.sessions.first().map { it.account.handle })

        accounts.switchTo(ana.account)
        activeSession("ana")
        accounts.signOut(ana.account)
        val rui = activeSession("rui")
        accounts.signOut(rui.account)
        accounts.session.first { it == SessionState.SignedOut }
        Unit
    }

    @Test
    fun `staff sign the same account in again to moderate`() = runBlocking {
        signIn("ana")
        val account = accounts.accounts.first().single()
        accounts.beginAdministration(account, "app://oauth")
        assertTrue(login.administration)
        // Nobody else is signed in there, so the browser need not ask who signs in.
        assertEquals(emptySet<ServerHost>(), login.signedInTo)
        accounts.completeLogin("ana")
        assertEquals(listOf(account.key), accounts.accounts.first().map { it.key })
    }

    @Test
    fun `counts what is unread on every account`() = runBlocking {
        val sessions = listOf(signIn("ana"), signIn("rui"))
        backends.getValue("ana").unread = 2
        backends.getValue("rui").unread = 5
        val notifications = NotificationRepository(timelines, database.delivery())
        notifications.refreshUnread(sessions)
        assertEquals(listOf(2, 5), sessions.map { notifications.unread(it.account).value })
    }

    @Test
    fun `a callback cannot be used twice`() {
        runBlocking { signIn("ana") }
        assertThrows(BackendException.LoginRejected::class.java) { runBlocking { accounts.completeLogin("ana") } }
    }

    @Test
    fun `home survives a restart, stays per account and goes away with it`() = runBlocking {
        val ana = signIn("ana")
        backends.getValue("ana").pages += Page(listOf(item("2"), item("1")), Cursor("older"))
        val home = timelines.timeline(ana, TimelineSource.Home)
        assertNull(home.restore())
        home.refresh()
        home.savePosition(ReadPosition("item:1", 12))

        val restarted = timelines.timeline(ana, TimelineSource.Home)
        assertEquals(ReadPosition("item:1", 12), restarted.restore())
        assertEquals(home.entries.value, restarted.entries.value)
        assertEquals(item("1").post, timelines.posts(ana)[item("1").id])

        val rui = signIn("rui")
        timelines.timeline(rui, TimelineSource.Home).run {
            restore()
            assertNull(entries.value)
        }

        accounts.signOut(ana.account)
        assertEquals(emptyList<String>(), database.home().entries(ana.account.key))
    }

    @Test
    fun `drafts come back complete, stay per account and go away with it`() = runBlocking {
        val ana = signIn("ana")
        val draft = Draft(
            WritingTask.Reply(PostId("1")),
            text = "Hello",
            visibility = Visibility.Followers,
            contentWarning = "",
            poll = Draft.Poll(listOf("a", ""), multiple = true, 3.days),
            media = listOf(Draft.Media("content://a", "A boat"), Draft.Media("https://home.test/b", "", "b"))
        )
        drafts.save(ana, "1", draft)
        drafts.save(ana, "2", draft.copy(text = "Bye"))
        assertEquals(draft, drafts.find("1"))
        assertEquals(setOf("1", "2"), drafts.all(ana).first().map { it.id }.toSet())
        assertEquals(setOf("content://a", "https://home.test/b"), drafts.mediaInUse())
        drafts.delete("2").join()
        assertNull(drafts.find("2"))

        val rui = signIn("rui")
        assertEquals(emptyList<SavedDraft>(), drafts.all(rui).first())
        drafts.save(ana, "moved", draft)
        drafts.save(rui, "moved", draft).join()
        assertEquals(listOf("1"), drafts.all(ana).first().map { it.id })
        assertEquals(listOf("moved"), drafts.all(rui).first().map { it.id })
        accounts.signOut(ana.account)
        assertNull(drafts.find("1"))
        // Leaving the composer can be slower than signing out.
        drafts.save(ana, "3", draft).join()
        assertNull(drafts.find("3"))
    }
}
