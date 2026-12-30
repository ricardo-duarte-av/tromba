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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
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
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import java.util.UUID
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Account
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.SettingsRepository
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.Visibility
import pt.aguiarvieira.tromba.core.model.WritingTask
import pt.aguiarvieira.tromba.core.ui.Avatar
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.RichText
import pt.aguiarvieira.tromba.core.ui.shownAvatar

/**
 * @param sessions every account the reader can post as.
 * @param author the key of the one to start with. A [draft] has to be one of theirs.
 * @param draft a saved draft to go on with. It knows its own task, so [task] only counts without one.
 * @param onOpenDraft called with the ID of a draft to open instead of this screen, and the key of its author.
 */
@Composable
fun ComposerScreen(
    sessions: List<Session>,
    author: String,
    task: WritingTask,
    draft: String?,
    onOpenDraft: (draft: String, author: String) -> Unit,
    onClose: () -> Unit
) {
    // Saved, so that this screen finds its draft again when Android ended the app meanwhile.
    val draftId = rememberSaveable { draft ?: UUID.randomUUID().toString() }
    var writer by rememberSaveable { mutableStateOf(author) }
    // Going back to an earlier author takes a new view model too: the old one has handed over its draft.
    var turn by rememberSaveable { mutableIntStateOf(0) }
    val session = sessions.find { it.account.key == writer }
    if (session == null) {
        // The other accounts are not known yet.
        LoadingPane()
        return
    }
    val viewModel = koinViewModel<ComposerViewModel>(key = "$writer/compose/$draftId/$turn") {
        parametersOf(ComposerRequest(session, task, draftId))
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.sent) { if (state.sent) onClose() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.saveDraft() }
    val editor = state.editor
    val error = state.error
    when {
        editor != null -> Editor(
            session,
            sessions,
            state,
            editor,
            viewModel,
            onChangeAuthor = {
                if (viewModel.handOver(it)) {
                    writer = it.account.key
                    turn++
                }
            },
            onOpenDraft = { onOpenDraft(it, writer) },
            onClose
        )

        error != null -> Scaffold(
            topBar = { TopAppBar(title = {}, navigationIcon = { CloseButton(onClose) }) }
        ) { ErrorPane(error, viewModel::load, Modifier.padding(it)) }

        else -> LoadingPane()
    }
}

@Composable
private fun CloseButton(onClick: () -> Unit) {
    IconButton(onClick) { Icon(painterResource(TrombaIcons.Close), stringResource(R.string.compose_close)) }
}

@Composable
private fun Editor(
    session: Session,
    sessions: List<Session>,
    state: ComposerState,
    editor: EditorState,
    viewModel: ComposerViewModel,
    onChangeAuthor: (Session) -> Unit,
    onOpenDraft: (String) -> Unit,
    onClose: () -> Unit
) {
    val rules = session.account.capabilities.posting
    val editing = state.task is WritingTask.Edit
    val text = editor.text.text
    val warning = editor.warningText
    val remaining = remember(text, warning) {
        rules.maxCharacters - countCharacters(text.toString(), rules.charactersPerLink) -
            countCharacters(warning, rules.charactersPerLink)
    }
    val changed = viewModel.isChanged(state)
    val poll = editor.poll
    val ready = !state.sending && remaining >= 0 &&
        (text.isNotBlank() || (state.media.isNotEmpty() && poll == null)) &&
        state.media.all { it.id != null } &&
        (poll == null || poll.toPoll() != null) &&
        !(editing && viewModel.isBlank(state))

    var leaving by rememberSaveable { mutableStateOf(false) }
    var undescribed by rememberSaveable { mutableStateOf(false) }
    val settings = koinInject<SettingsRepository>()
    val send = {
        val reminds = settings.settings.value.remindDescriptions
        if (reminds && state.media.any { it.description.text.isBlank() }) undescribed = true else viewModel.send()
    }
    val close = { if (changed && !state.sending) leaving = true else onClose() }
    BackHandler(enabled = changed && !state.sending && !state.sent) { leaving = true }
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(rules.maxMedia.coerceAtLeast(2))) {
        viewModel.attach(it)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(state.task.title)) },
                navigationIcon = { CloseButton(close) },
                actions = {
                    if (state.task == WritingTask.New) DraftsButton(viewModel, onOpenDraft)
                    Button(
                        onClick = send,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.padding(horizontal = 8.dp),
                        enabled = ready
                    ) { Text(stringResource(if (editing) R.string.compose_save else R.string.compose_send)) }
                }
            )
        },
        bottomBar = {
            Tools(
                editor = editor,
                canAttach = poll == null && editor.keptPoll == null && state.media.size < rules.maxMedia,
                onAttach = { picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageAndVideo)) },
                canPoll = state.media.isEmpty() && editor.keptPoll == null,
                visibilities = allowedVisibilities(state.task, state.target?.visibility),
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
                if (sessions.size > 1) {
                    // Other posts only make sense to the account they started from.
                    val free = state.task == WritingTask.New && !state.sending
                    AuthorPicker(session.account, sessions, enabled = free, onChangeAuthor)
                }
                // An answer goes below what it answers, and a quoted post below the words about it.
                val isReply = state.task is WritingTask.Reply
                if (isReply) state.target?.let { Target(it) }
                if (editor.warned) {
                    OutlinedTextField(
                        state = editor.warning,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.compose_warning)) }
                    )
                }
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                TextField(
                    state = editor.text,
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
                poll?.let { PollEditor(it, rules) }
                if (editor.keptPoll != null) {
                    Text(
                        stringResource(R.string.compose_poll_kept),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                state.media.forEach { Attachment(it, rules.maxDescription, viewModel::upload, viewModel::remove) }
                if (state.media.isNotEmpty()) {
                    SwitchRow(stringResource(R.string.compose_sensitive), editor.sensitive) { editor.sensitive = it }
                }
                if (!isReply) state.target?.let { Target(it) }
            }
        }
    }
    if (undescribed) {
        AlertDialog(
            onDismissRequest = { undescribed = false },
            title = { Text(stringResource(R.string.describe_question)) },
            text = { Text(stringResource(R.string.describe_explanation)) },
            confirmButton = {
                TextButton(onClick = { undescribed = false }) { Text(stringResource(R.string.describe_add)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        undescribed = false
                        viewModel.send()
                    }
                ) {
                    val label = if (editing) R.string.describe_save_anyway else R.string.describe_send_anyway
                    Text(stringResource(label))
                }
            }
        )
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.leave_question)) },
            text = { Text(stringResource(R.string.leave_explanation)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        leaving = false
                        viewModel.saveDraft()
                        onClose()
                    }
                ) { Text(stringResource(R.string.leave_save)) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        leaving = false
                        viewModel.discard()
                        onClose()
                    }
                ) { Text(stringResource(R.string.leave_discard)) }
            }
        )
    }
}

