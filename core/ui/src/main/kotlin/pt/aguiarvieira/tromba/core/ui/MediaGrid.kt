package pt.aguiarvieira.tromba.core.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.Attachment

/** @param onOpen gets the index and the key to use with [sharedMedia] on the next screen. */
@Composable
internal fun MediaGrid(
    media: List<MediaUi>,
    hidden: Boolean,
    rowKey: String,
    onOpen: (Int, String) -> Unit,
    modifier: Modifier = Modifier,
    sensitive: Boolean = hidden
) {
    var revealed by rememberSaveable { mutableStateOf(!hidden) }
    val ratio = if (media.size == 1) media[0].aspectRatio.coerceIn(TALLEST, WIDEST) else GRID_RATIO
    Box(
        modifier.fillMaxWidth().aspectRatio(ratio).clip(MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center
    ) {
        val cell = @Composable { index: Int, cellModifier: Modifier ->
            val key = sharedMediaKey("$rowKey:$index")
            MediaThumbnail(media[index], revealed, key, { onOpen(index, key) }, cellModifier.fillMaxSize())
        }
        // Mastodon sends up to four. Other servers allow more, which the viewer shows.
        Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
            when (media.size) {
                1 -> cell(0, Modifier)

                2 -> {
                    cell(0, Modifier.weight(1f))
                    cell(1, Modifier.weight(1f))
                }

                3 -> {
                    cell(0, Modifier.weight(1f))
                    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(GAP)) {
                        cell(1, Modifier.weight(1f))
                        cell(2, Modifier.weight(1f))
                    }
                }

                else -> repeat(2) { column ->
                    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(GAP)) {
                        cell(column, Modifier.weight(1f))
                        cell(column + 2, Modifier.weight(1f))
                    }
                }
            }
        }
        if (!revealed) {
            FilledTonalButton(onClick = { revealed = true }) {
                Text(stringResource(if (sensitive) R.string.media_show else R.string.media_show_any))
            }
        }
    }
}

/** What the authors wrote about their pictures, for everyone. Screen readers already hear it on the pictures. */
@Composable
internal fun MediaDescriptions(media: List<MediaUi>, modifier: Modifier = Modifier) {
    val descriptions = media.mapNotNull { it.description?.takeIf(String::isNotBlank) }
    if (descriptions.isEmpty()) return
    Column(modifier.clearAndSetSemantics {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        descriptions.forEach {
            Text(
                stringResource(R.string.media_description_shown, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MediaThumbnail(
    media: MediaUi,
    revealed: Boolean,
    sharedKey: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Box(
            Modifier.clickable(enabled = revealed, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            media.placeholder?.let {
                Image(it, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            if (!revealed) return@Box
            if (media.thumbnailUrl != null) {
                AsyncImage(
                    model = media.thumbnailUrl,
                    contentDescription = media.accessibleDescription(),
                    modifier = Modifier.sharedMedia(sharedKey).fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            when (media.kind) {
                Attachment.Kind.Video -> Badge { Icon(painterResource(TrombaIcons.Play), media.badgeDescription()) }
                Attachment.Kind.Audio -> Badge { Icon(painterResource(TrombaIcons.Audio), media.badgeDescription()) }
                Attachment.Kind.Gif -> Badge { Text(stringResource(R.string.media_gif_badge)) }
                Attachment.Kind.Unknown -> Badge { Icon(painterResource(TrombaIcons.Link), media.badgeDescription()) }
                Attachment.Kind.Image -> Unit
            }
        }
    }
}

@Composable
private fun Badge(content: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.full, color = MaterialTheme.colorScheme.secondaryContainer) {
        Box(Modifier.padding(12.dp), contentAlignment = Alignment.Center) { content() }
    }
}

/** The thumbnail already carries the description when there is one. */
@Composable
private fun MediaUi.badgeDescription(): String? = if (thumbnailUrl == null) accessibleDescription() else null

/** Says so when the author gave no description, because silence would hide that there is a picture at all. */
@Composable
fun MediaUi.accessibleDescription(): String = description ?: stringResource(
    when (kind) {
        Attachment.Kind.Image -> R.string.media_image
        Attachment.Kind.Gif -> R.string.media_gif
        Attachment.Kind.Video -> R.string.media_video
        Attachment.Kind.Audio -> R.string.media_audio
        Attachment.Kind.Unknown -> R.string.media_unknown
    }
)

private val GAP = 2.dp
private const val GRID_RATIO = 1.5f
private const val TALLEST = 0.8f
private const val WIDEST = 2.5f
