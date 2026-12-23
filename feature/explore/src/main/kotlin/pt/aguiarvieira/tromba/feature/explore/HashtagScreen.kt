@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.explore

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.feed.PostFeed
import pt.aguiarvieira.tromba.core.ui.PostActions

/** Posts with a hashtag. Following it brings them to the home timeline. @param name without the `#`. */
@Composable
fun HashtagScreen(session: Session, name: String, actions: PostActions, onBack: () -> Unit) {
    val viewModel = koinViewModel<HashtagViewModel>(key = "${session.account.key}/hashtag/$name") {
        parametersOf(session, name)
    }
    val state by viewModel.feed.state.collectAsStateWithLifecycle()
    val following by viewModel.following.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()
    val container = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = container,
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.hashtag_name, name), maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(TrombaIcons.Back), stringResource(R.string.hashtag_back))
                    }
                },
                actions = {
                    following?.let { on ->
                        FilledTonalToggleButton(on, viewModel::follow, Modifier.padding(end = 8.dp)) {
                            Text(stringResource(if (on) R.string.hashtag_following else R.string.hashtag_follow))
                        }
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
        PostFeed(state, viewModel.feed, actions, padding)
    }
}
