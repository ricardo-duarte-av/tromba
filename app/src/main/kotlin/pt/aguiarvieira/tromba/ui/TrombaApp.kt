@file:OptIn(ExperimentalMaterial3AdaptiveApi::class)

package pt.aguiarvieira.tromba.ui

import androidx.compose.material3.HorizontalSharedAxisNavigationTransitions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import pt.aguiarvieira.tromba.navigation.Destination
import pt.aguiarvieira.tromba.navigation.Navigator
import pt.aguiarvieira.tromba.navigation.TopLevelDestination
import pt.aguiarvieira.tromba.navigation.rememberNavigator

@Composable
fun TrombaApp(navigator: Navigator = rememberNavigator()) {
    NavigationSuiteScaffold(
        navigationItems = {
            TopLevelDestination.entries.forEach { tab ->
                val selected = tab == navigator.current
                NavigationSuiteItem(
                    selected = selected,
                    onClick = { navigator.select(tab) },
                    icon = {
                        Icon(painterResource(if (selected) tab.selectedIcon else tab.icon), contentDescription = null)
                    },
                    label = { Text(stringResource(tab.label), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    ) {
        val density = LocalDensity.current
        val scrim = HorizontalSharedAxisNavigationTransitions.scrimColor
        NavDisplay(
            entries = rememberEntries(navigator),
            sceneStrategies = listOf(rememberListDetailSceneStrategy()),
            transitionSpec = { HorizontalSharedAxisNavigationTransitions.forwardTransform() },
            popTransitionSpec = { HorizontalSharedAxisNavigationTransitions.backwardTransform() },
            predictivePopTransformSpec = { backEvent ->
                HorizontalSharedAxisNavigationTransitions.predictiveBackTransform(backEvent, density, scrim)
            },
            onBack = navigator::back
        )
    }
}

/** Decorates every tab's stack, including hidden ones, so their scroll and saved state survive a tab switch. */
@Composable
private fun rememberEntries(navigator: Navigator): List<NavEntry<Destination>> {
    val provider =
        entryProvider<Destination> {
            entry<Destination.Home>(
                metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { NoPostSelected() })
            ) {
                HomeScreen(onPostClick = navigator::openPost)
            }
            entry<Destination.Post>(metadata = ListDetailSceneStrategy.detailPane()) { post ->
                PostScreen(id = post.id, onBack = navigator::back)
            }
            entry<Destination.Explore> { PlaceholderScreen(TopLevelDestination.Explore) }
            entry<Destination.Notifications> { PlaceholderScreen(TopLevelDestination.Notifications) }
            entry<Destination.Profile> { PlaceholderScreen(TopLevelDestination.Profile) }
        }
    val entriesByTab =
        TopLevelDestination.entries.associateWith { tab ->
            key(tab) {
                rememberDecoratedNavEntries(
                    backStack = navigator.backStack(tab),
                    entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                    entryProvider = provider
                )
            }
        }
    return navigator.activeTabs.flatMap { entriesByTab.getValue(it) }
}
