package pt.aguiarvieira.tromba.core.ui

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Page

class PagedListTest {
    private val asked = mutableListOf<Cursor?>()
    private var failing = false

    /** Two pages: 1, 2 and then 3. */
    private val list = PagedList(CoroutineScope(Dispatchers.Unconfined)) { cursor ->
        asked += cursor
        if (failing) throw BackendException.RateLimited()
        if (cursor == null) Page(listOf(1, 2), Cursor("next")) else Page(listOf(3), null)
    }

    @Test
    fun `waits to be started, then pages until the end`() {
        assertTrue(asked.isEmpty())
        list.start()
        list.start()
        assertEquals(listOf(1, 2), list.state.value.items)
        list.more()
        list.more()
        assertEquals(listOf(1, 2, 3), list.state.value.items)
        assertTrue(list.state.value.end)
        assertEquals(listOf(null, Cursor("next")), asked)
    }

    @Test
    fun `keeps what it has when a page fails, and tries that page again`() {
        list.start()
        failing = true
        list.more()
        assertEquals(listOf(1, 2), list.state.value.items)
        assertNotNull(list.state.value.error)
        failing = false
        list.retry()
        assertNull(list.state.value.error)
        assertEquals(listOf(1, 2, 3), list.state.value.items)
    }

    @Test
    fun `changes show at once and a refresh starts from the first page`() {
        list.start()
        list.change { it - 1 }
        assertEquals(listOf(2), list.state.value.items)
        list.refresh()
        assertEquals(listOf(1, 2), list.state.value.items)
    }
}
