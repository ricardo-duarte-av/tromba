@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.R
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.navigation.TopLevelDestination

@Composable
internal fun HomeScreen(onPostClick: (String) -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        // Segmented list items are surface-coloured, so the page behind them has to be a step darker.
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.destination_home)) },
                subtitle = { Text(stringResource(R.string.home_subtitle)) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = padding + PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            itemsIndexed(samplePosts, key = { _, post ->
                post.id.value
            }, contentType = { _, _ -> "post" }) { index, post ->
                SegmentedListItem(
                    onClick = { onPostClick(post.id.value) },
                    shapes = ListItemDefaults.segmentedShapes(index, samplePosts.size),
                    supportingContent = { Text(post.text) }
                ) {
                    Text(post.author)
                }
            }
        }
    }
}

@Composable
internal fun PostScreen(id: String, onBack: () -> Unit) {
    val post = samplePosts.firstOrNull { it.id.value == id }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.post_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(TrombaIcons.Back), stringResource(R.string.navigate_back))
                    }
                }
            )
        }
    ) { padding ->
        Text(
            text = post?.text.orEmpty(),
            style = MaterialTheme.typography.headlineSmallEmphasized,
            modifier = Modifier.padding(padding).padding(16.dp)
        )
    }
}

@Composable
internal fun NoPostSelected() {
    CenteredText(stringResource(R.string.post_none_selected))
}

@Composable
internal fun PlaceholderScreen(destination: TopLevelDestination) {
    Scaffold(
        topBar = { LargeFlexibleTopAppBar(title = { Text(stringResource(destination.label)) }) }
    ) { padding ->
        CenteredText(stringResource(R.string.not_built_yet), Modifier.padding(padding))
    }
}

@Composable
private fun CenteredText(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
