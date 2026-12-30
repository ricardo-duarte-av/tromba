package pt.aguiarvieira.tromba.feature.settings

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.core.data.SettingsRepository
import pt.aguiarvieira.tromba.core.model.Settings

internal class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {
    val settings: StateFlow<Settings> = repository.settings

    fun update(change: (Settings) -> Settings) = repository.update(change)
}

val settingsModule = module {
    viewModel { SettingsViewModel(get()) }
}
