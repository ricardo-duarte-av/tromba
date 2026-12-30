package pt.aguiarvieira.tromba.feature.admin

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.model.AccountAction
import pt.aguiarvieira.tromba.core.model.AccountOrigin
import pt.aguiarvieira.tromba.core.model.AccountStatus
import pt.aguiarvieira.tromba.core.model.AccountUndo
import pt.aguiarvieira.tromba.core.model.ManagedAccount
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.PagedList
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

/** An account in a list, ready to show. */
internal data class AccountItem(val account: ManagedAccount, val person: AuthorUi)

/** Which accounts to list. @property query part of a username, or blank for all. */
internal data class AccountFilter(
    val origin: AccountOrigin = AccountOrigin.Local,
    val status: AccountStatus? = null,
    val query: String = ""
)

internal class AccountsViewModel(session: Session) : ViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    private val mutableFilter = MutableStateFlow(AccountFilter())
    val filter: StateFlow<AccountFilter> = mutableFilter.asStateFlow()
    private val mutableList = MutableStateFlow(list(AccountFilter()))

    /** A new list for each filter, so that pages of different filters never mix. */
    val list: StateFlow<PagedList<AccountItem>> = mutableList.asStateFlow()

    fun filter(change: (AccountFilter) -> AccountFilter) {
        val next = change(mutableFilter.value)
        if (next == mutableFilter.value) return
        mutableFilter.value = next
        mutableList.value = list(next)
    }

    private fun list(filter: AccountFilter) = PagedList(viewModelScope) { cursor ->
        val page = administration.accounts(filter.origin, filter.status, filter.query.trim().ifBlank { null }, cursor)
        withContext(Dispatchers.Default) { Page(page.items.map { AccountItem(it, it.author.toUi()) }, page.next) }
    }
}

/** @property message what happened to the latest change, until shown. */
internal data class ManagedAccountState(
    val account: ManagedAccount? = null,
    val person: AuthorUi? = null,
    @param:StringRes val error: Int? = null,
    val working: Boolean = false,
    @param:StringRes val message: Int? = null,
    val deleted: Boolean = false
)

internal class ManagedAccountViewModel(session: Session, private val id: String) : ViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    private val mutableState = MutableStateFlow(ManagedAccountState())
    val state: StateFlow<ManagedAccountState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                show(administration.account(id))
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
    }

    private suspend fun show(account: ManagedAccount) {
        val person = withContext(Dispatchers.Default) { account.author.toUi() }
        mutableState.update { it.copy(account = account, person = person) }
    }

    fun act(action: AccountAction, text: String, notify: Boolean) = work {
        administration.act(id, action, text, report = null, notify = notify)
        mutableState.update { it.copy(message = R.string.admin_action_done) }
        show(administration.account(id))
    }

    fun undo(undo: AccountUndo) = work {
        administration.undo(id, undo)
        if (undo == AccountUndo.Delete || undo == AccountUndo.Reject) {
            // Nothing is left to show.
            mutableState.update { it.copy(deleted = true) }
        } else {
            mutableState.update { it.copy(message = R.string.admin_action_done) }
            show(administration.account(id))
        }
    }

    private fun work(call: suspend () -> Unit) {
        if (mutableState.value.working) return
        mutableState.update { it.copy(working = true, message = null) }
        viewModelScope.launch {
            try {
                call()
            } catch (e: BackendException) {
                mutableState.update { it.copy(message = e.userMessage) }
            } finally {
                mutableState.update { it.copy(working = false) }
            }
        }
    }

    fun onMessageShown() = mutableState.update { it.copy(message = null) }
}