@get:StringRes
private val WritingTask.title
    get() = when (this) {
        WritingTask.New -> R.string.compose_title
        is WritingTask.Reply -> R.string.compose_reply_title
        is WritingTask.Quote -> R.string.compose_quote_title
        is WritingTask.Edit -> R.string.compose_edit_title
    }

@Composable
private fun DraftsButton(viewModel: ComposerViewModel, onOpen: (String) -> Unit) {
    val drafts by viewModel.otherDrafts.collectAsStateWithLifecycle(emptyList())
    var open by rememberSaveable { mutableStateOf(false) }
    if (drafts.isEmpty()) return
    IconButton(onClick = { open = true }) {
        Icon(painterResource(TrombaIcons.Drafts), stringResource(R.string.drafts_title))
    }
    if (open) {
        DraftSheet(
            drafts,
            onOpen = {
                open = false
                viewModel.saveDraft()
                onOpen(it)
            },
            onDelete = viewModel::deleteDraft,
            onDismiss = { open = false }
        )
    }
}

/** Shows who the post will be from. */
@Composable
private fun AuthorPicker(author: Account, sessions: List<Session>, enabled: Boolean, onChange: (Session) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val description = stringResource(R.string.compose_author, author.handle)
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text("@${author.handle}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            modifier = Modifier.semantics { contentDescription = description },
            enabled = enabled,
            leadingIcon = { Avatar(author.avatarUrl, 24.dp) },
            trailingIcon = if (enabled) {
                { Icon(painterResource(TrombaIcons.DropDown), contentDescription = null) }
            } else {
                null
            }
        )
        DropdownMenu(open, onDismissRequest = { open = false }) {
            sessions.forEach { session ->
                val isAuthor = session.account.key == author.key
                DropdownMenuItem(
                    text = { Text("@${session.account.handle}") },
                    onClick = {
                        open = false
                        if (!isAuthor) onChange(session)
                    },
                    modifier = Modifier.semantics { selected = isAuthor },
                    leadingIcon = { Avatar(session.account.avatarUrl, 32.dp) },
                    trailingIcon = if (isAuthor) {
                        { Icon(painterResource(TrombaIcons.Check), contentDescription = null) }
                    } else {
                        null
                    }
                )
            }
        }
    }
}

@Composable
private fun Target(post: PostUi) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Avatar(post.author.shownAvatar(), 32.dp)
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
    editor: EditorState,
    canAttach: Boolean,
    onAttach: () -> Unit,
    canPoll: Boolean,
    visibilities: List<Visibility>,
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
            IconToggleButton(
                checked = editor.poll != null,
                onCheckedChange = { editor.poll = if (it) PollDraft() else null },
                enabled = canPoll
            ) {
                Icon(painterResource(TrombaIcons.Poll), stringResource(R.string.compose_poll))
            }
            IconToggleButton(editor.warned, onCheckedChange = { editor.warned = it }) {
                Icon(painterResource(TrombaIcons.Warning), stringResource(R.string.compose_warning))
            }
            VisibilityPicker(editor.visibility, visibilities) { editor.visibility = it }
            Spacer(Modifier.weight(1f))
            val description = stringResource(R.string.compose_remaining, remaining)
            Text(
                remaining.toString(),
                Modifier.padding(end = 8.dp).semantics { contentDescription = description },
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.run { if (remaining < 0) error else onSurfaceVariant }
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
        Visibility.Public -> R.string.compose_visibility_public
        Visibility.Unlisted -> R.string.compose_visibility_unlisted
        Visibility.Followers -> R.string.compose_visibility_followers
        Visibility.Direct -> R.string.compose_visibility_direct
    }

@Composable
private fun VisibilityPicker(visibility: Visibility, allowed: List<Visibility>, onChange: (Visibility) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, enabled = allowed.size > 1) {
            Icon(
                painterResource(visibility.icon),
                stringResource(R.string.compose_visibility, stringResource(visibility.label))
            )
        }
        DropdownMenu(open, onDismissRequest = { open = false }) {
            allowed.forEach {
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
