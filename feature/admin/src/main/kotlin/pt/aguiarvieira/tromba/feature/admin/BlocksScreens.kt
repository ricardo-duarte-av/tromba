@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.admin

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.DomainBlock
import pt.aguiarvieira.tromba.core.model.DomainSeverity
import pt.aguiarvieira.tromba.core.model.IpBlock
import pt.aguiarvieira.tromba.core.model.IpSeverity
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.PagedPane
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SwitchRow
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.relative

/** Servers this one limits or cuts off, and those it federates with in limited federation mode. */
@Composable
fun FederationScreen(session: Session, onBack: () -> Unit) {
    val viewModel = koinViewModel<FederationViewModel>(key = "${session.account.key}/admin/federation") {
        parametersOf(session)
    }
    val working by viewModel.working.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    ShowMessage(message, snackbars, viewModel::onMessageShown)
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<DomainBlock?>(null) }
    var allowing by rememberSaveable { mutableStateOf(false) }
    ManagementScaffold(
        title = stringResource(R.string.admin_federation),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${AdminScreen.Federation.name}"),
        snackbars = snackbars,
        floatingActionButton = {
            AddButton(if (pager.currentPage == 0) R.string.federation_block else R.string.federation_allow) {
                if (pager.currentPage == 0) editing = DomainBlock("") else allowing = true
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            PrimaryTabRow(selectedTabIndex = pager.currentPage) {
                listOf(R.string.federation_blocked, R.string.federation_allowed).forEachIndexed { index, title ->
                    Tab(
                        selected = pager.currentPage == index,
                        onClick = { scope.launch { pager.animateScrollToPage(index) } },
                        text = { Text(stringResource(title)) }
                    )
                }
            }
            val bottom = PaddingValues(bottom = padding.calculateBottomPadding() + FAB_SPACE)
            HorizontalPager(pager, Modifier.weight(1f)) { page ->
                if (page == 0) {
                    PagedPane(viewModel.blocks, bottom, R.string.federation_blocked_empty) { blocks ->
                        itemsIndexed(blocks, key = { _, it -> "block:${it.id}" }, contentType = { _, _ -> "block" }) {
                                index,
                                block
                            ->
                            MenuRow(
                                block.domain,
                                RowPosition(index, blocks.size),
                                onClick = { editing = block },
                                modifier = Modifier.animateItem(),
                                icon = block.severity.icon,
                                detail = block.summary()
                            )
                        }
                    }
                } else {
                    PagedPane(viewModel.allows, bottom, R.string.federation_allowed_empty) { allows ->
                        itemsIndexed(allows, key = { _, it -> "allow:${it.id}" }, contentType = { _, _ -> "allow" }) {
                                index,
                                allow
                            ->
                            MenuRow(
                                allow.domain,
                                RowPosition(index, allows.size),
                                onClick = null,
                                modifier = Modifier.animateItem(),
                                icon = TrombaIcons.CheckCircle,
                                detail = stringResource(R.string.admin_added, allow.createdAt.relative()),
                                trailing = { DeleteButton(allow.domain) { viewModel.delete(allow) } }
                            )
                        }
                    }
                }
            }
        }
    }
    editing?.let { block ->
        DomainBlockDialog(
            block,
            working,
            onSave = { viewModel.save(it) { editing = null } },
            onDelete = {
                viewModel.delete(block)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
    if (allowing) {
        DomainDialog(
            R.string.federation_allow,
            R.string.federation_domain,
            working,
            onConfirm = { domain -> viewModel.allow(domain) { allowing = false } },
            onDismiss = { allowing = false }
        )
    }
}

@Composable
private fun DomainBlock.summary(): String = listOfNotNull(
    stringResource(severity.label),
    stringResource(R.string.federation_reject_media).takeIf { rejectMedia },
    stringResource(R.string.federation_reject_reports).takeIf { rejectReports },
    privateComment.takeIf { it.isNotBlank() }
).joinToString(" · ")

private val DomainSeverity.icon
    get() = if (this == DomainSeverity.Suspend) TrombaIcons.Block else TrombaIcons.Mute

@get:StringRes
private val DomainSeverity.label
    get() = when (this) {
        DomainSeverity.None -> R.string.federation_severity_none
        DomainSeverity.Silence -> R.string.federation_severity_silence
        DomainSeverity.Suspend -> R.string.federation_severity_suspend
    }

/** Adds a block, or changes one, whose domain then stays as it is. */
@Composable
private fun DomainBlockDialog(
    block: DomainBlock,
    working: Boolean,
    onSave: (DomainBlock) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val domain = rememberTextFieldState(block.domain)
    val privateComment = rememberTextFieldState(block.privateComment)
    val publicComment = rememberTextFieldState(block.publicComment)
    var severity by rememberSaveable { mutableStateOf(block.severity) }
    var rejectMedia by rememberSaveable { mutableStateOf(block.rejectMedia) }
    var rejectReports by rememberSaveable { mutableStateOf(block.rejectReports) }
    var obfuscate by rememberSaveable { mutableStateOf(block.obfuscate) }
    val adding = block.id == null
    var deleting by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (adding) {
                    stringResource(R.string.federation_block)
                } else {
                    stringResource(R.string.federation_edit, block.domain)
                }
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (adding) DomainField(domain, R.string.federation_domain)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    DomainSeverity.entries.forEachIndexed { index, choice ->
                        SegmentedButton(
                            selected = severity == choice,
                            onClick = { severity = choice },
                            shape = SegmentedButtonDefaults.itemShape(index, DomainSeverity.entries.size),
                            label = { Text(stringResource(choice.label), maxLines = 1) }
                        )
                    }
                }
                Text(
                    stringResource(severity.explanation),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DialogSwitch(R.string.federation_reject_media, rejectMedia) { rejectMedia = it }
                DialogSwitch(R.string.federation_reject_reports, rejectReports) { rejectReports = it }
                DialogSwitch(R.string.federation_obfuscate, obfuscate) { obfuscate = it }
                CommentField(privateComment, R.string.federation_private_comment)
                CommentField(publicComment, R.string.federation_public_comment)
                if (!adding) {
                    TextButton(onClick = { deleting = true }) {
                        Text(stringResource(R.string.federation_unblock), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(
                        block.copy(
                            domain = domain.text.toString().trim(),
                            severity = severity,
                            rejectMedia = rejectMedia,
                            rejectReports = rejectReports,
                            obfuscate = obfuscate,
                            privateComment = privateComment.text.toString().trim(),
                            publicComment = publicComment.text.toString().trim()
                        )
                    )
                },
                enabled = !working && domain.text.isNotBlank()
            ) { Text(stringResource(R.string.admin_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.admin_cancel)) } }
    )
    if (deleting) {
        ConfirmDialog(
            title = stringResource(R.string.federation_unblock_title, block.domain),
            text = stringResource(R.string.federation_unblock_text),
            confirm = stringResource(R.string.federation_unblock),
            onConfirm = {
                deleting = false
                onDelete()
            },
            onDismiss = { deleting = false }
        )
    }
}

@get:StringRes
private val DomainSeverity.explanation
    get() = when (this) {
        DomainSeverity.None -> R.string.federation_severity_none_detail
        DomainSeverity.Silence -> R.string.federation_severity_silence_detail
        DomainSeverity.Suspend -> R.string.federation_severity_suspend_detail
    }

/** Email providers whose addresses may not sign up, or only with approval. */
@Composable
fun EmailDomainsScreen(session: Session, onBack: () -> Unit) {
    val viewModel = koinViewModel<EmailDomainsViewModel>(key = "${session.account.key}/admin/email-domains") {
        parametersOf(session)
    }
    val working by viewModel.working.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    ShowMessage(message, snackbars, viewModel::onMessageShown)
    var adding by rememberSaveable { mutableStateOf(false) }
    ManagementScaffold(
        title = stringResource(R.string.admin_email_domains),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${AdminScreen.EmailDomains.name}"),
        snackbars = snackbars,
        floatingActionButton = { AddButton(R.string.email_domains_add) { adding = true } }
    ) { padding ->
        PagedPane(
            viewModel.blocks,
            PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + FAB_SPACE),
            R.string.email_domains_empty
        ) { blocks ->
            itemsIndexed(blocks, key = { _, block -> block.id }, contentType = { _, _ -> "block" }) { index, block ->
                MenuRow(
                    block.domain,
                    RowPosition(index, blocks.size),
                    onClick = null,
                    modifier = Modifier.animateItem(),
                    icon = TrombaIcons.EmailBlock,
                    detail = listOfNotNull(
                        stringResource(R.string.email_domains_approval).takeIf { block.allowWithApproval },
                        stringResource(R.string.admin_added, block.createdAt.relative())
                    ).joinToString(" · "),
                    trailing = { DeleteButton(block.domain) { viewModel.delete(block) } }
                )
            }
        }
    }
    if (adding) {
        var approval by rememberSaveable { mutableStateOf(false) }
        DomainDialog(
            R.string.email_domains_add,
            R.string.email_domains_domain,
            working,
            onConfirm = { domain -> viewModel.block(domain, approval) { adding = false } },
            onDismiss = { adding = false }
        ) {
            DialogSwitch(R.string.email_domains_approval, approval) { approval = it }
        }
    }
}

/** Addresses and ranges that may not sign up, or reach the server at all. */
@Composable
fun IpRulesScreen(session: Session, onBack: () -> Unit) {
    val viewModel = koinViewModel<IpRulesViewModel>(key = "${session.account.key}/admin/ip-rules") {
        parametersOf(session)
    }
    val working by viewModel.working.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    ShowMessage(message, snackbars, viewModel::onMessageShown)
    var editing by remember { mutableStateOf<IpBlock?>(null) }
    ManagementScaffold(
        title = stringResource(R.string.admin_ip_rules),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${AdminScreen.IpRules.name}"),
        snackbars = snackbars,
        floatingActionButton = { AddButton(R.string.ip_rules_add) { editing = IpBlock("") } }
    ) { padding ->
        PagedPane(
            viewModel.rules,
            PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + FAB_SPACE),
            R.string.ip_rules_empty
        ) { rules ->
            itemsIndexed(rules, key = { _, it -> "rule:${it.id}" }, contentType = { _, _ -> "rule" }) { index, rule ->
                val expires = rule.expiresAt?.let { stringResource(R.string.ip_rules_expires, it.relative()) }
                MenuRow(
                    rule.ip,
                    RowPosition(index, rules.size),
                    onClick = { editing = rule },
                    modifier = Modifier.animateItem(),
                    icon = TrombaIcons.IpRules,
                    detail = listOfNotNull(
                        stringResource(rule.severity.label),
                        rule.comment.takeIf { it.isNotBlank() },
                        expires
                    ).joinToString(" · ")
                )
            }
        }
    }
    editing?.let { rule ->
        IpRuleDialog(
            rule,
            working,
            onSave = { viewModel.save(it) { editing = null } },
            onDelete = {
                viewModel.delete(rule)
                editing = null
            },
            onDismiss = { editing = null }
        )
    }
}

