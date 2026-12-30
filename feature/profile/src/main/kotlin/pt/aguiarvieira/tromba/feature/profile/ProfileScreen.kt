@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.profile

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.feed.PostFeed
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.RelationshipChange
import pt.aguiarvieira.tromba.core.model.TimelineSource.ProfilePosts.Filter
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.PersonMenu
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.RichText
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.sharedMedia
import pt.aguiarvieira.tromba.core.ui.sharedMediaKey

@get:StringRes
private val Filter.label
    get() = when (this) {
        Filter.Posts -> R.string.profile_filter_posts
        Filter.PostsAndReplies -> R.string.profile_filter_replies
        Filter.Media -> R.string.profile_filter_media
    }

/**
 * @param onBack null for the reader's own profile tab.
 * @param onOpenAccounts opens the account switcher, for the reader's own profile.
 * @param onOpenLists offers to put someone the reader follows into lists.
 * @param onOpenAccount offers the reader's account settings in the menu.
 * @param onEditProfile offers to edit the reader's own profile, below it.
 * @param onOpenAdministration offers the server's moderation and administration there, to its staff.
 * @param onOpenSettings offers the app's settings there.
 */
@Composable
fun ProfileScreen(
    session: Session,
    id: ProfileId,
    actions: PostActions,
    onBack: (() -> Unit)? = null,
    onOpenAccounts: (() -> Unit)? = null,
    onOpenAccount: (() -> Unit)? = null,
    onEditProfile: (() -> Unit)? = null,
    onOpenAdministration: (() -> Unit)? = null,
    onOpenLists: (() -> Unit)? = null,
    onOpenSettings: (() -> Unit)? = null,
    scrollToTop: Flow<Unit> = emptyFlow()
) {
    val viewModel = koinViewModel<ProfileViewModel>(key = "${session.account.key}/${id.value}") {
        parametersOf(session, id)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableStateOf(Filter.Posts) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val container = MaterialTheme.colorScheme.surfaceContainer
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = container,
        topBar = {
            TopAppBar(
                title = {
                    state.profile?.let {
                        RichText(it.author.name, maxLines = 1)
                    }
                },
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(TrombaIcons.Back), stringResource(R.string.profile_back))
                        }
                    }
                },
                actions = {
                    state.profile?.let { profile ->
                        PersonMenu(
                            person = profile.author,
                            url = profile.url,
                            isReader = id == actions.reader,
                            onMute = {
                                if (state.relationship?.muting == true) {
                                    viewModel.change(RelationshipChange.Mute, on = false)
                                } else {
                                    actions.mute(profile.author)
                                }
                            },
                            onBlock = {
                                if (state.relationship?.blocking == true) {
                                    viewModel.change(RelationshipChange.Block, on = false)
                                } else {
                                    actions.block(profile.author)
                                }
                            },
                            onReport = { actions.report(profile.author, post = null) },
                            relationship = state.relationship,
                            extras = when {
                                onOpenSettings != null -> { item ->
                                    if (onOpenAccount != null) {
                                        val label = stringResource(R.string.profile_account)
                                        item(TrombaIcons.Accounts, label, onOpenAccount)
                                    }
                                    if (onOpenAdministration != null) {
                                        val label = stringResource(R.string.profile_administration)
                                        item(TrombaIcons.Administration, label, onOpenAdministration)
                                    }
                                    val settings = stringResource(R.string.profile_settings)
                                    item(TrombaIcons.Settings, settings, onOpenSettings)
                                }

                                onOpenLists != null && state.relationship?.following == true -> { item ->
                                    item(TrombaIcons.List, stringResource(R.string.profile_lists), onOpenLists)
                                }

                                else -> null
                            }
                        )
                    }
                    if (onOpenAccounts != null) AccountButton(session.account, onOpenAccounts)
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = container,
                    scrolledContainerColor = container
                ),
                scrollBehavior = scrollBehavior
            )
        }
    ) { padding ->
        val profile = state.profile
        val error = state.error
        when {
            profile != null -> {
                val feed = viewModel.feed(filter)
                val feedState by feed.state.collectAsStateWithLifecycle()
                PostFeed(feedState, feed, actions, padding, scrollToTop = scrollToTop) {
                    item(key = "header", contentType = "header") {
                        Header(profile, actions::openPicture) {
                            state.relationship?.let { FollowRow(it, state.changing, profile, viewModel::change) }
                            if (onEditProfile != null && id == actions.reader) EditButton(onEditProfile)
                        }
                    }
                    item(key = "filter", contentType = "filter") { FilterPicker(filter, onSelect = { filter = it }) }
                }
            }

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
}

@Composable
private fun Header(
    profile: ProfileUi,
    onOpenPicture: (url: String, description: String, sharedKey: String) -> Unit,
    follow: @Composable () -> Unit
) {
    Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(Modifier.fillMaxWidth().aspectRatio(3f)) {
                ProfilePicture(
                    profile.headerUrl,
                    stringResource(R.string.profile_banner, profile.author.handle),
                    sharedMediaKey("banner"),
                    onOpenPicture,
                    Modifier.matchParentSize()
                )
            }
        }
        Row(
            Modifier.padding(horizontal = 16.dp).offset(y = (-40).dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val shape = MaterialShapes.Cookie9Sided.toShape()
            Surface(Modifier.size(96.dp), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                ProfilePicture(
                    profile.author.avatarUrl,
                    stringResource(R.string.profile_picture, profile.author.handle),
                    sharedMediaKey("avatar"),
                    onOpenPicture,
                    Modifier.clip(shape)
                )
            }
            // Only the picture overlaps the banner, however large the text is.
            Column(Modifier.weight(1f).padding(top = 44.dp)) {
                RichText(profile.author.name, style = MaterialTheme.typography.headlineSmallEmphasized, maxLines = 2)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "@${profile.author.handle}",
                        Modifier.weight(1f, fill = false),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (profile.author.locked) {
                        Icon(
                            painterResource(TrombaIcons.Lock),
                            stringResource(R.string.profile_locked),
                            Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
        Column(
            Modifier.padding(horizontal = 16.dp).offset(y = (-24).dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            follow()
            if (!profile.note.isEmpty) RichText(profile.note, style = MaterialTheme.typography.bodyLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                listOf(
                    stringResource(R.string.profile_posts_count, profile.posts),
                    stringResource(R.string.profile_following_count, profile.following),
                    stringResource(R.string.profile_followers_count, profile.followers)
                ).forEach { Text(it, style = MaterialTheme.typography.labelLargeEmphasized) }
            }
            if (profile.fields.isNotEmpty()) Fields(profile.fields)
        }
    }
}

/** Opens full screen when tapped. */
@Composable
private fun ProfilePicture(
    url: String?,
    description: String,
    sharedKey: String,
    onOpen: (url: String, description: String, sharedKey: String) -> Unit,
    modifier: Modifier
) {
    if (url == null) return
    AsyncImage(
        url,
        contentDescription = description,
        modifier
            .clickable(role = Role.Button) { onOpen(url, description, sharedKey) }
            .sharedMedia(sharedKey)
            .fillMaxSize(),
        contentScale = ContentScale.Crop
    )
}

@Composable
private fun Fields(fields: List<ProfileUi.Field>) {
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        fields.forEachIndexed { index, field ->
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(index, fields.size),
                overlineContent = { RichText(field.name, maxLines = 1) },
                trailingContent = if (field.verified) {
                    {
                        Icon(
                            painterResource(TrombaIcons.Check),
                            stringResource(R.string.profile_verified),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    null
                }
            ) {
                RichText(field.value)
            }
        }
    }
}

@Composable
private fun FilterPicker(selected: Filter, onSelect: (Filter) -> Unit) {
    val labels = Filter.entries.map { stringResource(it.label) }
    key(labels) {
        ButtonGroup(
            overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)
        ) {
            Filter.entries.forEachIndexed { index, filter ->
                toggleableItem(
                    checked = filter == selected,
                    label = labels[index],
                    onCheckedChange = { onSelect(filter) }
                )
            }
        }
    }
}

/** Grows into the profile editor. */
@Composable
private fun EditButton(onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().containerTransform("account:Profile"),
        shapes = ButtonDefaults.shapes()
    ) {
        Icon(painterResource(TrombaIcons.Edit), contentDescription = null)
        Text(stringResource(R.string.profile_edit), Modifier.padding(start = 8.dp))
    }
}
