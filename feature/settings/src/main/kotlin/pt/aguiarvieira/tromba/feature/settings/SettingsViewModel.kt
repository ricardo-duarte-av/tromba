package pt.aguiarvieira.tromba.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.SettingsRepository
import pt.aguiarvieira.tromba.core.model.Settings
import pt.aguiarvieira.tromba.core.model.Visibility

/**
 * What new posts of the account get when they do not say, as kept by its server.
 *
 * @property failed whether the server refused the last change, which is then undone here.
 */
internal data class PostingDefaults(
    val visibility: Visibility,
    val language: String?,
    val saving: Boolean = false,
    val failed: Boolean = false
)

internal class SettingsViewModel(private val session: Session, private val repository: SettingsRepository) :
    ViewModel() {
    val settings: StateFlow<Settings> = repository.settings

    private val mutablePosting = MutableStateFlow(
        session.account.capabilities.posting.let { PostingDefaults(it.defaultVisibility, it.defaultLanguage) }
    )
    val posting: StateFlow<PostingDefaults> = mutablePosting.asStateFlow()

    fun update(change: (Settings) -> Settings) = repository.update(change)

    /** Shows the change at once and takes it back if the server refuses. */
    fun savePosting(visibility: Visibility, language: String?) {
        val before = mutablePosting.value
        if (before.saving) return
        mutablePosting.value = before.copy(visibility = visibility, language = language, saving = true, failed = false)
        viewModelScope.launch {
            val saved = repository.savePostingDefaults(session, visibility, language)
            mutablePosting.update {
                if (saved) it.copy(saving = false) else before.copy(saving = false, failed = true)
            }
        }
    }
}

val settingsModule = module {
    viewModel { (session: Session) -> SettingsViewModel(session, get()) }
}
