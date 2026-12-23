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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map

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

    val top: Destination get() = backStack(current).last()

    private val reselections = MutableSharedFlow<TopLevelDestination>(extraBufferCapacity = 1)

    /** Emits when the reader taps the selected [tab] while it already shows its root. */
    fun reselected(tab: TopLevelDestination): Flow<Unit> = reselectedByTab.getValue(tab)

    // Kept, so that screens get the same flow on every recomposition instead of collecting anew.
    private val reselectedByTab =
        TopLevelDestination.entries.associateWith { tab -> reselections.filter { it == tab }.map { } }

    /** Switches tab. When it is already selected, returns to its root, or to the top of the root. */
    fun select(tab: TopLevelDestination) {
        val stack = backStack(tab)
        when {
            tab != current -> current = tab
            stack.size > 1 -> popToRoot(stack)
            else -> reselections.tryEmit(tab)
        }
    }

    fun open(destination: Destination) {
        val stack = backStack(current)
        if (stack.last() != destination) stack.add(destination)
    }

    /** Shows [destination] directly on top of [tab]'s root, or just the root. */
    fun show(tab: TopLevelDestination, destination: Destination?) {
        current = tab
        popToRoot(backStack(tab))
        destination?.let(::open)
    }

    /** For list-detail layouts, where the list stays visible: replaces what is open instead of covering it. */
    fun openFromRoot(destination: Destination) {
        popToRoot(backStack(current))
        open(destination)
    }

    private fun popToRoot(stack: NavBackStack<Destination>) {
        while (stack.size > 1) stack.removeAt(stack.lastIndex)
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
