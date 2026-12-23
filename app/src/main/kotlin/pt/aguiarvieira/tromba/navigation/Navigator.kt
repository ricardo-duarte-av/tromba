package pt.aguiarvieira.tromba.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.serialization.NavBackStackSerializer

/**
 * One back stack per top-level destination, so switching tabs keeps each tab where it was. Back from the root of any
 * other tab returns to the start tab; back from there leaves the app.
 */
class Navigator(
    currentState: MutableState<TopLevelDestination>,
    private val backStacks: Map<TopLevelDestination, NavBackStack<Destination>>
) {
    var current: TopLevelDestination by currentState
        private set

    /** Tabs whose entries are on the visible back stack, bottom first. */
    val activeTabs: List<TopLevelDestination>
        get() = if (current == START) listOf(START) else listOf(START, current)

    fun backStack(tab: TopLevelDestination): NavBackStack<Destination> = backStacks.getValue(tab)

    /** Switches tab, or returns to the tab's root when it is already selected. */
    fun select(tab: TopLevelDestination) {
        if (tab == current) {
            val stack = backStack(tab)
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
        } else {
            current = tab
        }
    }

    fun openPost(id: String) {
        val stack = backStack(current)
        val post = Destination.Post(id)
        // In list-detail layouts a second post replaces the open one instead of piling up behind it.
        if (stack.last() is Destination.Post) stack[stack.lastIndex] = post else stack.add(post)
    }

    fun back() {
        val stack = backStack(current)
        when {
            stack.size > 1 -> stack.removeAt(stack.lastIndex)
            current != START -> current = START
        }
    }

    companion object {
        val START = TopLevelDestination.entries.first()
    }
}

@Composable
fun rememberNavigator(): Navigator {
    val current = rememberSaveable { mutableStateOf(Navigator.START) }
    val stacks =
        TopLevelDestination.entries.associateWith { tab ->
            key(tab) {
                rememberSerializable(serializer = NavBackStackSerializer(Destination.serializer())) {
                    NavBackStack(tab.root)
                }
            }
        }
    return remember { Navigator(current, stacks) }
}
