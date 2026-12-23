package pt.aguiarvieira.tromba

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import org.junit.Assert.assertEquals
import org.junit.Test
import pt.aguiarvieira.tromba.navigation.Destination
import pt.aguiarvieira.tromba.navigation.Navigator
import pt.aguiarvieira.tromba.navigation.TopLevelDestination

class NavigatorTest {
    private val navigator =
        Navigator(
            mutableStateOf(Navigator.START),
            TopLevelDestination.entries.associateWith { NavBackStack(it.root) }
        )

    private fun home() = navigator.backStack(TopLevelDestination.Home).toList()

    @Test
    fun `switching tabs keeps each tab's stack`() {
        navigator.openPost("1")
        navigator.select(TopLevelDestination.Explore)
        assertEquals(listOf(TopLevelDestination.Home, TopLevelDestination.Explore), navigator.activeTabs)
        navigator.select(TopLevelDestination.Home)
        assertEquals(listOf(Destination.Home, Destination.Post("1")), home())
    }

    @Test
    fun `selecting the current tab returns to its root`() {
        navigator.openPost("1")
        navigator.select(TopLevelDestination.Home)
        assertEquals(listOf(Destination.Home), home())
    }

    @Test
    fun `opening a second post replaces the first`() {
        navigator.openPost("1")
        navigator.openPost("2")
        assertEquals(listOf(Destination.Home, Destination.Post("2")), home())
    }

    @Test
    fun `back pops, then returns to the start tab, then stops`() {
        navigator.select(TopLevelDestination.Profile)
        navigator.openPost("1")
        navigator.back()
        assertEquals(TopLevelDestination.Profile, navigator.current)
        navigator.back()
        assertEquals(TopLevelDestination.Home, navigator.current)
        navigator.back()
        assertEquals(listOf(Destination.Home), home())
    }
}
