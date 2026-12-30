@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.account

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.ProfilePicture
import pt.aguiarvieira.tromba.core.ui.Avatar
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SectionHeader
import pt.aguiarvieira.tromba.core.ui.SwitchRow
import pt.aguiarvieira.tromba.core.ui.containerTransform

/** Changes the name, bio, pictures and fields of the reader's profile, as the server's profile page does. */
@Composable
fun ProfileEditorScreen(session: Session, onBack: () -> Unit) {
    val viewModel = koinViewModel<ProfileEditorViewModel>(key = "${session.account.key}/profile-editor") {
        parametersOf(session)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) { if (state.done) onBack() }
    val snackbars = remember { SnackbarHostState() }
    val resources = LocalResources.current
    LaunchedEffect(state.message) {
        state.message?.let {
            viewModel.onMessageShown()
            snackbars.showSnackbar(resources.getString(it))
        }
    }
    ManagementScaffold(
        title = stringResource(R.string.profile_title),
        onBack = onBack,
        modifier = Modifier.containerTransform("account:${AccountScreen.Profile.name}"),
        snackbars = snackbars,
        actions = {
            if (state.form != null) {
                Button(
                    onClick = viewModel::save,
                    enabled = !state.saving && state.uploading == null,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.padding(end = 8.dp)
                ) { Text(stringResource(R.string.profile_save)) }
            }
        }
    ) { padding ->
        val profile = state.profile
        val form = state.form
        val error = state.error
        when {
            profile != null && form != null -> Form(
                avatarUrl = profile.avatarUrl,
                headerUrl = profile.headerUrl,
                form = form,
                uploading = state.uploading,
                enabled = !state.saving,
                onPicture = viewModel::setPicture,
                padding = padding
            )

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
}

@Composable
private fun Form(
    avatarUrl: String?,
    headerUrl: String?,
    form: ProfileForm,
    uploading: ProfilePicture?,
    enabled: Boolean,
    onPicture: (ProfilePicture, Uri?) -> Unit,
    padding: PaddingValues
) {
    Box(
        Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Pictures(avatarUrl, headerUrl, uploading, onPicture)
            form.avatarDescription?.let {
                TextInput(it, R.string.profile_avatar_description, enabled, multiline = true)
            }
            form.headerDescription?.let {
                TextInput(it, R.string.profile_header_description, enabled, multiline = true)
            }
            TextInput(form.displayName, R.string.profile_display_name, enabled, limit = ProfileForm.MAX_NAME)
            TextInput(form.note, R.string.profile_note, enabled, multiline = true, limit = ProfileForm.MAX_NOTE)
            Fields(form, enabled)
            Options(form, enabled)
        }
    }
}

/** The header with the avatar in front of it, each with a button to change it. */
@Composable
private fun Pictures(
    avatarUrl: String?,
    headerUrl: String?,
    uploading: ProfilePicture?,
    onPicture: (ProfilePicture, Uri?) -> Unit
) {
    Box(Modifier.fillMaxWidth().padding(bottom = 48.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(HEADER_RATIO)
                .clip(MaterialTheme.shapes.extraLarge)
                .background(MaterialTheme.colorScheme.secondaryContainer)
        ) {
            if (headerUrl != null) {
                AsyncImage(
                    model = headerUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
            PictureButton(
                ProfilePicture.Header,
                hasPicture = headerUrl != null,
                busy = uploading == ProfilePicture.Header,
                enabled = uploading == null,
                onPicture = onPicture,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
            )
        }
        Box(Modifier.align(Alignment.BottomStart).offset(x = 16.dp, y = 40.dp)) {
            Avatar(
                avatarUrl,
                AVATAR_SIZE,
                Modifier.border(4.dp, MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large)
            )
            PictureButton(
                ProfilePicture.Avatar,
                hasPicture = avatarUrl != null,
                busy = uploading == ProfilePicture.Avatar,
                enabled = uploading == null,
                onPicture = onPicture,
                modifier = Modifier.align(Alignment.BottomEnd).offset(x = 12.dp, y = 8.dp)
            )
        }
    }
}

/** Offers a new picture from the photo picker, or to remove the one there is. */
@Composable
private fun PictureButton(
    picture: ProfilePicture,
    hasPicture: Boolean,
    busy: Boolean,
    enabled: Boolean,
    onPicture: (ProfilePicture, Uri?) -> Unit,
    modifier: Modifier = Modifier
) {
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) onPicture(picture, uri)
    }
    var menu by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(
        if (picture == ProfilePicture.Avatar) R.string.profile_change_avatar else R.string.profile_change_header
    )
    Box(modifier) {
        if (busy) {
            Box(
                Modifier.size(48.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) { LoadingIndicator(Modifier.size(36.dp)) }
        } else {
            FilledTonalIconButton(onClick = { menu = true }, enabled = enabled) {
                Icon(painterResource(TrombaIcons.Camera), label)
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.profile_choose_picture)) },
                leadingIcon = { Icon(painterResource(TrombaIcons.Image), contentDescription = null) },
                onClick = {
                    menu = false
                    picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                }
            )
            if (hasPicture) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.profile_remove_picture)) },
                    leadingIcon = { Icon(painterResource(TrombaIcons.Delete), contentDescription = null) },
                    onClick = {
                        menu = false
                        onPicture(picture, null)
                    }
                )
            }
        }
    }
}