@get:StringRes
private val IpSeverity.label
    get() = when (this) {
        IpSeverity.SignUpRequiresApproval -> R.string.ip_rules_approval
        IpSeverity.SignUpBlock -> R.string.ip_rules_block_sign_up
        IpSeverity.NoAccess -> R.string.ip_rules_no_access
    }

/** How long a new rule lasts. Null for always. */
private val EXPIRIES: List<Pair<Duration?, Int>> = listOf(
    null to R.string.ip_rules_forever,
    1.days to R.string.ip_rules_day,
    14.days to R.string.ip_rules_two_weeks,
    30.days to R.string.ip_rules_month,
    182.days to R.string.ip_rules_six_months,
    365.days to R.string.ip_rules_year
)

@Composable
private fun IpRuleDialog(
    rule: IpBlock,
    working: Boolean,
    onSave: (IpBlock) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val ip = rememberTextFieldState(rule.ip)
    val comment = rememberTextFieldState(rule.comment)
    var severity by rememberSaveable { mutableStateOf(rule.severity) }
    // Existing rules keep when they end unless another time is chosen.
    var expiry by rememberSaveable { mutableStateOf(if (rule.id == null) 0 else -1) }
    val adding = rule.id == null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (adding) R.string.ip_rules_add else R.string.ip_rules_edit)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DomainField(ip, R.string.ip_rules_ip, enabled = adding)
                Column(Modifier.selectableGroup()) {
                    IpSeverity.entries.forEach { choice ->
                        RadioLine(stringResource(choice.label), severity == choice) { severity = choice }
                    }
                }
                Text(stringResource(R.string.ip_rules_duration), style = MaterialTheme.typography.titleSmall)
                Column(Modifier.selectableGroup()) {
                    if (!adding) {
                        val current = rule.expiresAt?.let { stringResource(R.string.ip_rules_expires, it.relative()) }
                            ?: stringResource(R.string.ip_rules_forever)
                        RadioLine(current, expiry == -1) { expiry = -1 }
                    }
                    EXPIRIES.forEachIndexed { index, (_, label) ->
                        RadioLine(stringResource(label), expiry == index) { expiry = index }
                    }
                }
                CommentField(comment, R.string.ip_rules_comment)
                if (!adding) {
                    TextButton(onClick = onDelete) {
                        Text(stringResource(R.string.ip_rules_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val expiresAt = when (expiry) {
                        -1 -> rule.expiresAt
                        else -> EXPIRIES[expiry].first?.let { Clock.System.now() + it }
                    }
                    onSave(
                        rule.copy(
                            ip = ip.text.toString().trim(),
                            severity = severity,
                            comment = comment.text.toString().trim(),
                            expiresAt = expiresAt
                        )
                    )
                },
                enabled = !working && ip.text.isNotBlank()
            ) { Text(stringResource(R.string.admin_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.admin_cancel)) } }
    )
}

