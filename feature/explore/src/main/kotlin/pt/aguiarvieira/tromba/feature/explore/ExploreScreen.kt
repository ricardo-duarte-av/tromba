@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.explore

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FadeThroughNavigationTransitions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SearchBarDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.feed.PostFeed
import pt.aguiarvieira.tromba.core.model.Hashtag
import pt.aguiarvieira.tromba.core.model.PersonList
import pt.aguiarvieira.tromba.core.model.SearchKind
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.Avatar
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LinkCard
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.MessagePane
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.PostCard
import pt.aguiarvieira.tromba.core.ui.RichText
import pt.aguiarvieira.tromba.core.ui.shownAvatar

private enum class Section(@param:StringRes val label: Int) {
    Posts(R.string.explore_posts),
    People(R.string.explore_people),
    Hashtags(R.string.explore_hashtags),
    News(R.string.explore_news),
    Lists(R.string.explore_lists)
}

/** Search, and what is popular on the reader's server. */
@Composable
fun ExploreScreen(
    session: Session,
    actions: PostActions,
    onOpenHashtag: (String) -> Unit,
    onOpenList: (PersonList) -> Unit,
    scrollToTop: Flow<Unit>
) {
    val viewModel = koinViewModel<ExploreViewModel>(key = "${session.account.key}/explore") { parametersOf(session) }
    var chosen by rememberSaveable { mutableStateOf<Section?>(null) }
    val trending by viewModel.posts.state.collectAsStateWithLifecycle()
    // Many small servers have no trends. An empty page would be a poor start.
    val selected = chosen ?: if (trending.rows?.isEmpty() == true) Section.People else Section.Posts
    val query = rememberTextFieldState()
    LaunchedEffect(viewModel, query) {
        snapshotFlow { query.text.toString().trim() }.collect { viewModel.search(it) }
    }
    val searching = query.text.isNotBlank()
    BackHandler(enabled = searching) { query.clearText() }
    val container = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        containerColor = container,
        topBar = {
            Column {
                TopAppBar(
                    title = { SearchField(query, onSearch = { viewModel.search(it.trim(), resolve = true) }) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = container)
                )
                if (!searching) SectionTabs(selected, onSelect = { chosen = it })
            }
        }
    ) { padding ->
        val states = rememberSaveableStateHolder()
        AnimatedContent(
            selected.takeUnless { searching },
            transitionSpec = { FadeThroughNavigationTransitions.transform() }
        ) { tab ->
            states.SaveableStateProvider(tab?.name ?: "search") {
                when (tab) {
                    null -> Results(viewModel, actions, onOpenHashtag, padding, scrollToTop)

                    Section.Posts ->
                        PostFeed(trending, viewModel.posts, actions, padding, scrollToTop = scrollToTop)

                    Section.People -> People(viewModel.people, actions, padding, scrollToTop)

                    Section.Hashtags -> Hashtags(viewModel.hashtags, onOpenHashtag, padding, scrollToTop)

                    Section.News -> News(viewModel, padding, scrollToTop)

                    Section.Lists -> Lists(viewModel.lists, viewModel::createList, onOpenList, padding, scrollToTop)
                }
            }
        }
    }
}

@Composable
private fun SearchField(query: TextFieldState, onSearch: (String) -> Unit) {
    val focus = LocalFocusManager.current
    Surface(
        Modifier.fillMaxWidth().padding(end = 16.dp),
        shape = SearchBarDefaults.inputFieldShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest
    ) {
        SearchBarDefaults.InputField(
            state = query,
            onSearch = {
                focus.clearFocus()
                onSearch(it)
            },
            expanded = false,
            onExpandedChange = {},
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.explore_search), maxLines = 1) },
            leadingIcon = { Icon(painterResource(TrombaIcons.Search), contentDescription = null) },
            trailingIcon = if (query.text.isEmpty()) {
                null
            } else {
                {
                    IconButton(onClick = { query.clearText() }) {
                        Icon(painterResource(TrombaIcons.Close), stringResource(R.string.explore_clear))
                    }
                }
            }
        )
    }
}

