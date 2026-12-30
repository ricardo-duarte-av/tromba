package pt.aguiarvieira.tromba.core.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.model.Cursor
import pt.aguiarvieira.tromba.core.model.Page

/**
 * A list that a server gives out in pages.
 *
 * @property items null until the first page is in.
 * @property error why the latest page did not come, if it did not.
 * @property end whether there is nothing more to ask for.
 */
data class Paged<T>(
    val items: List<T>? = null,
    @param:StringRes val error: Int? = null,
    val loading: Boolean = false,
    val refreshing: Boolean = false,
    val end: Boolean = false
)

/** Asks for one page after another from [start], and from the first again on [refresh]. Changes show at once. */
class PagedList<T>(private val scope: CoroutineScope, private val load: suspend (Cursor?) -> Page<T>) {
    private val mutableState = MutableStateFlow(Paged<T>())
    val state: StateFlow<Paged<T>> = mutableState.asStateFlow()
    private var next: Cursor? = null
    private var job: Job? = null

    /** Asks for the first page, unless it has been asked for. Lists that are not on screen yet wait for it. */
    fun start() {
        if (job == null) refresh()
    }

    fun refresh() {
        job?.cancel()
        next = null
        mutableState.update { it.copy(refreshing = it.items != null, loading = true, error = null) }
        job = fetch(replace = true)
    }

    /** Asks for the next page, unless one is on the way or there is none. */
    fun more() {
        val current = mutableState.value
        if (current.loading || current.end || current.items == null) return
        mutableState.update { it.copy(loading = true, error = null) }
        job = fetch(replace = false)
    }

    /** Starts again from where it failed. */
    fun retry() = if (mutableState.value.items == null) refresh() else more()

    fun change(transform: (List<T>) -> List<T>) = mutableState.update { it.copy(items = it.items?.let(transform)) }

    private fun fetch(replace: Boolean) = scope.launch {
        try {
            val page = load(if (replace) null else next)
            next = page.next
            mutableState.update {
                it.copy(
                    items = if (replace) page.items else it.items.orEmpty() + page.items,
                    loading = false,
                    refreshing = false,
                    end = page.next == null
                )
            }
        } catch (e: BackendException) {
            mutableState.update { it.copy(loading = false, refreshing = false, error = e.userMessage) }
        }
    }
}

/** What comes after the items: a sign that more are coming, or why they did not. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
fun <T> LazyListScope.pagingFooter(paged: Paged<T>, onRetry: () -> Unit) {
    val error = paged.error
    when {
        error != null -> item(key = "paging:error", contentType = "paging") {
            Column(
                Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(error), style = MaterialTheme.typography.bodyMedium)
                Button(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.retry)) }
            }
        }

        paged.loading && !paged.refreshing -> item(key = "paging:loading", contentType = "paging") {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
        }
    }
}

/** Calls [onMore] when the reader comes near the end of the list. */
@Composable
fun LoadMoreNearEnd(state: LazyListState, onMore: () -> Unit) {
    val more by rememberUpdatedState(onMore)
    LaunchedEffect(state) {
        snapshotFlow {
            val info = state.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            // With the count, a page too short to scroll still asks for the next one.
            (last >= info.totalItemsCount - NEAR_END) to info.totalItemsCount
        }.distinctUntilChanged().filter { it.first }.collect { more() }
    }
}

private const val NEAR_END = 5

/**
 * A [PagedList] on screen: loading, failing, empty, or its items with more as the reader scrolls, and pull to refresh.
 *
 * @param refreshOnShow asks again each time it comes on screen, for lists that other screens change.
 * @param empty what to say when there are no items.
 */
@Composable
fun <T> PagedPane(
    list: PagedList<T>,
    padding: PaddingValues,
    @StringRes empty: Int,
    modifier: Modifier = Modifier,
    refreshOnShow: Boolean = false,
    content: LazyListScope.(List<T>) -> Unit
) {
    LaunchedEffect(list) { if (refreshOnShow) list.refresh() else list.start() }
    val paged: Paged<T> by list.state.collectAsState()
    val items = paged.items
    val error = paged.error
    when {
        items == null && error != null -> ErrorPane(error, list::retry, modifier.padding(padding))

        items == null -> LoadingPane(modifier.padding(padding))

        else -> PullToRefreshBox(paged.refreshing, onRefresh = list::refresh, modifier.fillMaxSize()) {
            if (items.isEmpty() && paged.end) {
                MessagePane(empty, Modifier.padding(padding))
            } else {
                val state = rememberLazyListState()
                LoadMoreNearEnd(state, list::more)
                ManagementList(padding, state = state) {
                    content(items)
                    pagingFooter(paged, list::retry)
                }
            }
        }
    }
}
