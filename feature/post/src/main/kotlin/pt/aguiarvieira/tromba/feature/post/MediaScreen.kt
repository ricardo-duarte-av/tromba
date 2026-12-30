@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.post

import androidx.annotation.OptIn as AndroidOptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player as MediaPlayer
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.material3.Player
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.Attachment
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.LocalPostDisplay
import pt.aguiarvieira.tromba.core.ui.MediaUi
import pt.aguiarvieira.tromba.core.ui.accessibleDescription
import pt.aguiarvieira.tromba.core.ui.browserLink
import pt.aguiarvieira.tromba.core.ui.sharedMedia

/** Shows a post's media full screen. @param sharedKey of the thumbnail that was tapped. */
@Composable
fun MediaScreen(session: Session, id: PostId, startIndex: Int, sharedKey: String, onClose: () -> Unit) {
    val viewModel = koinViewModel<MediaViewModel>(key = "${session.account.key}/${id.value}") {
        parametersOf(session, id)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val media = state.media
    val error = state.error
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        when {
            media != null -> Pages(media, startIndex, sharedKey, onClose)

            error != null -> Box {
                ErrorPane(error, viewModel::load)
                Bar(title = "", onClose)
            }

            else -> LoadingPane()
        }
    }
}

/** Shows one picture full screen. @param sharedKey of the smaller one that was tapped. */
@Composable
fun PictureScreen(url: String, description: String, sharedKey: String, onClose: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Box {
            ZoomableAsyncImage(
                model = url,
                contentDescription = description,
                modifier = Modifier.sharedMedia(sharedKey).fillMaxSize()
            )
            Bar(title = "", onClose)
        }
    }
}

@Composable
private fun Pages(media: List<MediaUi>, startIndex: Int, sharedKey: String, onClose: () -> Unit) {
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(media.indices)) { media.size }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(pager, key = { media[it].id }) { page ->
            val item = media[page]
            val shared = if (page == startIndex) Modifier.sharedMedia(sharedKey) else Modifier
            when (item.kind) {
                Attachment.Kind.Image -> ZoomableAsyncImage(
                    model = item.url,
                    contentDescription = item.accessibleDescription(),
                    modifier = shared.fillMaxSize()
                )

                Attachment.Kind.Unknown -> OpenInBrowser(item.url)

                else -> Playback(item, active = pager.settledPage == page, shared)
            }
        }
        val title = if (media.size > 1) {
            stringResource(R.string.media_position, pager.currentPage + 1, media.size)
        } else {
            ""
        }
        Bar(title, onClose)
        media[pager.currentPage].description?.let { Description(it, Modifier.align(Alignment.BottomCenter)) }
    }
}

@Composable
private fun Bar(title: String, onClose: () -> Unit) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            FilledTonalIconButton(onClick = onClose) {
                Icon(painterResource(TrombaIcons.Close), stringResource(R.string.media_close))
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0f)
        )
    )
}

@Composable
private fun Description(text: String, modifier: Modifier) {
    Surface(
        modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f)
    ) {
        Text(
            text,
            Modifier.heightIn(max = 120.dp).verticalScroll(rememberScrollState()).padding(16.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun OpenInBrowser(url: String) {
    val uriHandler = LocalUriHandler.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Button(onClick = { uriHandler.openUri(browserLink(url)) }) { Text(stringResource(R.string.media_open_browser)) }
    }
}

/** Video, audio and animations. Holds a player only while on screen, because devices have few decoders. */
@AndroidOptIn(UnstableApi::class)
@Composable
private fun Playback(item: MediaUi, active: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val loops = item.kind == Attachment.Kind.Gif
    val player = remember(item.url) {
        ExoPlayer.Builder(context).setHandleAudioBecomingNoisy(true).build().apply {
            setMediaItem(MediaItem.fromUri(item.url))
            if (loops) {
                repeatMode = MediaPlayer.REPEAT_MODE_ONE
                volume = 0f
            }
        }
    }
    // Without autoplay the reader starts it with the controls, which animations then need too.
    val autoplay = LocalPostDisplay.current.autoplay
    DisposableEffect(player) { onDispose { player.release() } }
    LifecycleStartEffect(player) { onStopOrDispose { player.pause() } }
    LaunchedEffect(player, active) {
        if (active) {
            player.prepare()
            if (autoplay) player.play()
        } else {
            player.pause()
        }
    }
    val description = item.accessibleDescription()
    Player(
        player = player,
        modifier = modifier.fillMaxSize().semantics { contentDescription = description },
        showControls = !loops || !autoplay
    )
}
