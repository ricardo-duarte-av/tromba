@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.core.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.MessagePane
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.PostCard
import pt.aguiarvieira.tromba.core.ui.R as UiR

/**
 * A timeline with pull to refresh, gaps and endless loading.
 *
 * @param scrollToTop emits when the reader asks to go to the top, for example by tapping the selected tab again.
 * @param header scrolls with the posts. With a header, its items show even while there are no posts.
 */
@Composable
fun PostFeed(
    state: FeedState,
    controller: FeedController,
    actions: PostActions,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    scrollToTop: Flow<Unit> = emptyFlow(),
    header: (LazyListScope.() -> Unit)? = null
) {
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = state.refreshing && state.rows != null,
        onRefresh = controller::refresh,
        modifier = modifier.fillMaxSize(),
        state = pullState,
        indicator = {
            PullToRefreshDefaults.LoadingIndicator(
                state = pullState,
                isRefreshing = state.refreshing && state.rows != null,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = contentPadding.calculateTopPadding())
            )
        }
    ) {
        val rows = state.rows
        when {
            rows != null || header != null ->
                Rows(state, rows.orEmpty(), controller, actions, contentPadding, scrollToTop, header)

            state.error != null -> ErrorPane(state.error, controller::refresh, Modifier.padding(contentPadding))

            else -> LoadingPane(Modifier.padding(contentPadding))
        }
    }
}

@Composable
private fun Rows(
    state: FeedState,
    rows: List<FeedRow>,
    controller: FeedController,
    actions: PostActions,
    contentPadding: PaddingValues,
    scrollToTop: Flow<Unit>,
    header: (LazyListScope.() -> Unit)?
) {
    if (rows.isEmpty() && header == null) {
        MessagePane(R.string.feed_empty, Modifier.padding(contentPadding))
        return
    }
    val listState = rememberSaveable(saver = LazyListState.Saver) {
        LazyListState(state.startIndex, state.startOffset)
    }
    LaunchedEffect(scrollToTop) { scrollToTop.collect { listState.scrollToTop() } }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.filter { !it }.collect {
            val key = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.key as? String ?: return@collect
            controller.savePosition(key, listState.firstVisibleItemScrollOffset)
        }
    }
    LaunchedEffect(listState, rows.size, state.refreshing) {
        snapshotFlow {
            val info = listState.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - PREFETCH_DISTANCE
        }.filter { it }.collect { controller.loadOlder() }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        val direction = LocalLayoutDirection.current
        LazyColumn(
            // Long lines are hard to read, so wide windows get margins instead.
            modifier = Modifier.widthIn(max = MAX_WIDTH).fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(
                start = contentPadding.calculateStartPadding(direction) + 8.dp,
                end = contentPadding.calculateEndPadding(direction) + 8.dp,
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding() + BUTTON_SPACE
            ),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            header?.invoke(this)
            if (rows.isEmpty()) item(key = "status", contentType = "status") { Status(state, controller) }
            items(rows, key = { it.key }, contentType = { it.javaClass }) { row ->
                when (row) {
                    is FeedRow.Post -> PostCard(row.post, row.key, row.groupIndex, row.groupCount, actions)

                    is FeedRow.Gap -> GapRow(
                        last = row.last,
                        loading = row.key in state.loadingGaps || (row.last && state.error == null),
                        onLoad = { controller.fill(row.gap) }
                    )
                }
            }
        }
        if (header == null) NewPostsButton(rows, listState, Modifier.padding(contentPadding))
    }
}

@Composable
private fun Status(state: FeedState, controller: FeedController) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        when {
            state.error != null -> ErrorPaneInList(state.error, controller::refresh)
            state.rows == null -> LoadingIndicator()
            else -> Text(stringResource(R.string.feed_empty), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ErrorPaneInList(message: Int, onRetry: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(stringResource(message), style = MaterialTheme.typography.titleMedium)
        FilledTonalButton(onClick = onRetry) { Text(stringResource(UiR.string.retry)) }
    }
}

@Composable
private fun GapRow(last: Boolean, loading: Boolean, onLoad: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
        if (loading) {
            LoadingIndicator()
        } else {
            FilledTonalButton(onClick = onLoad) {
                Text(stringResource(if (last) R.string.feed_load_older else R.string.feed_load_missing))
            }
        }
    }
}

/** Refreshing keeps the reader's place, so this is how they learn that something arrived above it. */
@Composable
private fun NewPostsButton(rows: List<FeedRow>, listState: LazyListState, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val atTop by remember(listState) { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    val newest = rows.firstOrNull()?.key
    var seen by rememberSaveable { mutableStateOf(newest) }
    if (atTop) seen = newest
    SmallExtendedFloatingActionButton(
        onClick = { scope.launch { listState.scrollToTop() } },
        modifier = modifier
            .padding(top = 8.dp)
            .animateFloatingActionButton(visible = !atTop && seen != newest, alignment = Alignment.TopCenter),
        elevation = FloatingActionButtonDefaults.loweredElevation()
    ) {
        Icon(painterResource(TrombaIcons.Up), contentDescription = null)
        Text(stringResource(R.string.feed_new_posts), Modifier.padding(start = 8.dp))
    }
}

/** Jumps most of the way first. Animating past hundreds of posts would compose every one of them. */
private suspend fun LazyListState.scrollToTop() {
    if (firstVisibleItemIndex > JUMP_FROM) scrollToItem(JUMP_FROM)
    animateScrollToItem(0)
}

private const val PREFETCH_DISTANCE = 10
private const val JUMP_FROM = 6
private val MAX_WIDTH = 640.dp

/** Lets the last post scroll clear of a floating action button. */
private val BUTTON_SPACE = 88.dp
