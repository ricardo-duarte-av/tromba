@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.composer

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.core.data.SavedDraft
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.WritingTask
import pt.aguiarvieira.tromba.core.ui.relative
import pt.aguiarvieira.tromba.core.ui.rememberFullSheetState

@Composable
internal fun DraftSheet(
    drafts: List<SavedDraft>,
    onOpen: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
        ) {
            item(key = "title", contentType = "title") {
                Text(
                    stringResource(R.string.drafts_title),
                    Modifier.padding(bottom = 16.dp),
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
            }
            itemsIndexed(drafts, key = { _, saved -> saved.id }, contentType = { _, _ -> "draft" }) { index, saved ->
                SegmentedListItem(
                    onClick = { onOpen(saved.id) },
                    shapes = ListItemDefaults.segmentedShapes(index, drafts.size),
                    overlineContent = saved.draft.task.label?.let { { Text(stringResource(it)) } },
                    supportingContent = { Text(saved.savedAt.relative()) },
                    trailingContent = {
                        IconButton(onClick = { onDelete(saved.id) }) {
                            Icon(painterResource(TrombaIcons.Delete), stringResource(R.string.drafts_delete))
                        }
                    }
                ) {
                    val text = saved.draft.text.trim()
                    Text(
                        text.ifEmpty { stringResource(R.string.drafts_no_text) },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@get:StringRes
private val WritingTask.label: Int?
    get() = when (this) {
        WritingTask.New -> null
        is WritingTask.Reply -> R.string.compose_reply_title
        is WritingTask.Quote -> R.string.compose_quote_title
        is WritingTask.Edit -> R.string.compose_edit_title
    }
