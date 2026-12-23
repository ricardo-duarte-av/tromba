@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.composer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.NewPost
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.Visibility
import pt.aguiarvieira.tromba.core.ui.Avatar
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.RichText

/** @param replyTo null for a post of its own. */
@Composable
fun ComposerScreen(session: Session, replyTo: PostId?, onClose: () -> Unit) {
    val viewModel = koinViewModel<ComposerViewModel>(key = "${session.account.key}/compose/${replyTo?.value}") {
        parametersOf(ComposerRequest(session, replyTo))
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.sent) { if (state.sent) onClose() }
    val error = state.error
    when {
        state.loading -> LoadingPane()
        error != null -> ErrorPane(error, viewModel::loadTarget)
        else -> Editor(session, state, viewModel, onClose)
    }
}

@Composable
private fun Editor(session: Session, state: ComposerState, viewModel: ComposerViewModel, onClose: () -> Unit) {
    val rules = session.account.capabilities.posting
    val target = state.target
    val initialText = remember { target?.let { replyMentions(it.original, session.account.handle) }.orEmpty() }
    val initialWarning = target?.original?.contentWarning.orEmpty()
    val text = rememberTextFieldState(initialText)
    val warning = rememberTextFieldState(initialWarning)
    var warned by rememberSaveable { mutableStateOf(initialWarning.isNotBlank()) }
    var sensitive by rememberSaveable { mutableStateOf(false) }
    var poll by rememberSaveable { mutableStateOf<PollDraft?>(null) }
    var visibility by rememberSaveable {
        // A reply never reaches more people than what it answers.
        mutableStateOf(maxOf(rules.defaultVisibility, target?.original?.visibility ?: Visibility.Public))
    }

    val warningText = if (warned) warning.text.toString() else ""
    val remaining = remember(text.text, warningText) {
        rules.maxCharacters - countCharacters(text.text.toString(), rules.charactersPerLink) -
            countCharacters(warningText, rules.charactersPerLink)
    }
    val changed = text.text.toString() != initialText || state.media.isNotEmpty() || poll != null
    val ready = !state.sending && remaining >= 0 &&
        (text.text.isNotBlank() || (state.media.isNotEmpty() && poll == null)) &&
        state.media.all { it.id != null } &&
        poll.let { it == null || it.toPoll() != null }

    var discarding by rememberSaveable { mutableStateOf(false) }
    val close = { if (changed && !state.sending) discarding = true else onClose() }
    BackHandler(enabled = changed && !state.sent) { close() }
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(rules.maxMedia.coerceAtLeast(2))) {
        viewModel.attach(it)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(if (target == null) R.string.compose_title else R.string.compose_reply_title))
                },
                navigationIcon = {
                    IconButton(onClick = close) {
                        Icon(painterResource(TrombaIcons.Close), stringResource(R.string.compose_close))
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            viewModel.send(
                                NewPost(
                                    text = text.text.toString().trim(),
                                    contentWarning = warningText.trim(),
                                    visibility = visibility,
                                    sensitive = sensitive && state.media.isNotEmpty(),
                                    poll = poll?.toPoll()
                                )
                            )
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.padding(horizontal = 8.dp),
                        enabled = ready
                    ) { Text(stringResource(R.string.compose_send)) }
                }
            )
        },
        bottomBar = {
            Tools(
                canAttach = poll == null && state.media.size < rules.maxMedia,
                onAttach = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo)) },
                canPoll = state.media.isEmpty(),
                hasPoll = poll != null,
                onPoll = { poll = if (it) PollDraft() else null },
                warned = warned,
                onWarn = { warned = it },
                visibility = visibility,
                onVisibility = { visibility = it },
                remaining = remaining
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (state.sending) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                target?.let { Target(it.shown) }
                if (warned) {
                    OutlinedTextField(
                        state = warning,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.compose_warning)) }
                    )
                }
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                TextField(
                    state = text,
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    enabled = !state.sending,
                    textStyle = MaterialTheme.typography.bodyLarge,
                    placeholder = { Text(stringResource(R.string.compose_text)) },
                    lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 4),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent
                    )
                )
                poll?.let { PollEditor(it, rules, onChange = { changedPoll -> poll = changedPoll }) }
                state.media.forEach { Attachment(it, rules.maxDescription, viewModel::upload, viewModel::remove) }
                if (state.media.isNotEmpty()) {
                    SwitchRow(stringResource(R.string.compose_sensitive), sensitive) { sensitive = it }
                }
            }
        }
    }
    if (discarding) {
        AlertDialog(
            onDismissRequest = { discarding = false },
            title = { Text(stringResource(R.string.discard_question)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        discarding = false
                        onClose()
                    }
                ) { Text(stringResource(R.string.discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { discarding = false }) { Text(stringResource(R.string.discard_keep)) }
            }
        )
    }
}