@Composable
private fun SectionTabs(selected: Section, onSelect: (Section) -> Unit) {
    PrimaryScrollableTabRow(
        selectedTabIndex = selected.ordinal,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        edgePadding = 8.dp,
        // Narrower than the default, so that all of them fit on a phone.
        minTabWidth = 64.dp
    ) {
        Section.entries.forEach { section ->
            Tab(
                selected = section == selected,
                onClick = { onSelect(section) },
                text = { Text(stringResource(section.label), maxLines = 1) }
            )
        }
    }
}

@Composable
private fun Results(
    viewModel: ExploreViewModel,
    actions: PostActions,
    onOpenHashtag: (String) -> Unit,
    padding: PaddingValues,
    scrollToTop: Flow<Unit>
) {
    val state by viewModel.results.collectAsStateWithLifecycle()
    LoadedPane(state, viewModel::retrySearch, padding) { results ->
        if (results.isEmpty) {
            val message = if (results.resolved) R.string.explore_nothing_anywhere else R.string.explore_nothing
            MessagePane(message, Modifier.padding(padding))
            return@LoadedPane
        }
        SegmentedColumn(padding, scrollToTop) {
            section(R.string.explore_people, results.people.isNotEmpty())
            itemsIndexed(
                results.people,
                key = { _, person -> "person:${person.id.value}" },
                contentType = { _, _ -> "person" }
            ) { index, person ->
                PersonRow(person, index, results.people.size, onClick = { actions.openProfile(person.id) })
            }
            more(R.string.explore_more_people, results.morePeople, results.loadingMore == SearchKind.People) {
                viewModel.searchMore(SearchKind.People)
            }
            section(R.string.explore_hashtags, results.hashtags.isNotEmpty())
            hashtags(results.hashtags, "found", onOpenHashtag)
            section(R.string.explore_posts, results.posts.isNotEmpty())
            itemsIndexed(
                results.posts,
                key = { _, post -> "search:${post.id.value}" },
                contentType = { _, _ -> "post" }
            ) { index, post ->
                PostCard(post, "search:${post.id.value}", index, results.posts.size, actions)
            }
            more(R.string.explore_more_posts, results.morePosts, results.loadingMore == SearchKind.Posts) {
                viewModel.searchMore(SearchKind.Posts)
            }
        }
    }
}

@Composable
private fun Hashtags(
    loader: Loader<HashtagsUi>,
    onOpenHashtag: (String) -> Unit,
    padding: PaddingValues,
    scrollToTop: Flow<Unit>
) {
    // Again on coming back from a hashtag, which may be followed by now.
    LaunchedEffect(loader) { loader.load() }
    val state by loader.state.collectAsStateWithLifecycle()
    LoadedPane(state, loader::load, padding) { (followed, trending) ->
        if (followed.isEmpty() && trending.isEmpty()) {
            MessagePane(R.string.explore_no_hashtags, Modifier.padding(padding))
            return@LoadedPane
        }
        SegmentedColumn(padding, scrollToTop) {
            section(R.string.explore_followed, followed.isNotEmpty())
            hashtags(followed, "followed", onOpenHashtag)
            section(R.string.explore_trending, trending.isNotEmpty())
            hashtags(trending, "trending", onOpenHashtag)
        }
    }
}

@Composable
private fun People(
    loader: Loader<List<AuthorUi>>,
    actions: PostActions,
    padding: PaddingValues,
    scrollToTop: Flow<Unit>
) {
    LaunchedEffect(loader) { loader.load() }
    val state by loader.state.collectAsStateWithLifecycle()
    LoadedPane(state, loader::load, padding) { people ->
        if (people.isEmpty()) {
            MessagePane(R.string.explore_no_people, Modifier.padding(padding))
            return@LoadedPane
        }
        SegmentedColumn(padding, scrollToTop) {
            itemsIndexed(people, key = { _, it -> it.id.value }, contentType = { _, _ -> "person" }) { index, person ->
                PersonRow(person, index, people.size, onClick = { actions.openProfile(person.id) })
            }
        }
    }
}

