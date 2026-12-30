package pt.aguiarvieira.tromba.feature.account

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pt.aguiarvieira.tromba.backend.api.AccountManagement
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.model.EditableProfile
import pt.aguiarvieira.tromba.core.model.ProfileChange
import pt.aguiarvieira.tromba.core.model.ProfileField
import pt.aguiarvieira.tromba.core.model.ProfilePicture
import pt.aguiarvieira.tromba.core.ui.userMessage

/** What the profile form holds, until it is saved. */
@Stable
internal class ProfileForm(profile: EditableProfile) {
    @Stable
    class Field(name: String = "", value: String = "") {
        val name = TextFieldState(name)
        val value = TextFieldState(value)
    }

    val displayName = TextFieldState(profile.displayName)
    val note = TextFieldState(profile.note)
    val fields = profile.fields.map { Field(it.name, it.value) }.toMutableStateList()
    val avatarDescription = profile.avatarDescription?.let(::TextFieldState)
    val headerDescription = profile.headerDescription?.let(::TextFieldState)
    var locked by mutableStateOf(profile.locked)
    var bot by mutableStateOf(profile.bot)
    var showMedia by mutableStateOf(profile.showMedia)
    var showMediaReplies by mutableStateOf(profile.showMediaReplies)
    var showFeatured by mutableStateOf(profile.showFeatured)

    fun change() = ProfileChange(
        displayName = displayName.text.toString().trim(),
        note = note.text.toString().trim(),
        fields = fields.map { ProfileField(it.name.text.toString(), it.value.text.toString()) },
        avatarDescription = avatarDescription?.text?.toString()?.trim(),
        headerDescription = headerDescription?.text?.toString()?.trim(),
        locked = locked,
        bot = bot,
        showMedia = showMedia,
        showMediaReplies = showMediaReplies,
        showFeatured = showFeatured
    )

    companion object {
        /** As many as Mastodon keeps. */
        const val MAX_FIELDS = 4
        const val MAX_NAME = 30
        const val MAX_NOTE = 500
    }
}

/**
 * @property profile null until loaded. Its pictures change at once, the rest when the form is saved.
 * @property message what went wrong with the latest change, until shown.
 * @property done saved, so the screen can close.
 */
internal data class ProfileEditorState(
    val profile: EditableProfile? = null,
    val form: ProfileForm? = null,
    @param:StringRes val error: Int? = null,
    @param:StringRes val message: Int? = null,
    val saving: Boolean = false,
    val uploading: ProfilePicture? = null,
    val done: Boolean = false
)

internal class ProfileEditorViewModel(
    private val session: Session,
    private val accounts: AccountRepository,
    private val pictures: PictureReader
) : ViewModel() {
    private val management: AccountManagement? = session.backend.accountManagement
    private val mutableState = MutableStateFlow(ProfileEditorState())
    val state: StateFlow<ProfileEditorState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        val management = management ?: return
        mutableState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                val profile = management.profile()
                mutableState.update { it.copy(profile = profile, form = ProfileForm(profile)) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
    }

    fun save() {
        val management = management ?: return
        val form = mutableState.value.form ?: return
        if (mutableState.value.saving) return
        mutableState.update { it.copy(saving = true, message = null) }
        viewModelScope.launch {
            try {
                management.saveProfile(form.change())
                // The name and picture show elsewhere in the app too.
                accounts.refresh(session)
                mutableState.update { it.copy(saving = false, done = true) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(saving = false, message = e.userMessage) }
            }
        }
    }

    /** @param uri null removes the picture. */
    fun setPicture(picture: ProfilePicture, uri: Uri?) {
        val management = management ?: return
        if (mutableState.value.uploading != null) return
        mutableState.update { it.copy(uploading = picture, message = null) }
        viewModelScope.launch {
            try {
                val upload = uri?.let { pictures.read(it, picture) }
                val profile = management.setPicture(picture, upload)
                mutableState.update { it.copy(profile = profile, uploading = null) }
                accounts.refresh(session)
            } catch (e: BackendException) {
                mutableState.update { it.copy(uploading = null, message = e.userMessage) }
            } catch (_: IOException) {
                mutableState.update { it.copy(uploading = null, message = R.string.profile_picture_unreadable) }
            }
        }
    }

    fun onMessageShown() = mutableState.update { it.copy(message = null) }
}