/** Asks for a domain, and whatever else [extra] adds. */
@Composable
private fun DomainDialog(
    @StringRes title: Int,
    @StringRes label: Int,
    working: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    extra: @Composable () -> Unit = {}
) {
    val domain = rememberTextFieldState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DomainField(domain, label)
                extra()
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(domain.text.toString()) },
                enabled = !working && domain.text.isNotBlank()
            ) { Text(stringResource(R.string.admin_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.admin_cancel)) } }
    )
}

@Composable
private fun DomainField(state: TextFieldState, @StringRes label: Int, enabled: Boolean = true) {
    OutlinedTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        enabled = enabled,
        label = { Text(stringResource(label)) },
        lineLimits = TextFieldLineLimits.SingleLine
    )
}

@Composable
private fun CommentField(state: TextFieldState, @StringRes label: Int) {
    OutlinedTextField(
        state = state,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4)
    )
}

@Composable
private fun DialogSwitch(@StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(stringResource(label), Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

@Composable
private fun RadioLine(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected, onClick = null)
        Text(label)
    }
}

@Composable
internal fun AddButton(@StringRes label: Int, onClick: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onClick,
        icon = { Icon(painterResource(TrombaIcons.Add), contentDescription = null) },
        text = { Text(stringResource(label)) }
    )
}

