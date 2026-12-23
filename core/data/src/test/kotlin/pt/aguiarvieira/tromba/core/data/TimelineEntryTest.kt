package pt.aguiarvieira.tromba.core.data

import org.junit.Assert.assertEquals
import org.junit.Test
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Page

class TimelineEntryTest {
    /** Items by ID, gaps as `~cursor`. */
    private fun List<TimelineEntry>.summary() = joinToString(" ") {
        when (it) {
            is TimelineEntry.Item -> it.item.id.value
            is TimelineEntry.Gap -> "~${it.cursor.value}"
        }
    }

    private fun page(ids: String, next: String?) =
        Page(ids.split(' ').filter { it.isNotEmpty() }.map(::item), next?.let(::Cursor))

    private fun gap(cursor: String) = TimelineEntry.Gap(Cursor(cursor))

    private val loaded = emptyList<TimelineEntry>().withNewestPage(page("f e d", "d"))

    @Test
    fun `first page ends in a gap for older posts`() = assertEquals("f e d ~d", loaded.summary())

    @Test
    fun `overlapping refresh joins without a gap`() =
        assertEquals("h g f e d ~d", loaded.withNewestPage(page("h g f", "f")).summary())

    @Test
    fun `refresh drops posts deleted within its range`() =
        assertEquals("g f d ~d", loaded.withNewestPage(page("g f d", "d")).summary())

    @Test
    fun `refresh without overlap leaves a gap`() =
        assertEquals("z y ~y f e d ~d", loaded.withNewestPage(page("z y", "y")).summary())

    @Test
    fun `filling a gap closes it on overlap, otherwise shrinks it`() {
        val gapped = loaded.withNewestPage(page("z y", "y"))
        assertEquals("z y x w ~w f e d ~d", gapped.withGapFilled(gap("y"), page("x w", "w")).summary())
        assertEquals("z y x g f e d ~d", gapped.withGapFilled(gap("y"), page("x g f", "f")).summary())
        assertEquals("z y x f e d ~d", gapped.withGapFilled(gap("y"), page("x", null)).summary())
    }

    @Test
    fun `loading older posts continues until the end`() {
        val more = loaded.withGapFilled(gap("d"), page("d c b", "b"))
        assertEquals("f e d c b ~b", more.summary())
        assertEquals("f e d c b", more.withGapFilled(gap("b"), page("", null)).summary())
    }

    @Test
    fun `keys stay unique when a boost moves a post up`() {
        val entries = loaded.withNewestPage(page("d g f", "f"))
        assertEquals(entries.size, entries.distinctBy { it.key }.size)
    }

    @Test
    fun `trimming cuts at a page end and can resume there`() {
        val long = loaded.withGapFilled(gap("d"), page("c b a", "a"))
        assertEquals("f e d ~d", long.trimmed(5).summary())
        assertEquals(long, long.trimmed(7))
    }
}