@Composable
private fun News(viewModel: ExploreViewModel, padding: PaddingValues, scrollToTop: Flow<Unit>) {
    val loader = viewModel.news
    LaunchedEffect(loader) { loader.load() }
    val state by loader.state.collectAsStateWithLifecycle()
    LoadedPane(state, loader::load, padding) { links ->
        if (links.isEmpty()) {
            MessagePane(R.string.explore_no_news, Modifier.padding(padding))
        } else {
            SegmentedColumn(padding, scrollToTop, spacing = Arrangement.spacedBy(8.dp)) {
                items(links, key = { it.url }, contentType = { "link" }) { LinkCard(it) }
            }
        }
    }
}

@Composable
internal fun <T> LoadedPane(
    state: Loaded<T>,
    onRetry: () -> Unit,
    padding: PaddingValues,
    content: @Composable (T) -> Unit
) {
    val data = state.data
    val error = state.error
    when {
        data != null -> content(data)
        error != null -> ErrorPane(error, onRetry, Modifier.padding(padding))
        else -> LoadingPane(Modifier.padding(padding))
    }
}

@Composable
internal fun SegmentedColumn(
    padding: PaddingValues,
    scrollToTop: Flow<Unit>,
    spacing: Arrangement.Vertical = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    content: LazyListScope.() -> Unit
) {
    val listState = rememberLazyListState()
    LaunchedEffect(scrollToTop) { scrollToTop.collect { listState.animateScrollToItem(0) } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp).fillMaxSize(),
            state = listState,
            contentPadding = padding + PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp),
            verticalArrangement = spacing,
            content = content
        )
    }
}

/** Offers to add to the results above it. */
private fun LazyListScope.more(@StringRes label: Int, visible: Boolean, loading: Boolean, onLoad: () -> Unit) {
    if (!visible) return
    item(key = "more:$label", contentType = "more") {
        Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
            if (loading) {
                LoadingIndicator()
            } else {
                FilledTonalButton(onClick = onLoad) { Text(stringResource(label)) }
            }
        }
    }
}

private fun LazyListScope.section(@StringRes title: Int, visible: Boolean) {
    if (!visible) return
    item(key = "section:$title", contentType = "section") {
        Text(
            stringResource(title),
            Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** @param group keeps a hashtag that is in several groups apart. */
private fun LazyListScope.hashtags(hashtags: List<Hashtag>, group: String, onOpen: (String) -> Unit) = itemsIndexed(
    hashtags,
    key = { _, hashtag -> "$group:${hashtag.name}" },
    contentType = { _, _ -> "hashtag" }
) { index, hashtag ->
    SegmentedListItem(
        onClick = { onOpen(hashtag.name) },
        shapes = ListItemDefaults.segmentedShapes(index, hashtags.size),
        supportingContent = if (hashtag.recentPeople > 0) {
            {
                Text(pluralStringResource(R.plurals.hashtag_people, hashtag.recentPeople, hashtag.recentPeople))
            }
        } else {
            null
        }
    ) {
        Text(stringResource(R.string.hashtag_name, hashtag.name))
    }
}

@Composable
internal fun PersonRow(person: AuthorUi, index: Int, count: Int, onClick: () -> Unit) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        leadingContent = { Avatar(person.shownAvatar(), 40.dp) },
        supportingContent = { Text("@${person.handle}", maxLines = 1) }
    ) {
        RichText(person.name, maxLines = 1)
    }
}

/** For where tapping the person does nothing. */
@Composable
internal fun MemberRow(person: AuthorUi, index: Int, count: Int, action: @Composable () -> Unit) {
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index, count),
        leadingContent = { Avatar(person.shownAvatar(), 40.dp) },
        trailingContent = action,
        supportingContent = { Text("@${person.handle}", maxLines = 1) }
    ) {
        RichText(person.name, maxLines = 1)
    }
}
