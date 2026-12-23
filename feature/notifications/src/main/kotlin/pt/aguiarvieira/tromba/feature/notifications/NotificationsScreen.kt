@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.notifications

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FadeThroughNavigationTransitions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.MessagePane
import pt.aguiarvieira.tromba.core.ui.PostActions

private enum class Tab(@param:StringRes val label: Int) {
    All(R.string.notifications_all),
    Mentions(R.string.notifications_mentions)
}

@Composable
fun NotificationsScreen(session: Session, actions: PostActions, scrollToTop: Flow<Unit>) {
    var selected by rememberSaveable { mutableStateOf(Tab.All) }
    var showDelivery by rememberSaveable { mutableStateOf(false) }
    AskForPermission()
    if (showDelivery) DeliverySheet(onDismiss = { showDelivery = false })
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val container = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = container,
        topBar = {
            TopAppBar(
                title = { TabPicker(selected, onSelect = { selected = it }) },
                actions = {
                    IconButton(onClick = { showDelivery = true }) {
                        Icon(
                            painterResource(TrombaIcons.Settings),
                            contentDescription = stringResource(R.string.delivery_open)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = container,
                    scrolledContainerColor = container
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        val states = rememberSaveableStateHolder()
        AnimatedContent(selected, transitionSpec = { FadeThroughNavigationTransitions.transform() }) { tab ->
            states.SaveableStateProvider(tab) {
                Notifications(session, mentionsOnly = tab == Tab.Mentions, actions, padding, scrollToTop)
            }
        }
    }
}

@Composable
private fun TabPicker(selected: Tab, onSelect: (Tab) -> Unit) {
    val labels = Tab.entries.map { stringResource(it.label) }
    ButtonGroup(overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) }) {
        Tab.entries.forEachIndexed { index, tab ->
            toggleableItem(checked = tab == selected, label = labels[index], onCheckedChange = { onSelect(tab) })
        }
    }
}

@Composable
private fun Notifications(
    session: Session,
    mentionsOnly: Boolean,
    actions: PostActions,
    padding: PaddingValues,
    scrollToTop: Flow<Unit>
) {
    val viewModel = koinViewModel<NotificationsViewModel>(
        key = "${session.account.key}/notifications/$mentionsOnly"
    ) { parametersOf(NotificationsRequest(session, mentionsOnly)) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unread by viewModel.unread.collectAsStateWithLifecycle()
    // Something new came in while the reader is here, or since they last were.
    LaunchedEffect(unread) { if (unread > 0) viewModel.refresh() }

    val pullState = rememberPullToRefreshState()
    val pulling = state.refreshing && state.rows != null
    PullToRefreshBox(
        isRefreshing = pulling,
        onRefresh = viewModel::refresh,
        modifier = Modifier.fillMaxSize(),
        state = pullState,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullState,
                isRefreshing = pulling,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding())
            )
        }
    ) {
        val rows = state.rows
        val error = state.error
        when {
            rows == null && error != null -> ErrorPane(error, viewModel::refresh, Modifier.padding(padding))
            rows == null -> LoadingPane(Modifier.padding(padding))
            rows.isEmpty() && !state.hasOlder -> MessagePane(R.string.notifications_empty, Modifier.padding(padding))
            else -> Rows(state, rows, viewModel, actions, padding, scrollToTop)
        }
    }
}

@Composable
private fun Rows(
    state: NotificationsUiState,
    rows: List<NotificationUi>,
    viewModel: NotificationsViewModel,
    actions: PostActions,
    padding: PaddingValues,
    scrollToTop: Flow<Unit>
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTop) { scrollToTop.collect { listState.animateScrollToItem(0) } }
    LaunchedEffect(listState, rows.size, state.refreshing) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - PREFETCH_DISTANCE
        }.filter { it }.collect { viewModel.loadOlder() }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.fillMaxSize().widthIn(max = 640.dp),
            state = listState,
            contentPadding = padding + PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            itemsIndexed(
                rows,
                key = { _, row -> row.key },
                contentType = { _, row -> row.kind.showsWholePost }
            ) { index, row ->
                NotificationRow(
                    row,
                    index,
                    rows.size,
                    actions,
                    answering = row.key in state.answering,
                    onAnswer = { viewModel.answer(row, it) }
                )
            }
            if (state.hasOlder || state.error != null) {
                item(key = "status", contentType = "status") {
                    Status(state.error, state.hasOlder, onLoad = { viewModel.loadOlder(retry = true) })
                }
            }
        }
    }
}

@Composable
private fun Status(error: Int?, hasOlder: Boolean, onLoad: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (error == null) {
            LoadingIndicator()
        } else {
            Text(stringResource(error))
            if (hasOlder) {
                FilledTonalButton(onClick = onLoad) { Text(stringResource(R.string.notifications_load_older)) }
            }
        }
    }
}

private const val PREFETCH_DISTANCE = 10
