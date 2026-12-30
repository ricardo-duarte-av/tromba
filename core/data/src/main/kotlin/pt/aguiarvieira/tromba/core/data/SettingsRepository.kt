package pt.aguiarvieira.tromba.core.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.model.Settings
import pt.aguiarvieira.tromba.core.model.Visibility

/** The reader's choices on this device. Read once at start, so that the first frame already follows them. */
class SettingsRepository internal constructor(context: Context, private val accounts: AccountRepository) {
    private val preferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val mutableSettings = MutableStateFlow(read())
    val settings: StateFlow<Settings> = mutableSettings.asStateFlow()

    fun update(change: (Settings) -> Settings) {
        mutableSettings.update(change)
        preferences.edit { putString(KEY, json.encodeToString(mutableSettings.value)) }
    }

    /**
     * Changes what new posts of [session]'s account get, on its server.
     *
     * @return whether the server took it.
     */
    suspend fun savePostingDefaults(session: Session, visibility: Visibility, language: String?): Boolean = try {
        session.backend.savePostingDefaults(visibility, language)
        accounts.refresh(session)
        true
    } catch (_: BackendException) {
        false
    }

    private fun read(): Settings = try {
        preferences.getString(KEY, null)?.let { json.decodeFromString<Settings>(it) } ?: Settings()
    } catch (_: SerializationException) {
        Settings()
    } catch (_: IllegalArgumentException) {
        Settings()
    }

    private companion object {
        const val KEY = "settings"

        /** Choices from a later version, or no longer offered, fall back to their defaults. */
        val json = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
        }
    }
}
