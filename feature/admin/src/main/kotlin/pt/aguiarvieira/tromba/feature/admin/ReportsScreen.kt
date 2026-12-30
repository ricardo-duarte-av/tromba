@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.admin

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.ModerationReport
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.ManagementList
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.PagedPane
import pt.aguiarvieira.tromba.core.ui.PersonItem
import pt.aguiarvieira.tromba.core.ui.PostActions
import pt.aguiarvieira.tromba.core.ui.PostCard
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SectionHeader
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.relative

/** Reports to the server's moderators, those still open or those dealt with. */
@Composable
fun ReportsScreen(session: Session, onOpen: (String) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<ReportsViewModel>(key = "${session.account.key}/admin/reports") {
        parametersOf(session)
    }
    var resolved by rememberSaveable { mutableStateOf(false) }
    ManagementScaffold(
        title = stringResource(R.string.admin_reports),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${AdminScreen.Reports.name}")
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            ConnectedChoice(
                options = listOf(R.string.report_open, R.string.report_closed),
                selected = if (resolved) 1 else 0,
                onSelect = { resolved = it == 1 },
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(horizontal = 16.dp, vertical = 8.dp)
            )
            AnimatedContent(resolved, Modifier.weight(1f), label = "reports") { shown ->
                PagedPane(
                    viewModel.list(shown),
                    PaddingValues(bottom = padding.calculateBottomPadding()),
                    if (shown) R.string.report_closed_empty else R.string.report_open_empty,
                    refreshOnShow = true
                ) { reports ->
                    itemsIndexed(reports, key = { _, item -> item.report.id }, contentType = { _, _ -> "report" }) {
                            index,
                            item
                        ->
                        ReportRow(item, RowPosition(index, reports.size), onClick = { onOpen(item.report.id) })
                    }
                }
            }
        }
    }
}

/** A few options of which one is chosen, as connected toggle buttons. */
@Composable
internal fun ConnectedChoice(
    options: List<Int>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        options.forEachIndexed { index, option ->
            ToggleButton(
                checked = index == selected,
                onCheckedChange = { onSelect(index) },
                modifier = Modifier.weight(1f, fill = false).semantics { role = Role.RadioButton },
                shapes = when (index) {
                    0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                    options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                    else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                }
            ) {
                Text(stringResource(option), maxLines = 1)
            }
        }
    }
}

@Composable
private fun ReportRow(item: ReportItem, position: RowPosition, onClick: () -> Unit) {
    val report = item.report
    val reason = stringResource(report.reason.label)
    val detail = listOfNotNull(
        reason,
        report.comment.takeIf { it.isNotBlank() }?.let { "“${it.take(PREVIEW_LENGTH)}”" },
        stringResource(R.string.report_by, report.reporter.author.handle, report.createdAt.relative()),
        report.assignedTo?.let { stringResource(R.string.report_assigned_to, it.author.handle) }
    ).joinToString("\n")
    PersonItem(
        item.target,
        position,
        onClick = onClick,
        modifier = Modifier.containerTransform("report:${report.id}"),
        detail = detail,
        trailing = { Icon(painterResource(TrombaIcons.Next), contentDescription = null) }
    )
}

