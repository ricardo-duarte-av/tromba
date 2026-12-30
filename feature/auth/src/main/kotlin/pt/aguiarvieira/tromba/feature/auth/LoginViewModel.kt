package pt.aguiarvieira.tromba.feature.auth

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Account
import pt.aguiarvieira.tromba.core.data.AccountRepository
import pt.aguiarvieira.tromba.core.model.ServerAddress
import pt.aguiarvieira.tromba.core.ui.userMessage

/** @property browserUrl a page to open now. Report back with [LoginViewModel.onBrowserOpened]. */
data class LoginState(val working: Boolean = false, val browserUrl: String? = null, val error: LoginError? = null)

data class LoginError(val message: Int, val argument: String? = null)

/** Where the browser returns to. Differs per build, so that debug and release do not catch each other's sign-ins. */
class LoginRedirect(val uri: String)

/** Lives as long as the activity, because the sign-in leaves the app and comes back through a new intent. */
class LoginViewModel(private val accounts: AccountRepository, private val redirect: LoginRedirect) : ViewModel() {
    private val mutableState = MutableStateFlow(LoginState())
    val state: StateFlow<LoginState> = mutableState.asStateFlow()

    fun begin(input: String) {
        val address = ServerAddress.parse(input)
        if (address == null) {
            mutableState.value = LoginState(error = LoginError(R.string.login_error_address))
            return
        }
        work {
            val url = accounts.beginLogin(address, redirect.uri)
            mutableState.update { it.copy(browserUrl = url) }
        }
    }

    /** Signs [account] in again, so that the app may moderate and administer its server. */
    fun allowAdministration(account: Account) = work {
        val url = accounts.beginAdministration(account, redirect.uri)
        mutableState.update { it.copy(browserUrl = url) }
    }

    fun onBrowserOpened() = mutableState.update { it.copy(browserUrl = null) }

    /** @return whether the link was an answer to a sign-in. */
    fun onLink(uri: String): Boolean {
        if (!uri.startsWith("${redirect.uri}?")) return false
        work { accounts.completeLogin(uri) }
        return true
    }

    private fun work(block: suspend () -> Unit) {
        if (mutableState.value.working) return
        mutableState.value = LoginState(working = true)
        viewModelScope.launch {
            try {
                block()
                mutableState.update { it.copy(working = false) }
            } catch (e: BackendException) {
                mutableState.value = LoginState(error = e.toLoginError())
            }
        }
    }

    private fun BackendException.toLoginError(): LoginError {
        val software = (this as? BackendException.UnsupportedServer)?.software
        return when (this) {
            is BackendException.UnsupportedServer if software != null ->
                LoginError(R.string.login_error_software, software.replaceFirstChar { it.uppercase() })

            is BackendException.UnsupportedServer -> LoginError(R.string.login_error_no_server)

            is BackendException.LoginRejected -> LoginError(R.string.login_error_rejected)

            else -> LoginError(userMessage)
        }
    }
}

/** Needs a [LoginRedirect] from the app. */
val authModule = module {
    viewModel { LoginViewModel(get(), get()) }
}
