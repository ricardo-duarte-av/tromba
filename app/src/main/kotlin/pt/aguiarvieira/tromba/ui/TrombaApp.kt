@file:OptIn(ExperimentalMaterial3AdaptiveApi::class)

package pt.aguiarvieira.tromba.ui

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.HorizontalSharedAxisNavigationTransitions
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import org.koin.compose.koinInject
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.SessionState
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.ui.LocalSharedMediaScope
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.ProvideNow
import pt.aguiarvieira.tromba.core.ui.SharedMediaScope
import pt.aguiarvieira.tromba.feature.auth.LoginScreen
import pt.aguiarvieira.tromba.feature.auth.LoginViewModel
import pt.aguiarvieira.tromba.feature.post.MediaScreen
import pt.aguiarvieira.tromba.feature.post.ThreadScreen
import pt.aguiarvieira.tromba.feature.profile.ProfileScreen
import pt.aguiarvieira.tromba.feature.timeline.TimelineScreen
import pt.aguiarvieira.tromba.navigation.Destination
import pt.aguiarvieira.tromba.navigation.Navigator
import pt.aguiarvieira.tromba.navigation.TopLevelDestination
import pt.aguiarvieira.tromba.navigation.rememberNavigator

@Composable
fun TrombaApp(login: LoginViewModel) {
    val state by koinInject<AccountRepository>().session.collectAsStateWithLifecycle()
    when (val session = state) {
        SessionState.Loading -> Surface(Modifier.fillMaxSize()) {}

        SessionState.SignedOut -> Login(login, onBack = null)

        is SessionState.Active -> ProvideNow {
            // Another account starts afresh: nothing on screen may mix two accounts.
            key(session.session.account.key) { SignedIn(session.session, login) }
        }
    }
}

@Composable
private fun Login(viewModel: LoginViewModel, onBack: (() -> Unit)?) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LoginScreen(
        state = state,
        onContinue = viewModel::begin,
        openBrowser = { url ->
            context.openWebPage(url)
            viewModel.onBrowserOpened()
        },
        onBack = onBack
    )
}

@Composable
private fun SignedIn(session: Session, login: LoginViewModel, navigator: Navigator = rememberNavigator()) {
    val suite = rememberNavigationSuiteScaffoldState()
    val fullScreen = navigator.top is Destination.Media || navigator.top == Destination.AddAccount
    LaunchedEffect(fullScreen) { if (fullScreen) suite.hide() else suite.show() }
    val context = LocalContext.current
    val uriHandler = remember(context, navigator) {
        PostUriHandler(context) { navigator.open(Destination.Person(it)) }
    }
    NavigationSuiteScaffold(
        state = suite,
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
        CompositionLocalProvider(LocalUriHandler provides uriHandler) {
            SharedTransitionLayout { Screens(session, login, navigator, this) }
        }
    }
}

@Composable
private fun Screens(
    session: Session,
    login: LoginViewModel,
    navigator: Navigator,
    transitionScope: SharedTransitionScope
) {
    val density = LocalDensity.current
    val scrim = HorizontalSharedAxisNavigationTransitions.scrimColor
    NavDisplay(
        entries = rememberEntries(session, login, navigator, transitionScope),
        sceneStrategies = listOf(rememberListDetailSceneStrategy()),
        transitionSpec = { HorizontalSharedAxisNavigationTransitions.forwardTransform() },
        popTransitionSpec = { HorizontalSharedAxisNavigationTransitions.backwardTransform() },
        predictivePopTransformSpec = { backEvent ->
            HorizontalSharedAxisNavigationTransitions.predictiveBackTransform(backEvent, density, scrim)
        },
        onBack = navigator::back
    )
}

/** Decorates every tab's stack, including hidden ones, so their scroll and saved state survive a tab switch. */
@Composable
private fun rememberEntries(
    session: Session,
    login: LoginViewModel,
    navigator: Navigator,
    transitionScope: SharedTransitionScope
): List<NavEntry<Destination>> {
    val listActions = remember(navigator) { NavigatingPostActions(navigator, fromRoot = true) }
    val actions = remember(navigator) { NavigatingPostActions(navigator, fromRoot = false) }
    val provider =
        entryProvider<Destination> {
            entry<Destination.Home>(
                metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { NoPostSelected() })
            ) {
                WithSharedMedia(transitionScope) {
                    TimelineScreen(session, listActions, navigator.reselected(TopLevelDestination.Home))
                }
            }
            entry<Destination.Post>(metadata = ListDetailSceneStrategy.detailPane()) { post ->
                WithSharedMedia(transitionScope) { ThreadScreen(session, post.id, actions, navigator::back) }
            }
            entry<Destination.Person>(metadata = ListDetailSceneStrategy.detailPane()) { person ->
                WithSharedMedia(transitionScope) {
                    ProfileScreen(session, person.id, actions, onBack = navigator::back)
                }
            }
            entry<Destination.Media> { media ->
                WithSharedMedia(transitionScope) {
                    MediaScreen(session, media.post, media.index, media.sharedKey, navigator::back)
                }
            }
            entry<Destination.Explore> { PlaceholderScreen(TopLevelDestination.Explore) }
            entry<Destination.Notifications> { PlaceholderScreen(TopLevelDestination.Notifications) }
            entry<Destination.Profile> {
                WithSharedMedia(transitionScope) {
                    ProfileScreen(
                        session,
                        session.account.profileId,
                        actions,
                        onAddAccount = { navigator.open(Destination.AddAccount) },
                        scrollToTop = navigator.reselected(TopLevelDestination.Profile)
                    )
                }
            }
            entry<Destination.AddAccount> { Login(login, onBack = navigator::back) }
        }
    val entriesByTab =
        TopLevelDestination.entries.associateWith { tab ->
            key(tab) {
                rememberDecoratedNavEntries(
                    backStack = navigator.backStack(tab),
                    entryDecorators = listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator()
                    ),
                    entryProvider = provider
                )
            }
        }
    return navigator.activeTabs.flatMap { entriesByTab.getValue(it) }
}

@Composable
private fun WithSharedMedia(scope: SharedTransitionScope, content: @Composable () -> Unit) {
    val visibility = LocalNavAnimatedContentScope.current
    val shared = remember(scope, visibility) { SharedMediaScope(scope, visibility) }
    CompositionLocalProvider(LocalSharedMediaScope provides shared, content = content)
}

private class NavigatingPostActions(private val navigator: Navigator, private val fromRoot: Boolean) : PostActions {
    override fun openPost(id: PostId) = open(Destination.Post(id))

    override fun openProfile(id: ProfileId) = open(Destination.Person(id))

    override fun openMedia(post: PostId, index: Int, sharedKey: String) =
        navigator.open(Destination.Media(post, index, sharedKey))

    private fun open(destination: Destination) =
        if (fromRoot) navigator.openFromRoot(destination) else navigator.open(destination)
}