/** One report: who and what it is about, what the reporter said, and what moderators did or can do. */
@Composable
fun ReportScreen(
    session: Session,
    id: String,
    actions: PostActions,
    onOpenAccount: (String) -> Unit,
    onBack: () -> Unit
) {
    val viewModel = koinViewModel<ReportViewModel>(key = "${session.account.key}/admin/report/$id") {
        parametersOf(session, id)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    ShowMessage(state.message, snackbars, viewModel::onMessageShown)
    var acting by rememberSaveable { mutableStateOf(false) }
    val report = state.report
    ManagementScaffold(
        title = stringResource(R.string.report_title, id),
        subtitle = report?.let {
            stringResource(if (it.resolved) R.string.report_closed_one else R.string.report_open_one)
        },
        onBack = onBack,
        modifier = Modifier.containerTransform("report:$id"),
        snackbars = snackbars
    ) { padding ->
        val error = state.error
        when {
            report != null -> Box(Modifier.fillMaxSize()) {
                ReportDetails(report, state, actions, onOpenAccount, padding)
                ReportToolbar(
                    report,
                    selfId = session.account.profileId.value,
                    working = state.working,
                    onAssign = viewModel::assign,
                    onResolve = viewModel::resolve,
                    onAct = { acting = true },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = padding.calculateBottomPadding())
                        .offset(y = -FloatingToolbarDefaults.ScreenOffset)
                )
            }

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
    if (acting && report != null) {
        ActionDialog(
            report.target.author.handle,
            report = true,
            onAct = { action, text, notify ->
                acting = false
                viewModel.act(action, text, notify)
            },
            onDismiss = { acting = false }
        )
    }
}

@Composable
private fun ReportDetails(
    report: ModerationReport,
    state: ReportState,
    actions: PostActions,
    onOpenAccount: (String) -> Unit,
    padding: PaddingValues
) {
    val target = state.target ?: return
    val reporter = state.reporter ?: return
    ManagementList(padding, bottomSpace = true) {
        item(key = "people-title", contentType = "header") { SectionHeader(stringResource(R.string.report_people)) }
        item(key = "target", contentType = "person") {
            PersonItem(
                target,
                RowPosition(0, 2),
                onClick = { onOpenAccount(report.target.id) },
                detail = report.target.statusText(),
                trailing = { Icon(painterResource(TrombaIcons.Next), contentDescription = null) }
            )
        }
        item(key = "reporter", contentType = "person") {
            PersonItem(
                reporter,
                RowPosition(1, 2),
                onClick = { onOpenAccount(report.reporter.id) },
                detail = stringResource(R.string.report_reporter, report.createdAt.relative()),
                trailing = { Icon(painterResource(TrombaIcons.Next), contentDescription = null) }
            )
        }
        item(key = "reason-title", contentType = "header") {
            SectionHeader(stringResource(R.string.report_reason))
        }
        val facts = buildList<Triple<Int, Int?, Int>> {
            add(Triple(R.string.report_category, report.reason.label, TrombaIcons.Report))
            if (report.forwarded) add(Triple(R.string.report_forwarded, null, TrombaIcons.Federation))
        }
        item(key = "reason", contentType = "fact") {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                val rows = facts.size + report.rules.size + if (report.comment.isNotBlank()) 1 else 0
                var index = 0
                facts.forEach { (title, value, icon) ->
                    MenuRow(
                        stringResource(title),
                        RowPosition(index++, rows),
                        onClick = null,
                        icon = icon,
                        detail = value?.let { stringResource(it) }
                    )
                }
                report.rules.forEach { rule ->
                    MenuRow(
                        rule.text,
                        RowPosition(index++, rows),
                        onClick = null,
                        icon = TrombaIcons.Gavel,
                        detail = stringResource(R.string.report_rule)
                    )
                }
                if (report.comment.isNotBlank()) {
                    MenuRow(
                        stringResource(R.string.report_comment),
                        RowPosition(index, rows),
                        onClick = null,
                        icon = TrombaIcons.Feedback,
                        detail = report.comment
                    )
                }
            }
        }
        item(key = "moderation-title", contentType = "header") {
            SectionHeader(stringResource(R.string.report_moderation))
        }
        item(key = "moderation", contentType = "fact") {
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                MenuRow(
                    stringResource(R.string.report_assignment),
                    RowPosition(0, 2),
                    onClick = null,
                    icon = TrombaIcons.Assign,
                    detail = report.assignedTo?.let { "@${it.author.handle}" }
                        ?: stringResource(R.string.report_unassigned)
                )
                MenuRow(
                    stringResource(R.string.report_state),
                    RowPosition(1, 2),
                    onClick = null,
                    icon = if (report.resolved) TrombaIcons.CheckCircle else TrombaIcons.Schedule,
                    detail = if (report.resolved) {
                        report.resolvedBy?.let { stringResource(R.string.report_resolved_by, it.author.handle) }
                            ?: stringResource(R.string.report_closed_one)
                    } else {
                        stringResource(R.string.report_open_one)
                    }
                )
            }
        }
        if (state.posts.isNotEmpty()) {
            item(key = "posts-title", contentType = "header") {
                SectionHeader(stringResource(R.string.report_posts))
            }
            itemsIndexed(state.posts, key = { _, post -> "post:${post.id.value}" }, contentType = { _, _ -> "post" }) {
                    index,
                    post
                ->
                PostCard(post, "report:${post.id.value}", index, state.posts.size, actions)
            }
        }
    }
}

/** What moderators do to a report, floating above it. */
@Composable
private fun ReportToolbar(
    report: ModerationReport,
    selfId: String,
    working: Boolean,
    onAssign: (Boolean) -> Unit,
    onResolve: (Boolean) -> Unit,
    onAct: () -> Unit,
    modifier: Modifier = Modifier
) {
    val assignedToSelf = report.assignedTo?.author?.id?.value == selfId
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier,
        colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
        floatingActionButton = {
            val label = stringResource(R.string.report_act)
            Tooltip(label) {
                FloatingToolbarDefaults.VibrantFloatingActionButton(onClick = onAct) {
                    Icon(painterResource(TrombaIcons.Gavel), label)
                }
            }
        }
    ) {
        val assign = stringResource(if (assignedToSelf) R.string.report_unassign else R.string.report_assign)
        Tooltip(assign) {
            IconButton(onClick = { onAssign(!assignedToSelf) }, enabled = !working) {
                Icon(painterResource(if (assignedToSelf) TrombaIcons.PersonRemove else TrombaIcons.Assign), assign)
            }
        }
        val resolve = stringResource(if (report.resolved) R.string.report_reopen else R.string.report_resolve)
        Tooltip(resolve) {
            IconButton(onClick = { onResolve(!report.resolved) }, enabled = !working) {
                Icon(painterResource(if (report.resolved) TrombaIcons.Undo else TrombaIcons.Resolve), resolve)
            }
        }
    }
}

@Composable
internal fun Tooltip(label: String, content: @Composable () -> Unit) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
        content = content
    )
}

private const val PREVIEW_LENGTH = 140
