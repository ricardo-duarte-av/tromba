@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.moderation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Interactions
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.data.TimelineRepository
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.PostId
import pt.aguiarvieira.tromba.core.model.ProfileId
import pt.aguiarvieira.tromba.core.model.Report
import pt.aguiarvieira.tromba.core.model.ServerRule

internal enum class ReportState { Editing, Sending, Sent }

internal class ReportViewModel(private val session: Session, private val interactions: Interactions) : ViewModel() {
    private val mutableRules = MutableStateFlow(emptyList<ServerRule>())
    val rules: StateFlow<List<ServerRule>> = mutableRules.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                mutableRules.value = session.backend.rules()
            } catch (_: BackendException) {
                // A report works without naming a rule.
            }
        }
    }

    private val mutableState = MutableStateFlow(ReportState.Editing)
    val state: StateFlow<ReportState> = mutableState.asStateFlow()

    fun send(report: Report) {
        if (mutableState.value != ReportState.Editing) return
        mutableState.value = ReportState.Sending
        viewModelScope.launch {
            // After a failure the text is still there to try again.
            mutableState.value = if (interactions.report(report)) ReportState.Sent else ReportState.Editing
        }
    }
}

val moderationModule = module {
    viewModel { (session: Session) -> ReportViewModel(session, get<TimelineRepository>().interactions(session)) }
    viewModel { (session: Session) -> FiltersViewModel(session.backend) }
    viewModel { parameters -> parameters.get<FilterRequest>().run { FilterViewModel(session.backend, id) } }
}

@get:StringRes
private val Report.Reason.label
    get() = when (this) {
        Report.Reason.Spam -> R.string.report_spam
        Report.Reason.Illegal -> R.string.report_illegal
        Report.Reason.Rules -> R.string.report_rules
        Report.Reason.Other -> R.string.report_other
    }

/** @param post null to report the person rather than something they wrote. */
@Composable
fun ReportScreen(session: Session, person: ProfileId, handle: String, post: PostId?, onClose: () -> Unit) {
    val viewModel = koinViewModel<ReportViewModel>(key = "${session.account.key}/${person.value}/${post?.value}") {
        parametersOf(session)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) { if (state == ReportState.Sent) onClose() }

    var reason by rememberSaveable { mutableStateOf<Report.Reason?>(null) }
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    var broken by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var forward by rememberSaveable { mutableStateOf(false) }
    val comment = rememberTextFieldState()
    val readerDomain = session.account.handle.substringAfter('@')
    val domain = handle.substringAfter('@')

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.report_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(TrombaIcons.Back), stringResource(R.string.report_back))
                    }
                }
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    stringResource(if (post == null) R.string.report_person else R.string.report_post, handle),
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
                Text(stringResource(R.string.report_explanation, readerDomain))
                Reasons(reason, onSelect = { reason = it })
                if (reason == Report.Reason.Rules && rules.isNotEmpty()) {
                    Column {
                        Text(
                            stringResource(R.string.report_which_rules),
                            style = MaterialTheme.typography.titleMediumEmphasized
                        )
                        rules.forEach { rule ->
                            CheckRow(rule.text, rule.id in broken) { on ->
                                broken = if (on) broken + rule.id else broken - rule.id
                            }
                        }
                    }
                }
                OutlinedTextField(
                    state = comment,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.report_comment)) },
                    inputTransformation = InputTransformation.maxLengthTrim(Report.MAX_COMMENT_LENGTH)
                )
                if (domain != readerDomain) {
                    SwitchRow(stringResource(R.string.report_forward, domain), forward) { forward = it }
                }
                Button(
                    onClick = {
                        reason?.let {
                            viewModel.send(
                                Report(
                                    person,
                                    listOfNotNull(post),
                                    it,
                                    comment.text.toString().trim(),
                                    forward,
                                    rules = if (it == Report.Reason.Rules) broken else emptyList()
                                )
                            )
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                    enabled = reason != null && state == ReportState.Editing
                ) { Text(stringResource(R.string.report_send)) }
            }
        }
    }
}

@Composable
private fun Reasons(selected: Report.Reason?, onSelect: (Report.Reason) -> Unit) {
    Column(Modifier.selectableGroup()) {
        Text(stringResource(R.string.report_reason), style = MaterialTheme.typography.titleMediumEmphasized)
        Report.Reason.entries.forEach { reason ->
            RadioRow(stringResource(reason.label), reason == selected) { onSelect(reason) }
        }
    }
}
