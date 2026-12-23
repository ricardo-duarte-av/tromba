@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.post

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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.PostCard
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.R as UiR

/** A post with what it answers above it and its replies below. */
@Composable
fun ThreadScreen(session: Session, id: PostId, actions: PostActions, onBack: () -> Unit) {
    val viewModel = koinViewModel<ThreadViewModel>(key = "${session.account.key}/${id.value}") {
        parametersOf(session, id)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.gone) { if (state.gone) onBack() }
    val colors = MaterialTheme.colorScheme
    Scaffold(
        containerColor = colors.surfaceContainer,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.thread_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(TrombaIcons.Back), stringResource(R.string.thread_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.surfaceContainer,
                    scrolledContainerColor = colors.surfaceContainer
                )
            )
        }
    ) { padding ->
        val error = state.error
        when {
            state.posts.isNotEmpty() -> Posts(state, id, actions, viewModel::load, padding)
            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))
            else -> LoadingPane(Modifier.padding(padding))
        }
    }
}

@Composable
private fun Posts(
    state: ThreadState,
    focusedId: PostId,
    actions: PostActions,
    onRetry: () -> Unit,
    padding: PaddingValues
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        // The post is there from the start, usually from the cache. When the rest arrives, its key keeps it in place
        // while the posts it answers appear above.
        LazyColumn(
            modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
            contentPadding = padding + PaddingValues(horizontal = 8.dp) + PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            itemsIndexed(state.posts, key = { _, post -> post.id.value }, contentType = { _, _ -> "post" }) { i, post ->
                PostCard(
                    post = post,
                    rowKey = "thread:${post.id.value}",
                    index = i,
                    count = state.posts.size,
                    actions = actions,
                    focused = post.id == focusedId
                )
            }
            if (state.loading || state.error != null) {
                item(key = "status", contentType = "status") { Status(state.error, onRetry) }
            }
        }
    }
}

@Composable
private fun Status(error: Int?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        if (error == null) {
            LoadingIndicator()
        } else {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(stringResource(error))
                FilledTonalButton(onClick = onRetry) { Text(stringResource(UiR.string.retry)) }
            }
        }
    }
}

/** @property posts what is known so far, in reading order. @property gone the reader deleted the post. */
internal data class ThreadState(
    val posts: List<PostUi> = emptyList(),
    val loading: Boolean = true,
    val error: Int? = null,
    val gone: Boolean = false
)