@Composable
private fun DeleteButton(name: String, onDelete: () -> Unit) {
    IconButton(onClick = onDelete) {
        Icon(painterResource(TrombaIcons.Delete), stringResource(R.string.admin_delete, name))
    }
}

/** The hashtags people use, and whether they may be used, trend and be suggested. */
@Composable
fun HashtagsScreen(session: Session, onBack: () -> Unit) {
    val viewModel = koinViewModel<HashtagsViewModel>(key = "${session.account.key}/admin/hashtags") {
        parametersOf(session)
    }
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbars = remember { SnackbarHostState() }
    ShowMessage(message, snackbars, viewModel::onMessageShown)
    ManagementScaffold(
        title = stringResource(R.string.admin_hashtags),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${AdminScreen.Hashtags.name}"),
        snackbars = snackbars
    ) { padding ->
        PagedPane(viewModel.hashtags, padding, R.string.hashtags_empty) { hashtags ->
            hashtags.forEach { hashtag ->
                item(key = "tag:${hashtag.id}", contentType = "tag") {
                    Column(
                        Modifier.animateItem().padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
                    ) {
                        MenuRow(
                            "#${hashtag.name}",
                            RowPosition(0, 4),
                            onClick = null,
                            icon = TrombaIcons.Tag,
                            detail = stringResource(R.string.hashtags_uses, hashtag.uses, hashtag.people)
                        )
                        SwitchRow(
                            stringResource(R.string.hashtags_usable),
                            RowPosition(1, 4),
                            hashtag.usable,
                            onCheckedChange = { on -> viewModel.change(hashtag) { it.copy(usable = on) } }
                        )
                        SwitchRow(
                            stringResource(R.string.hashtags_trendable),
                            RowPosition(2, 4),
                            hashtag.trendable,
                            onCheckedChange = { on -> viewModel.change(hashtag) { it.copy(trendable = on) } }
                        )
                        SwitchRow(
                            stringResource(R.string.hashtags_listable),
                            RowPosition(3, 4),
                            hashtag.listable,
                            onCheckedChange = { on -> viewModel.change(hashtag) { it.copy(listable = on) } }
                        )
                    }
                }
            }
        }
    }
}

/** Room under the last row for the floating button. */
private val FAB_SPACE = 88.dp
