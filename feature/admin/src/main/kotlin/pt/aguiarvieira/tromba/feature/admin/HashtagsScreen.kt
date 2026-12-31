@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.ManagedHashtag
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuIcon
import pt.aguiarvieira.tromba.core.ui.PagedPane
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SwitchRow
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.rememberFullSheetState

/**
 * The hashtags people use, one row each with what it may do. Tapping a row opens a sheet that changes that, so the
 * list stays calm and each switch plainly belongs to its hashtag.
 */
@Composable
fun HashtagsScreen(session: Session, onBack: () -> Unit) {
    val viewModel = koinViewModel<HashtagsViewModel>(key = "${session.account.key}/admin/hashtags") {
        parametersOf(session)
    }
    val message by viewModel.message.collectAsStateWithLifecycle()
    val paged by viewModel.hashtags.state.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    ShowMessage(message, snackbars, viewModel::onMessageShown)
    ManagementScaffold(
        title = stringResource(R.string.admin_hashtags),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${AdminScreen.Hashtags.name}"),
        snackbars = snackbars
    ) { padding ->
        PagedPane(viewModel.hashtags, padding, R.string.hashtags_empty) { hashtags ->
            hashtags.forEachIndexed { index, hashtag ->
                item(key = "tag:${hashtag.id}", contentType = "tag") {
                    HashtagRow(
                        hashtag,
                        RowPosition(index, hashtags.size),
                        onClick = { open = hashtag.id },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
    paged.items?.find { it.id == open }?.let { hashtag ->
        HashtagSheet(hashtag, onChange = viewModel::change, onDismiss = { open = null })
    }
}

@Composable
private fun HashtagRow(hashtag: ManagedHashtag, position: RowPosition, onClick: () -> Unit, modifier: Modifier) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(position.index, position.count),
        modifier = modifier,
        leadingContent = { MenuIcon(TrombaIcons.Tag) },
        trailingContent = { Icon(painterResource(TrombaIcons.Tune), contentDescription = null) },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.hashtags_uses, hashtag.uses, hashtag.people))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Status(hashtag.usable, R.string.hashtags_usable_on, R.string.hashtags_usable_off)
                    Status(hashtag.trendable, R.string.hashtags_trendable_on, R.string.hashtags_trendable_off)
                    Status(hashtag.listable, R.string.hashtags_listable_on, R.string.hashtags_listable_off)
                }
            }
        }
    ) {
        Text("#${hashtag.name}", style = MaterialTheme.typography.titleMediumEmphasized)
    }
}

/** What a hashtag may do, with a tick or a block, so that what is off stands out without reading. */
@Composable
private fun Status(on: Boolean, @StringRes onLabel: Int, @StringRes offLabel: Int) {
    val colour = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            painterResource(if (on) TrombaIcons.Check else TrombaIcons.Block),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = colour
        )
        Text(
            stringResource(if (on) onLabel else offLabel),
            style = MaterialTheme.typography.labelLarge,
            color = if (on) MaterialTheme.colorScheme.onSurfaceVariant else colour
        )
    }
}

@Composable
private fun HashtagSheet(
    hashtag: ManagedHashtag,
    onChange: (ManagedHashtag, (ManagedHashtag) -> ManagedHashtag) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            Column(Modifier.padding(horizontal = 8.dp).padding(bottom = 16.dp)) {
                Text(
                    "#${hashtag.name}",
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
                Text(
                    stringResource(R.string.hashtags_uses, hashtag.uses, hashtag.people),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SwitchRow(
                stringResource(R.string.hashtags_usable),
                RowPosition(0, 3),
                hashtag.usable,
                onCheckedChange = { on -> onChange(hashtag) { it.copy(usable = on) } }
            )
            SwitchRow(
                stringResource(R.string.hashtags_trendable),
                RowPosition(1, 3),
                hashtag.trendable,
                onCheckedChange = { on -> onChange(hashtag) { it.copy(trendable = on) } }
            )
            SwitchRow(
                stringResource(R.string.hashtags_listable),
                RowPosition(2, 3),
                hashtag.listable,
                onCheckedChange = { on -> onChange(hashtag) { it.copy(listable = on) } }
            )
        }
    }
}
