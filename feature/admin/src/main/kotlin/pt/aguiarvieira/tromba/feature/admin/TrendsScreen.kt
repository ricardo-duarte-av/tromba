@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.model.TrendCandidate
import pt.aguiarvieira.tromba.core.model.TrendKind
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.PagedList
import pt.aguiarvieira.tromba.core.ui.PagedPane
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.PostCard
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

/**
 * Something that wants to trend, with its post ready to show.
 *
 * @property decision what the reader decided in this visit: approved, rejected, or nothing yet.
 */
internal data class TrendItem(val candidate: TrendCandidate, val post: PostUi? = null, val decision: Boolean? = null)

internal class TrendsViewModel(session: Session, private val kind: TrendKind) : ViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    val items = PagedList(viewModelScope) { cursor ->
        val page = administration.trends(kind, cursor)
        withContext(Dispatchers.Default) {
            Page(
                page.items.map { candidate ->
                    TrendItem(candidate, (candidate as? TrendCandidate.OfPost)?.post?.toUi())
                },
                page.next
            )
        }
    }
    private val mutableMessage = MutableStateFlow<Int?>(null)
    val message: StateFlow<Int?> = mutableMessage.asStateFlow()

    fun review(item: TrendItem, approve: Boolean) {
        val id = item.candidate.id
        decide(id, approve)
        viewModelScope.launch {
            try {
                administration.reviewTrend(kind, id, approve)
            } catch (e: BackendException) {
                decide(id, item.decision)
                mutableMessage.value = e.userMessage
            }
        }
    }

    private fun decide(id: String, decision: Boolean?) =
        items.change { list -> list.map { if (it.candidate.id == id) it.copy(decision = decision) else it } }

    fun onMessageShown() {
        mutableMessage.value = null
    }
}

/** What wants to trend on the server, for moderators to allow or not. */
@Composable
fun TrendsScreen(
    session: Session,
    kind: TrendKind,
    actions: PostActions,
    onOpenWeb: (String) -> Unit,
    onBack: () -> Unit
) {
    val viewModel = koinViewModel<TrendsViewModel>(key = "${session.account.key}/admin/trends/$kind") {
        parametersOf(session, kind)
    }
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    ShowMessage(message, snackbars, viewModel::onMessageShown)
    ManagementScaffold(
        title = stringResource(kind.title),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${kind.screen.name}"),
        snackbars = snackbars
    ) { padding ->
        PagedPane(viewModel.items, padding, R.string.trends_empty) { items ->
            itemsIndexed(items, key = { _, item -> item.candidate.id }, contentType = { _, _ -> kind.name }) {
                    index,
                    item
                ->
                val position = RowPosition(index, items.size)
                val review = @Composable { Review(item) { viewModel.review(item, it) } }
                when (val candidate = item.candidate) {
                    is TrendCandidate.OfPost -> PostCard(
                        requireNotNull(item.post),
                        "trend:${candidate.id}",
                        index,
                        items.size,
                        actions,
                        Modifier.animateItem(),
                        header = review
                    )

                    is TrendCandidate.OfHashtag -> MenuRow(
                        "#${candidate.hashtag.name}",
                        position,
                        onClick = null,
                        modifier = Modifier.animateItem(),
                        icon = TrombaIcons.Tag,
                        detail = stringResource(
                            R.string.hashtags_uses,
                            candidate.hashtag.uses,
                            candidate.hashtag.people
                        ),
                        trailing = review
                    )

                    is TrendCandidate.OfLink -> MenuRow(
                        candidate.card.title.ifBlank { candidate.card.url },
                        position,
                        onClick = { onOpenWeb(candidate.card.url) },
                        modifier = Modifier.animateItem(),
                        icon = TrombaIcons.News,
                        detail = candidate.card.provider.ifBlank { candidate.card.url },
                        trailing = review
                    )
                }
            }
        }
    }
}

/** Allows or rejects one candidate, and says whether it still waits for review. */
@Composable
private fun Review(item: TrendItem, onReview: (Boolean) -> Unit) {
    val pending = item.decision == null && item.candidate.requiresReview
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (pending) {
            Text(
                stringResource(R.string.trends_pending),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
            ToggleButton(
                checked = item.decision == true,
                onCheckedChange = { onReview(true) },
                shapes = ButtonGroupDefaults.connectedLeadingButtonShapes()
            ) {
                Icon(painterResource(TrombaIcons.Approve), stringResource(R.string.trends_approve))
            }
            ToggleButton(
                checked = item.decision == false,
                onCheckedChange = { onReview(false) },
                shapes = ButtonGroupDefaults.connectedTrailingButtonShapes()
            ) {
                Icon(painterResource(TrombaIcons.Close), stringResource(R.string.trends_reject))
            }
        }
    }
}

@get:StringRes
private val TrendKind.title
    get() = when (this) {
        TrendKind.Posts -> R.string.admin_trending_posts
        TrendKind.Hashtags -> R.string.admin_trending_hashtags
        TrendKind.Links -> R.string.admin_trending_links
    }

private val TrendKind.screen
    get() = when (this) {
        TrendKind.Posts -> AdminScreen.TrendingPosts
        TrendKind.Hashtags -> AdminScreen.TrendingHashtags
        TrendKind.Links -> AdminScreen.TrendingLinks
    }