@Composable
private fun Target(post: PostUi) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(post.author.avatarUrl, 32.dp)
            Column {
                RichText(post.author.name, style = MaterialTheme.typography.titleSmallEmphasized, maxLines = 1)
                RichText(
                    post.contentWarning ?: post.body,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 4
                )
            }
        }
    }
}

@Composable
private fun Attachment(media: AttachedMedia, maxDescription: Int, onRetry: (Uri) -> Unit, onRemove: (Uri) -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AsyncImage(
                    media.uri,
                    contentDescription = null,
                    Modifier
                        .size(80.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentScale = ContentScale.Crop
                )
                OutlinedTextField(
                    state = media.description,
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.media_description)) },
                    inputTransformation = InputTransformation.maxLengthTrim(maxDescription)
                )
                IconButton(onClick = { onRemove(media.uri) }) {
                    Icon(painterResource(TrombaIcons.Close), stringResource(R.string.media_remove))
                }
            }
            if (media.failed) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.media_failed),
                        Modifier.weight(1f),
                        color = MaterialTheme.colorScheme.error
                    )
                    TextButton(onClick = { onRetry(media.uri) }) { Text(stringResource(R.string.media_retry)) }
                }
            } else if (media.id == null) {
                val description = stringResource(R.string.media_uploading)
                LinearWavyProgressIndicator(
                    Modifier.fillMaxWidth().semantics { contentDescription = description }
                )
            }
        }
    }
}

@Composable
private fun Tools(
    canAttach: Boolean,
    onAttach: () -> Unit,
    canPoll: Boolean,
    hasPoll: Boolean,
    onPoll: (Boolean) -> Unit,
    warned: Boolean,
    onWarn: (Boolean) -> Unit,
    visibility: Visibility,
    onVisibility: (Visibility) -> Unit,
    remaining: Int
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onAttach, enabled = canAttach) {
                Icon(painterResource(TrombaIcons.Image), stringResource(R.string.compose_add_media))
            }
            IconToggleButton(hasPoll, onCheckedChange = onPoll, enabled = canPoll) {
                Icon(painterResource(TrombaIcons.Poll), stringResource(R.string.compose_poll))
            }
            IconToggleButton(warned, onCheckedChange = onWarn) {
                Icon(painterResource(TrombaIcons.Warning), stringResource(R.string.compose_warning))
            }
            VisibilityPicker(visibility, onVisibility)
            Spacer(Modifier.weight(1f))
            val description = stringResource(R.string.compose_remaining, remaining)
            Text(
                remaining.toString(),
                Modifier.padding(end = 8.dp).semantics { contentDescription = description },
                style = MaterialTheme.typography.labelLarge,
                color = if (remaining <
                    0
                ) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

private val Visibility.icon
    get() = when (this) {
        Visibility.Public -> TrombaIcons.Public
        Visibility.Unlisted -> TrombaIcons.Unlisted
        Visibility.Followers -> TrombaIcons.Lock
        Visibility.Direct -> TrombaIcons.Direct
    }

@get:StringRes
private val Visibility.label
    get() = when (this) {
        Visibility.Public -> R.string.visibility_public
        Visibility.Unlisted -> R.string.visibility_unlisted
        Visibility.Followers -> R.string.visibility_followers
        Visibility.Direct -> R.string.visibility_direct
    }

@Composable
private fun VisibilityPicker(visibility: Visibility, onChange: (Visibility) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                painterResource(visibility.icon),
                stringResource(R.string.compose_visibility, stringResource(visibility.label))
            )
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            Visibility.entries.forEach {
                DropdownMenuItem(
                    text = { Text(stringResource(it.label)) },
                    onClick = {
                        open = false
                        onChange(it)
                    },
                    leadingIcon = { Icon(painterResource(it.icon), contentDescription = null) }
                )
            }
        }
    }
}
