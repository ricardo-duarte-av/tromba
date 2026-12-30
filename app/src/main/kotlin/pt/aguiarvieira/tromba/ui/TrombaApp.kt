@file:OptIn(ExperimentalMaterial3AdaptiveApi::class)

package pt.aguiarvieira.tromba.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.FadeThroughNavigationTransitions
import androidx.compose.material3.HorizontalSharedAxisNavigationTransitions
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.rememberNavigationSuiteScaffoldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import pt.aguiarvieira.tromba.R
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.data.InteractionEvent
import pt.aguiarvieira.tromba.core.data.Interactions
import pt.aguiarvieira.tromba.core.data.NotificationRepository
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.SessionState
import pt.aguiarvieira.tromba.core.data.SettingsRepository
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.model.Autoplay
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.PostMark
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.TrendKind
import pt.aguiarvieira.tromba.core.model.WritingTask
import pt.aguiarvieira.tromba.core.model.hashtagFromAddress
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.LocalPostDisplay
import pt.aguiarvieira.tromba.core.ui.LocalSharedMediaScope
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.ProvideNow
import pt.aguiarvieira.tromba.core.ui.SharedMediaScope
import pt.aguiarvieira.tromba.core.ui.display
import pt.aguiarvieira.tromba.core.ui.userMessage
import pt.aguiarvieira.tromba.feature.about.AboutScreen
import pt.aguiarvieira.tromba.feature.about.LicencesScreen
import pt.aguiarvieira.tromba.feature.about.Terms
import pt.aguiarvieira.tromba.feature.about.TermsScreen
import pt.aguiarvieira.tromba.feature.account.AccountMenuScreen
import pt.aguiarvieira.tromba.feature.account.AccountScreen
import pt.aguiarvieira.tromba.feature.account.FeaturedScreen
import pt.aguiarvieira.tromba.feature.account.PostingDefaultsScreen
import pt.aguiarvieira.tromba.feature.account.PrivacyScreen
import pt.aguiarvieira.tromba.feature.account.ProfileEditorScreen
import pt.aguiarvieira.tromba.feature.account.RelationshipsScreen
import pt.aguiarvieira.tromba.feature.admin.AccountsScreen
import pt.aguiarvieira.tromba.feature.admin.AdminMenuScreen
import pt.aguiarvieira.tromba.feature.admin.AdminScreen
import pt.aguiarvieira.tromba.feature.admin.AllowState
import pt.aguiarvieira.tromba.feature.admin.DashboardScreen
import pt.aguiarvieira.tromba.feature.admin.EmailDomainsScreen
import pt.aguiarvieira.tromba.feature.admin.FederationScreen
import pt.aguiarvieira.tromba.feature.admin.HashtagsScreen
import pt.aguiarvieira.tromba.feature.admin.HealthScreen
import pt.aguiarvieira.tromba.feature.admin.IpRulesScreen
import pt.aguiarvieira.tromba.feature.admin.ManagedAccountScreen
import pt.aguiarvieira.tromba.feature.admin.ReportScreen
import pt.aguiarvieira.tromba.feature.admin.ReportsScreen
import pt.aguiarvieira.tromba.feature.admin.TrendsScreen
import pt.aguiarvieira.tromba.feature.auth.LoginScreen
import pt.aguiarvieira.tromba.feature.auth.LoginViewModel
import pt.aguiarvieira.tromba.feature.composer.ComposerScreen
import pt.aguiarvieira.tromba.feature.explore.ExploreScreen
import pt.aguiarvieira.tromba.feature.explore.HashtagScreen
import pt.aguiarvieira.tromba.feature.explore.ListScreen
import pt.aguiarvieira.tromba.feature.explore.MembershipDialog
import pt.aguiarvieira.tromba.feature.moderation.DeleteDialog
import pt.aguiarvieira.tromba.feature.moderation.FilterScreen
import pt.aguiarvieira.tromba.feature.moderation.FiltersScreen
import pt.aguiarvieira.tromba.feature.moderation.HideDialog
import pt.aguiarvieira.tromba.feature.moderation.ReportScreen
import pt.aguiarvieira.tromba.feature.notifications.Delivery
import pt.aguiarvieira.tromba.feature.notifications.NotificationTarget
import pt.aguiarvieira.tromba.feature.notifications.NotificationsScreen
import pt.aguiarvieira.tromba.feature.post.MediaScreen
import pt.aguiarvieira.tromba.feature.post.PictureScreen
import pt.aguiarvieira.tromba.feature.post.ThreadScreen
import pt.aguiarvieira.tromba.feature.profile.AccountButton
import pt.aguiarvieira.tromba.feature.profile.AccountSheet
import pt.aguiarvieira.tromba.feature.profile.ProfileScreen
import pt.aguiarvieira.tromba.feature.settings.SettingsScreen
import pt.aguiarvieira.tromba.feature.timeline.TimelineScreen
import pt.aguiarvieira.tromba.navigation.Destination
import pt.aguiarvieira.tromba.navigation.Navigator
import pt.aguiarvieira.tromba.navigation.TopLevelDestination
import pt.aguiarvieira.tromba.navigation.rememberNavigator

