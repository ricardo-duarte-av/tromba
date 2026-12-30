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
import pt.aguiarvieira.tromba.core.model.ModerationReport
import pt.aguiarvieira.tromba.core.model.Page
import pt.aguiarvieira.tromba.core.ui.AuthorUi
import pt.aguiarvieira.tromba.core.ui.PagedList
import pt.aguiarvieira.tromba.core.ui.PostUi
import pt.aguiarvieira.tromba.core.ui.toUi
import pt.aguiarvieira.tromba.core.ui.userMessage

internal class ReportsViewModel(session: Session) : ViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    val open = PagedList(viewModelScope) { administration.reports(resolved = false, it).shown() }
    val resolved = PagedList(viewModelScope) { administration.reports(resolved = true, it).shown() }

    fun list(resolved: Boolean) = if (resolved) this.resolved else open
}

/** A report in a list, with the person it is about ready to show. */
internal data class ReportItem(val report: ModerationReport, val target: AuthorUi)

/** Names with emoji are parsed away from the main thread. */
private suspend fun Page<ModerationReport>.shown() = withContext(Dispatchers.Default) {
    Page(items.map { ReportItem(it, it.target.author.toUi()) }, next)
}

/**
 * @property posts the reported posts, ready to show.
 * @property message what happened to the latest change, until shown.
 */
internal data class ReportState(
    val report: ModerationReport? = null,
    val posts: List<PostUi> = emptyList(),
    val target: AuthorUi? = null,
    val reporter: AuthorUi? = null,
    @param:StringRes val error: Int? = null,
    val working: Boolean = false,
    @param:StringRes val message: Int? = null
)

internal class ReportViewModel(session: Session, private val id: String) : ViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    private val mutableState = MutableStateFlow(ReportState())
    val state: StateFlow<ReportState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(error = null) }
        viewModelScope.launch {
            try {
                show(administration.report(id))
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage) }
            }
        }
    }

    private suspend fun show(report: ModerationReport) {
        // HTML and emoji are parsed away from the main thread.
        val (posts, target, reporter) = withContext(Dispatchers.Default) {
            Triple(report.posts.map { it.toUi() }, report.target.author.toUi(), report.reporter.author.toUi())
        }
        mutableState.update { it.copy(report = report, posts = posts, target = target, reporter = reporter) }
    }

    fun assign(toSelf: Boolean) = work { administration.assignReport(id, toSelf) }

    fun resolve(resolved: Boolean) = work {
        administration.resolveReport(id, resolved).also {
            mutableState.update { state ->
                state.copy(message = if (resolved) R.string.report_resolved else R.string.report_reopened)
            }
        }
    }

    /** Acts on the reported account, which also resolves the report. */
    fun act(action: AccountAction, text: String, notify: Boolean) = work {
        val report = requireNotNull(mutableState.value.report)
        administration.act(report.target.id, action, text, report = id, notify = notify)
        mutableState.update { it.copy(message = R.string.admin_action_done) }
        administration.report(id)
    }

    private fun work(call: suspend () -> ModerationReport) {
        if (mutableState.value.working) return
        mutableState.update { it.copy(working = true, message = null) }
        viewModelScope.launch {
            try {
                show(call())
            } catch (e: BackendException) {
                mutableState.update { it.copy(message = e.userMessage) }
            } finally {
                mutableState.update { it.copy(working = false) }
            }
        }
    }

    fun onMessageShown() = mutableState.update { it.copy(message = null) }
}