@Composable
private fun TextInput(
    state: TextFieldState,
    label: Int,
    enabled: Boolean,
    multiline: Boolean = false,
    limit: Int? = null
) {
    OutlinedTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(stringResource(label)) },
        lineLimits = if (multiline) {
            TextFieldLineLimits.MultiLine(minHeightInLines = 2)
        } else {
            TextFieldLineLimits.SingleLine
        },
        supportingText = limit?.let {
            {
                val count = state.text.length
                Text(
                    stringResource(R.string.profile_characters_left, it - count),
                    color = if (count > it) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        },
        isError = limit != null && state.text.length > limit
    )
}

/** The table on the profile, as name and value pairs. */
@Composable
private fun Fields(form: ProfileForm, enabled: Boolean) {
    SectionHeader(stringResource(R.string.profile_fields), detail = stringResource(R.string.profile_fields_detail))
    form.fields.forEachIndexed { index, field ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    state = field.name,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    label = { Text(stringResource(R.string.profile_field_name, index + 1)) },
                    lineLimits = TextFieldLineLimits.SingleLine
                )
                OutlinedTextField(
                    state = field.value,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    label = { Text(stringResource(R.string.profile_field_value, index + 1)) },
                    lineLimits = TextFieldLineLimits.SingleLine
                )
            }
            IconButton(onClick = { form.fields.removeAt(index) }, enabled = enabled) {
                Icon(painterResource(TrombaIcons.Delete), stringResource(R.string.profile_field_remove, index + 1))
            }
        }
    }
    AnimatedVisibility(form.fields.size < ProfileForm.MAX_FIELDS) {
        OutlinedButton(
            onClick = { form.fields.add(ProfileForm.Field()) },
            enabled = enabled,
            shapes = ButtonDefaults.shapes()
        ) {
            Icon(painterResource(TrombaIcons.Add), contentDescription = null)
            Text(stringResource(R.string.profile_field_add), Modifier.padding(start = 8.dp))
        }
    }
}

/** One switch of [Options]. */
private class Option(val title: Int, val checked: Boolean, val onChange: (Boolean) -> Unit, val detail: Int? = null) {
    var enabled = true
}

@Composable
private fun Options(form: ProfileForm, enabled: Boolean) {
    SectionHeader(stringResource(R.string.profile_options))
    val showMedia = form.showMedia
    val showMediaReplies = form.showMediaReplies
    val showFeatured = form.showFeatured
    val options = listOfNotNull(
        Option(R.string.profile_locked, form.locked, { form.locked = it }, R.string.profile_locked_detail),
        Option(R.string.profile_bot, form.bot, { form.bot = it }, R.string.profile_bot_detail),
        showMedia?.let { Option(R.string.profile_show_media, it, { on -> form.showMedia = on }) },
        showMediaReplies?.let {
            Option(R.string.profile_show_media_replies, it, { on -> form.showMediaReplies = on })
                .apply { this.enabled = showMedia != false }
        },
        showFeatured?.let { Option(R.string.profile_show_featured, it, { on -> form.showFeatured = on }) }
    )
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        options.forEachIndexed { index, option ->
            SwitchRow(
                stringResource(option.title),
                RowPosition(index, options.size),
                option.checked,
                onCheckedChange = option.onChange,
                detail = option.detail?.let { stringResource(it) },
                enabled = enabled && option.enabled
            )
        }
    }
}

private const val HEADER_RATIO = 3f
private val AVATAR_SIZE = 96.dp