/**
 * @param tapped the notification the reader came from, until [onNotificationOpened].
 * @param opened a web address that another app sent here, until [onLinkOpened]. It waits for sign-in.
 */
@Composable
fun TrombaApp(
    login: LoginViewModel,
    tapped: NotificationTarget?,
    onNotificationOpened: () -> Unit,
    opened: String? = null,
    onLinkOpened: () -> Unit = {}
) {
    val accounts = koinInject<AccountRepository>()
    val state by accounts.session.collectAsStateWithLifecycle()
    val delivery = koinInject<Delivery>()
    LaunchedEffect(delivery) { delivery.followAccounts() }
    val active = (state as? SessionState.Active)?.session?.account?.key
    LaunchedEffect(tapped, active) {
        if (tapped == null || active == null || tapped.account == active) return@LaunchedEffect
        val account = accounts.accounts.first().find { it.key == tapped.account }
        if (account != null) accounts.switchTo(account) else onNotificationOpened()
    }
    when (val session = state) {
        SessionState.Loading -> Surface(Modifier.fillMaxSize()) {}

        SessionState.SignedOut -> Login(login, onBack = null)

        is SessionState.Active -> ProvideNow {
            // Another account starts afresh: no screen may mix two accounts. So does a new sign-in of the same one,
            // because the server revokes the access that screens hold.
            AnimatedContent(
                targetState = session.session,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = { FadeThroughNavigationTransitions.transform() },
                contentKey = { "${it.account.key}/${System.identityHashCode(it.backend)}" }
            ) { shown ->
                SignedIn(
                    shown,
                    login,
                    tapped.takeIf { it?.account == shown.account.key },
                    onNotificationOpened,
                    opened.takeIf { shown == session.session },
                    onLinkOpened
                )
            }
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
private fun SignedIn(
    session: Session,
    login: LoginViewModel,
    tapped: NotificationTarget?,
    onNotificationOpened: () -> Unit,
    opened: String?,
    onLinkOpened: () -> Unit,
    navigator: Navigator = rememberNavigator()
) {
    LaunchedEffect(tapped) {
        if (tapped == null) return@LaunchedEffect
        val destination = tapped.post?.let(Destination::Post) ?: tapped.person?.let(Destination::Person)
        navigator.show(TopLevelDestination.Notifications, destination)
        onNotificationOpened()
    }
    val suite = rememberNavigationSuiteScaffoldState()
    val fullScreen = when (navigator.top) {
        is Destination.Media, is Destination.Report, is Destination.Compose -> true
        is Destination.Filter, Destination.AddAccount -> true
        else -> false
    }
    LaunchedEffect(fullScreen) { if (fullScreen) suite.hide() else suite.show() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings = koinInject<SettingsRepository>()
    val chosen by settings.settings.collectAsStateWithLifecycle()
    // Only listens to the network when it matters.
    val unmetered = if (chosen.autoplay == Autoplay.UnmeteredOnly) rememberUnmetered() else false
    val reading = session.account.capabilities.reading
    val display = remember(chosen, reading, unmetered) { chosen.display(reading, unmetered) }
    val uriHandler = remember(context, scope, session, navigator, chosen.links) {
        PostUriHandler(context, scope, session, navigator, chosen.links)
    }
    LaunchedEffect(opened, uriHandler) {
        if (opened == null) return@LaunchedEffect
        val hashtag = hashtagFromAddress(opened)
        if (hashtag != null) navigator.open(Destination.Hashtag(hashtag)) else uriHandler.openUri(opened)
        onLinkOpened()
    }
    val timelines = koinInject<TimelineRepository>()
    val interactions = timelines.interactions(session)
    val accounts = koinInject<AccountRepository>()
    LaunchedEffect(session.account.key) { accounts.refresh(session) }
    val sessions = accounts.sessions.collectAsStateWithLifecycle(listOf(session))
    val unread = unreadNotifications(session, sessions.value)
    val snackbars = remember { SnackbarHostState() }
    // Of every account, because the reader can post as another one.
    sessions.value.forEach {
        key(it.account.key) { InteractionMessages(timelines.interactions(it), snackbars) }
    }
    val resources = LocalResources.current
    val offerUndo = remember(interactions, snackbars, resources, scope) {
        { post: PostId, mark: PostMark, on: Boolean ->
            snackbars.currentSnackbarData?.dismiss()
            scope.launch {
                val result = snackbars.showSnackbar(
                    resources.getString(mark.doneMessage(on)),
                    actionLabel = resources.getString(R.string.message_undo),
                    duration = SnackbarDuration.Short
                )
                if (result == SnackbarResult.ActionPerformed) interactions.mark(post, mark, !on)
            }
            Unit
        }
    }
    var showAccounts by rememberSaveable { mutableStateOf(false) }
    if (showAccounts) {
        AccountSheet(
            active = session.account,
            onAdd = {
                showAccounts = false
                navigator.open(Destination.AddAccount)
            },
            onOpenSettings = {
                showAccounts = false
                navigator.open(Destination.Settings)
            },
            onDismiss = { showAccounts = false }
        )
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
                    label = { Text(stringResource(tab.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    badge = if (tab == TopLevelDestination.Notifications && unread > 0) {
                        { UnreadBadge(unread) }
                    } else {
                        null
                    }
                )
            }
        }
    ) {
        CompositionLocalProvider(LocalUriHandler provides uriHandler, LocalPostDisplay provides display) {
            Box {
                SharedTransitionLayout {
                    Screens(session, sessions, interactions, login, navigator, this, offerUndo, onOpenAccounts = {
                        showAccounts = true
                    })
                }
                LinkProgress(uriHandler.lookingUp, Modifier.align(Alignment.Center))
                SnackbarHost(snackbars, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/** Checks every account once a minute, but only while the app is on screen. @return the count of the active one. */
@Composable
private fun unreadNotifications(session: Session, sessions: List<Session>): Int {
    val notifications = koinInject<NotificationRepository>()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(sessions.map { it.backend }, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                notifications.refreshUnread(sessions)
                delay(1.minutes)
            }
        }
    }
    val unread by notifications.unread(session.account).collectAsStateWithLifecycle()
    return unread
}

@Composable
private fun UnreadBadge(count: Int) {
    val description = pluralStringResource(R.plurals.unread_notifications, count, count)
    Badge(Modifier.clearAndSetSemantics { contentDescription = description }) {
        Text(if (count > MAX_BADGE) "$MAX_BADGE+" else count.toString())
    }
}

private const val MAX_BADGE = 99

@Composable
private fun Screens(
    session: Session,
    sessions: State<List<Session>>,
    interactions: Interactions,
    login: LoginViewModel,
    navigator: Navigator,
    transitionScope: SharedTransitionScope,
    offerUndo: (PostId, PostMark, Boolean) -> Unit,
    onOpenAccounts: () -> Unit
) {
    val density = LocalDensity.current
    val scrim = HorizontalSharedAxisNavigationTransitions.scrimColor
    NavDisplay(
        entries = rememberEntries(
            session,
            sessions,
            interactions,
            login,
            navigator,
            transitionScope,
            offerUndo,
            onOpenAccounts
        ),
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
    sessions: State<List<Session>>,
    interactions: Interactions,
    login: LoginViewModel,
    navigator: Navigator,
    transitionScope: SharedTransitionScope,
    offerUndo: (PostId, PostMark, Boolean) -> Unit,
    onOpenAccounts: () -> Unit
): List<NavEntry<Destination>> {
    var deleting by remember { mutableStateOf<PostId?>(null) }
    var confirming by remember { mutableStateOf<MarkRequest?>(null) }
    val settings = koinInject<SettingsRepository>()
    val context = LocalContext.current
    var hiding by remember { mutableStateOf<HideRequest?>(null) }
    var listing by remember { mutableStateOf<ProfileId?>(null) }
    listing?.let { MembershipDialog(session, it, onDismiss = { listing = null }) }
    val reader = session.account.profileId
    val questions = remember(settings, offerUndo) {
        Questions(
            settings = settings,
            hide = { hiding = it },
            delete = { deleting = it },
            confirm = { confirming = it },
            offerUndo = offerUndo
        )
    }
    val listActions = remember(navigator, interactions, questions) {
        NavigatingPostActions(navigator, interactions, reader, questions, fromRoot = true)
    }
    val actions = remember(navigator, interactions, questions) {
        NavigatingPostActions(navigator, interactions, reader, questions, fromRoot = false)
    }
    confirming?.let { request ->
        MarkDialog(
            mark = request.mark,
            onConfirm = {
                confirming = null
                interactions.mark(request.post, request.mark, on = true)
            },
            onDismiss = { confirming = null }
        )
    }
    deleting?.let { post ->
        DeleteDialog(
            onConfirm = {
                deleting = null
                interactions.delete(post)
            },
            onDismiss = { deleting = null }
        )
    }
    hiding?.let { request ->
        HideDialog(
            handle = request.handle,
            block = request.block,
            onConfirm = {
                hiding = null
                val change = if (request.block) RelationshipChange.Block else RelationshipChange.Mute
                interactions.change(request.person, change, on = true)
            },
            onDismiss = { hiding = null }
        )
    }
    val provider =
        entryProvider<Destination> {
            entry<Destination.Home>(
                metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { NoPostSelected() })
            ) {
                WithSharedMedia(transitionScope, it) {
                    TimelineScreen(
                        session,
                        listActions,
                        navigator.reselected(TopLevelDestination.Home),
                        accountButton = { AccountButton(session.account, onOpenAccounts) },
                        onCompose = { navigator.open(Destination.Compose()) }
                    )
                }
            }
            entry<Destination.Post>(metadata = ListDetailSceneStrategy.detailPane()) { post ->
                WithSharedMedia(transitionScope, post) { ThreadScreen(session, post.id, actions, navigator::back) }
            }
            entry<Destination.Person>(metadata = ListDetailSceneStrategy.detailPane()) { person ->
                WithSharedMedia(transitionScope, person) {
                    ProfileScreen(
                        session,
                        person.id,
                        actions,
                        onBack = navigator::back,
                        onOpenLists = { listing = person.id }
                    )
                }
            }
            entry<Destination.Media> { media ->
                WithSharedMedia(transitionScope, media) {
                    MediaScreen(session, media.post, media.index, media.sharedKey, navigator::back)
                }
            }
            entry<Destination.Picture> { picture ->
                WithSharedMedia(transitionScope, picture) {
                    PictureScreen(picture.url, picture.description, picture.sharedKey, navigator::back)
                }
            }
            entry<Destination.Explore>(
                metadata = ListDetailSceneStrategy.listPane(detailPlaceholder = { NoPostSelected() })
            ) {
                WithSharedMedia(transitionScope, it) {
                    ExploreScreen(
                        session,
                        listActions,
                        onOpenHashtag = { navigator.openFromRoot(Destination.Hashtag(it)) },
                        onOpenList = { navigator.openFromRoot(Destination.PersonList(it.id, it.title)) },
                        scrollToTop = navigator.reselected(TopLevelDestination.Explore)
                    )
                }
            }
            entry<Destination.PersonList>(metadata = ListDetailSceneStrategy.detailPane()) { list ->
                WithSharedMedia(transitionScope, list) {
                    ListScreen(session, list.id, list.title, actions, onBack = navigator::back)
                }
            }
            entry<Destination.Hashtag>(metadata = ListDetailSceneStrategy.detailPane()) { hashtag ->
                WithSharedMedia(transitionScope, hashtag) {
                    HashtagScreen(session, hashtag.name, actions, onBack = navigator::back)
                }
            }
            entry<Destination.Notifications> {
                WithSharedMedia(transitionScope, it) {
                    NotificationsScreen(session, actions, navigator.reselected(TopLevelDestination.Notifications))
                }
            }
            entry<Destination.Profile> {
                WithSharedMedia(transitionScope, it) {
                    ProfileScreen(
                        session,
                        session.account.profileId,
                        actions,
                        onOpenAccounts = onOpenAccounts,
                        onOpenAccount = { navigator.open(Destination.Account) },
                        onEditProfile = { navigator.open(Destination.AccountPage(AccountScreen.Profile)) }
                            .takeIf { session.backend.accountManagement != null },
                        onOpenAdministration = { navigator.open(Destination.Admin) }
                            .takeIf { session.account.capabilities.staff.isNotEmpty() },
                        onOpenSettings = { navigator.open(Destination.Settings) },
                        scrollToTop = navigator.reselected(TopLevelDestination.Profile)
                    )
                }
            }
            entry<Destination.Settings> {
                SettingsScreen(
                    session,
                    onOpenAbout = { navigator.open(Destination.About) },
                    onOpenNotifications = context::openNotificationSettings,
                    onOpenPostingDefaults = { navigator.open(Destination.AccountPage(AccountScreen.PostingDefaults)) }
                        .takeIf { session.backend.accountManagement != null },
                    onBack = navigator::back
                )
            }
            entry<Destination.Account> {
                WithSharedMedia(transitionScope, it) {
                    AccountMenuScreen(
                        session,
                        onOpen = { screen ->
                            navigator.open(
                                if (screen ==
                                    AccountScreen.Filters
                                ) {
                                    Destination.Filters
                                } else {
                                    Destination.AccountPage(screen)
                                }
                            )
                        },
                        onOpenWeb = context::openWebPage,
                        onBack = navigator::back
                    )
                }
            }
            entry<Destination.Admin> {
                WithSharedMedia(transitionScope, it) { Administration(session, login, navigator) }
            }
            entry<Destination.AdminPage>(metadata = ContainerTransform) { page ->
                WithSharedMedia(transitionScope, page) {
                    AdminPage(session, page.screen, actions, navigator, context::openWebPage)
                }
            }
            entry<Destination.AdminReport>(metadata = ContainerTransform) { report ->
                WithSharedMedia(transitionScope, report) {
                    ReportScreen(
                        session,
                        report.id,
                        actions,
                        onOpenAccount = { navigator.open(Destination.AdminAccount(it)) },
                        onBack = navigator::back
                    )
                }
            }
            entry<Destination.AdminAccount>(metadata = ContainerTransform) { account ->
                WithSharedMedia(transitionScope, account) {
                    ManagedAccountScreen(
                        session,
                        account.id,
                        onOpenProfile = { navigator.open(Destination.Person(it)) },
                        onBack = navigator::back
                    )
                }
            }
            entry<Destination.AccountPage>(metadata = ContainerTransform) { page ->
                WithSharedMedia(transitionScope, page) {
                    val openPerson = { id: ProfileId -> navigator.open(Destination.Person(id)) }
                    when (page.screen) {
                        AccountScreen.Profile -> ProfileEditorScreen(session, onBack = navigator::back)

                        AccountScreen.Featured -> FeaturedScreen(session, openPerson, onBack = navigator::back)

                        AccountScreen.Privacy -> PrivacyScreen(session, onBack = navigator::back)

                        AccountScreen.PostingDefaults -> PostingDefaultsScreen(session, onBack = navigator::back)

                        AccountScreen.Relationships -> RelationshipsScreen(
                            session,
                            openPerson,
                            onBack = navigator::back
                        )

                        AccountScreen.Filters -> FiltersScreen(
                            session,
                            onOpen = { navigator.open(Destination.Filter(it)) },
                            onBack = navigator::back
                        )
                    }
                }
            }
            entry<Destination.About> {
                AboutScreen(onOpenLicences = { navigator.open(Destination.Licences) }, onBack = navigator::back)
            }
            entry<Destination.Licences> { LicencesScreen(R.raw.aboutlibraries, onBack = navigator::back) }
            entry<Destination.Compose> { compose ->
                val terms = koinInject<Terms>()
                val accepted by terms.accepted.collectAsStateWithLifecycle()
                if (!accepted) {
                    TermsScreen(onAccept = terms::accept, onDecline = navigator::back)
                    return@entry
                }
                ComposerScreen(
                    sessions.value,
                    compose.author ?: session.account.key,
                    compose.task,
                    compose.draft,
                    onOpenDraft = { draft, author ->
                        navigator.back()
                        navigator.open(Destination.Compose(draft = draft, author = author))
                    },
                    onClose = navigator::back
                )
            }
            entry<Destination.Report> { report ->
                ReportScreen(session, report.person, report.handle, report.post, onClose = navigator::back)
            }
            entry<Destination.Filters> {
                FiltersScreen(
                    session,
                    onOpen = { navigator.open(Destination.Filter(it)) },
                    onBack = navigator::back
                )
            }
            entry<Destination.Filter> { filter -> FilterScreen(session, filter.id, onClose = navigator::back) }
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

/** The menu of moderation and administration, which may first ask to sign in again with permission to moderate. */
@Composable
private fun Administration(session: Session, login: LoginViewModel, navigator: Navigator) {
    val context = LocalContext.current
    val state by login.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.browserUrl) {
        state.browserUrl?.let {
            context.openWebPage(it)
            login.onBrowserOpened()
        }
    }
    val error = state.error?.let { error ->
        error.argument?.let { stringResource(error.message, it) } ?: stringResource(error.message)
    }
    AdminMenuScreen(
        session,
        allow = AllowState(working = state.working, error = error),
        onAllow = { login.allowAdministration(session.account) },
        onOpen = { navigator.open(Destination.AdminPage(it)) },
        onOpenWeb = context::openWebPage,
        onBack = navigator::back
    )
}

@Composable
private fun AdminPage(
    session: Session,
    screen: AdminScreen,
    actions: PostActions,
    navigator: Navigator,
    openWeb: (String) -> Unit
) {
    val back = navigator::back
    when (screen) {
        AdminScreen.Reports -> ReportsScreen(session, onOpen = { navigator.open(Destination.AdminReport(it)) }, back)
        AdminScreen.Accounts -> AccountsScreen(session, onOpen = { navigator.open(Destination.AdminAccount(it)) }, back)
        AdminScreen.Hashtags -> HashtagsScreen(session, back)
        AdminScreen.Federation -> FederationScreen(session, back)
        AdminScreen.EmailDomains -> EmailDomainsScreen(session, back)
        AdminScreen.IpRules -> IpRulesScreen(session, back)
        AdminScreen.TrendingPosts -> TrendsScreen(session, TrendKind.Posts, actions, openWeb, back)
        AdminScreen.TrendingHashtags -> TrendsScreen(session, TrendKind.Hashtags, actions, openWeb, back)
        AdminScreen.TrendingLinks -> TrendsScreen(session, TrendKind.Links, actions, openWeb, back)
        AdminScreen.Dashboard -> DashboardScreen(session, back)
        AdminScreen.Health -> HealthScreen(session, openWeb, back)
    }
}

/** For a screen that grows out of the row that was tapped, which shares its bounds. */
private val ContainerTransform =
    NavDisplay.transitionSpec { FadeThroughNavigationTransitions.transform() } +
        NavDisplay.popTransitionSpec { FadeThroughNavigationTransitions.transform() }

@Composable
private fun WithSharedMedia(scope: SharedTransitionScope, screen: Destination, content: @Composable () -> Unit) {
    val visibility = LocalNavAnimatedContentScope.current
    val shared = remember(scope, visibility, screen) { SharedMediaScope(scope, visibility, "$screen") }
    CompositionLocalProvider(LocalSharedMediaScope provides shared, content = content)
}

/** Someone the reader is about to mute or block. */
private data class HideRequest(val person: ProfileId, val handle: String, val block: Boolean)

/** A boost or favourite that waits for the reader to confirm it. */
private data class MarkRequest(val post: PostId, val mark: PostMark)

/** What the post actions ask the reader, and the settings that decide whether they ask. */
private class Questions(
    val settings: SettingsRepository,
    val hide: (HideRequest) -> Unit,
    val delete: (PostId) -> Unit,
    val confirm: (MarkRequest) -> Unit,
    val offerUndo: (PostId, PostMark, Boolean) -> Unit
) {
    fun confirms(mark: PostMark, on: Boolean): Boolean {
        val chosen = settings.settings.value
        return on && when (mark) {
            PostMark.Boost -> chosen.confirmBoosts
            PostMark.Favourite -> chosen.confirmFavourites
            PostMark.Bookmark -> false
        }
    }
}

private class NavigatingPostActions(
    private val navigator: Navigator,
    private val interactions: Interactions,
    override val reader: ProfileId,
    private val questions: Questions,
    private val fromRoot: Boolean
) : PostActions {
    override fun openPost(id: PostId) = open(Destination.Post(id))

    override fun openProfile(id: ProfileId) = open(Destination.Person(id))

    override fun openMedia(post: PostId, index: Int, sharedKey: String) =
        navigator.open(Destination.Media(post, index, sharedKey))

    override fun openPicture(url: String, description: String, sharedKey: String) =
        navigator.open(Destination.Picture(url, description, sharedKey))

    override fun reply(post: PostId) = write(WritingTask.Reply(post))

    override fun quote(post: PostId) = write(WritingTask.Quote(post))

    override fun edit(post: PostId) = write(WritingTask.Edit(post))

    private fun write(task: WritingTask) = navigator.open(Destination.Compose(task))

    override fun delete(post: PostId) = questions.delete(post)

    override fun mark(post: PostId, mark: PostMark, on: Boolean) {
        if (questions.confirms(mark, on)) {
            questions.confirm(MarkRequest(post, mark))
        } else {
            interactions.mark(post, mark, on)
        }
    }

    override fun markByGesture(post: PostId, mark: PostMark, on: Boolean) {
        if (questions.confirms(mark, on)) {
            questions.confirm(MarkRequest(post, mark))
        } else {
            interactions.mark(post, mark, on)
            questions.offerUndo(post, mark, on)
        }
    }

    override fun vote(post: PostId, pollId: String, choices: List<Int>) {
        interactions.vote(post, pollId, choices)
    }

    override fun mute(person: AuthorUi) = questions.hide(HideRequest(person.id, person.handle, block = false))

    override fun block(person: AuthorUi) = questions.hide(HideRequest(person.id, person.handle, block = true))

    override fun report(person: AuthorUi, post: PostId?) =
        navigator.open(Destination.Report(person.id, person.handle, post))

    private fun open(destination: Destination) =
        if (fromRoot) navigator.openFromRoot(destination) else navigator.open(destination)
}

/** Shows how things went, on whatever screen the reader is by then. */
@Composable
private fun InteractionMessages(interactions: Interactions, snackbars: SnackbarHostState) {
    val resources = LocalResources.current
    LaunchedEffect(interactions, resources) {
        interactions.events.collect { event ->
            // Only the latest matters. Without this, messages would queue up for minutes while offline.
            snackbars.currentSnackbarData?.dismiss()
            launch { snackbars.showSnackbar(resources.getString(event.message)) }
        }
    }
}

@get:StringRes
private val InteractionEvent.message
    get() = when (this) {
        is InteractionEvent.Failed -> reason.userMessage

        InteractionEvent.Reported -> R.string.message_reported

        InteractionEvent.Published -> R.string.message_published

        InteractionEvent.Edited -> R.string.message_edited

        InteractionEvent.Deleted -> R.string.message_deleted

        is InteractionEvent.Changed -> when (change) {
            RelationshipChange.Follow -> if (on) R.string.message_followed else R.string.message_unfollowed
            RelationshipChange.Mute -> if (on) R.string.message_muted else R.string.message_unmuted
            RelationshipChange.Block -> if (on) R.string.message_blocked else R.string.message_unblocked
        }
    }

@get:StringRes
private val PostMark.question
    get() = when (this) {
        PostMark.Boost -> R.string.confirm_boost
        PostMark.Favourite -> R.string.confirm_favourite
        PostMark.Bookmark -> R.string.confirm_bookmark
    }

@get:StringRes
private val PostMark.answer
    get() = when (this) {
        PostMark.Boost -> R.string.confirm_boost_yes
        PostMark.Favourite -> R.string.confirm_favourite_yes
        PostMark.Bookmark -> R.string.confirm_bookmark_yes
    }

@StringRes
private fun PostMark.doneMessage(on: Boolean) = when (this) {
    PostMark.Boost -> if (on) R.string.message_boosted else R.string.message_unboosted
    PostMark.Favourite -> if (on) R.string.message_favourited else R.string.message_unfavourited
    PostMark.Bookmark -> if (on) R.string.message_bookmarked else R.string.message_unbookmarked
}

@Composable
private fun MarkDialog(mark: PostMark, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(mark.question)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(mark.answer)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.confirm_cancel)) } }
    )
}

private fun Context.openNotificationSettings() = startActivity(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
)
