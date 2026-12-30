@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.timeline

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FadeThroughNavigationTransitions
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.Capabilities
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.SettingsRepository
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.feed.FeedController
import pt.aguiarvieira.tromba.core.feed.PostFeed
import pt.aguiarvieira.tromba.core.model.TimelineItem
import pt.aguiarvieira.tromba.core.model.TimelineSource
import pt.aguiarvieira.tromba.core.ui.PostActions

internal class TimelineViewModel(
    session: Session,
    source: TimelineSource,
    timelines: TimelineRepository,
    settings: SettingsRepository
) : ViewModel() {
    val feed = FeedController(
        timelines.timeline(session, source),
        viewModelScope,
        // Only home: elsewhere the reader went looking for exactly those posts.
        leftOut = if (source == TimelineSource.Home) {
            settings.settings.map { chosen -> { item: TimelineItem -> chosen.hidesOnHome(item) } }
        } else {
            flowOf { _: TimelineItem -> false }
        }
    )
}

val timelineModule = module {
    viewModel { (session: Session, source: TimelineSource) -> TimelineViewModel(session, source, get(), get()) }
}

private enum class Feed(@param:StringRes val label: Int, val source: TimelineSource) {
    Home(R.string.timeline_home, TimelineSource.Home),
    Local(R.string.timeline_local, TimelineSource.Local),
    Federated(R.string.timeline_federated, TimelineSource.Federated)
}

private fun Capabilities.feeds() = buildList {
    add(Feed.Home)
    if (localTimeline) add(Feed.Local)
    if (federatedTimeline) add(Feed.Federated)
}

/**
 * The reader's home timeline, and the public ones their server offers.
 *
 * @param accountButton shows whose timeline it is and leads to the other accounts.
 */
@Composable
fun TimelineScreen(
    session: Session,
    actions: PostActions,
    scrollToTop: Flow<Unit>,
    accountButton: @Composable () -> Unit,
    onCompose: () -> Unit
) {
    val feeds = session.account.capabilities.feeds()
    var selected by rememberSaveable { mutableStateOf(Feed.Home) }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        floatingActionButton = {
            FloatingActionButton(onClick = onCompose) {
                Icon(painterResource(TrombaIcons.Edit), stringResource(R.string.timeline_compose))
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    if (feeds.size > 1) {
                        FeedPicker(feeds, selected, onSelect = { selected = it })
                    } else {
                        Text(stringResource(Feed.Home.label))
                    }
                },
                actions = { accountButton() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        val states = rememberSaveableStateHolder()
        AnimatedContent(selected, transitionSpec = { FadeThroughNavigationTransitions.transform() }) { feed ->
            states.SaveableStateProvider(feed) { Feed(session, feed.source, actions, padding, scrollToTop) }
        }
    }
}

@Composable
private fun Feed(
    session: Session,
    source: TimelineSource,
    actions: PostActions,
    padding: PaddingValues,
    scrollToTop: Flow<Unit>
) {
    val viewModel = koinViewModel<TimelineViewModel>(key = "${session.account.key}/$source") {
        parametersOf(session, source)
    }
    val state by viewModel.feed.state.collectAsStateWithLifecycle()
    PostFeed(state, viewModel.feed, actions, padding, scrollToTop = scrollToTop)
}

@Composable
private fun FeedPicker(feeds: List<Feed>, selected: Feed, onSelect: (Feed) -> Unit) {
    val labels = feeds.map { stringResource(it.label) }
    ButtonGroup(overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) }) {
        feeds.forEachIndexed { index, feed ->
            toggleableItem(checked = feed == selected, label = labels[index], onCheckedChange = { onSelect(feed) })
        }
    }
}
