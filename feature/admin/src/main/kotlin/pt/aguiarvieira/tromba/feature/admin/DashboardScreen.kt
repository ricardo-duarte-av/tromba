@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.admin

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import java.text.NumberFormat
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlin.time.toJavaInstant
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.data.Session
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.model.CheckSeverity
import pt.aguiarvieira.tromba.core.model.CheckStatus
import pt.aguiarvieira.tromba.core.model.Cohort
import pt.aguiarvieira.tromba.core.model.Dimension
import pt.aguiarvieira.tromba.core.model.Measure
import pt.aguiarvieira.tromba.core.model.ServerCheck
import pt.aguiarvieira.tromba.core.ui.ErrorPane
import pt.aguiarvieira.tromba.core.ui.LoadingPane
import pt.aguiarvieira.tromba.core.ui.ManagementList
import pt.aguiarvieira.tromba.core.ui.ManagementScaffold
import pt.aguiarvieira.tromba.core.ui.MenuRow
import pt.aguiarvieira.tromba.core.ui.MessagePane
import pt.aguiarvieira.tromba.core.ui.RowPosition
import pt.aguiarvieira.tromba.core.ui.SectionHeader
import pt.aguiarvieira.tromba.core.ui.containerTransform
import pt.aguiarvieira.tromba.core.ui.userMessage

/** @property days the range everything covers. */
internal data class DashboardState(
    val days: Int = PERIODS.first(),
    val measures: List<Measure>? = null,
    val dimensions: List<Dimension> = emptyList(),
    val retention: List<Cohort> = emptyList(),
    @param:StringRes val error: Int? = null,
    val refreshing: Boolean = false
)

internal class DashboardViewModel(session: Session) : ViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    private val mutableState = MutableStateFlow(DashboardState())
    val state: StateFlow<DashboardState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun period(days: Int) {
        if (days == mutableState.value.days) return
        mutableState.update { it.copy(days = days) }
        load()
    }

    fun load() {
        val days = mutableState.value.days
        mutableState.update { it.copy(error = null, refreshing = it.measures != null) }
        viewModelScope.launch {
            try {
                val dimensions = async { administration.dimensions(DIMENSIONS, days, DIMENSION_LIMIT) }
                val retention = async { administration.retention(RETENTION_MONTHS) }
                val measures = administration.measures(MEASURES, days)
                mutableState.update {
                    it.copy(
                        measures = measures,
                        dimensions = dimensions.await(),
                        retention = retention.await(),
                        refreshing = false
                    )
                }
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage, refreshing = false) }
            }
        }
    }

    private companion object {
        val MEASURES = listOf("new_users", "active_users", "interactions", "opened_reports", "resolved_reports")
        val DIMENSIONS = listOf("sources", "languages", "servers", "software_versions", "space_usage")
        const val DIMENSION_LIMIT = 8
        const val RETENTION_MONTHS = 6
    }
}

internal val PERIODS = listOf(7, 30, 90)

/** The server's figures: sign-ups, activity, reports, where people come from, and who stays. */
@Composable
fun DashboardScreen(session: Session, onBack: () -> Unit) {
    val viewModel = koinViewModel<DashboardViewModel>(key = "${session.account.key}/admin/dashboard") {
        parametersOf(session)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ManagementScaffold(
        title = stringResource(R.string.admin_dashboard),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${AdminScreen.Dashboard.name}")
    ) { padding ->
        val measures = state.measures
        val error = state.error
        when {
            measures != null -> PullToRefreshBox(state.refreshing, onRefresh = viewModel::load) {
                ManagementList(padding) {
                    item(key = "period", contentType = "period") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            ConnectedChoice(
                                options = listOf(
                                    R.string.dashboard_week,
                                    R.string.dashboard_month,
                                    R.string.dashboard_quarter
                                ),
                                selected = PERIODS.indexOf(state.days),
                                onSelect = { viewModel.period(PERIODS[it]) }
                            )
                        }
                    }
                    measures.chunked(2).forEachIndexed { row, pair ->
                        item(key = "measures:$row", contentType = "measures") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                pair.forEach { MeasureCard(it, Modifier.weight(1f)) }
                                if (pair.size == 1) Box(Modifier.weight(1f))
                            }
                        }
                    }
                    state.dimensions.filter { it.shares.isNotEmpty() }.forEach { dimension ->
                        item(key = "dimension:${dimension.key}", contentType = "dimension") { DimensionCard(dimension) }
                    }
                    if (state.retention.isNotEmpty()) {
                        item(key = "retention", contentType = "retention") { RetentionCard(state.retention) }
                    }
                }
            }

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
}

@Composable
private fun MeasureCard(measure: Measure, modifier: Modifier = Modifier) {
    val format = remember { NumberFormat.getIntegerInstance() }
    val label = stringResource(measureLabel(measure.key))
    val change = measure.previous?.takeIf { it > 0 }?.let { ((measure.total - it) * PERCENT / it).roundToInt() }
    val described = listOfNotNull(
        label,
        format.format(measure.total),
        change?.let { stringResource(R.string.dashboard_change, it) }
    ).joinToString(", ")
    Surface(
        modifier.clearAndSetSemantics { contentDescription = described },
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(format.format(measure.total), style = MaterialTheme.typography.headlineMediumEmphasized)
                if (change != null) {
                    Text(
                        stringResource(R.string.dashboard_change, change),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (change >= 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
            }
            Sparkline(measure.days, Modifier.fillMaxWidth().height(40.dp))
        }
    }
}

/** The shape of a series, drawn as it comes in. */
@Composable
private fun Sparkline(values: List<Long>, modifier: Modifier = Modifier) {
    val colour = MaterialTheme.colorScheme.primary
    val fill = MaterialTheme.colorScheme.primary.copy(alpha = FILL_ALPHA)
    val drawn by animateFloatAsState(if (values.isEmpty()) 0f else 1f, MaterialTheme.motionScheme.slowSpatialSpec())
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val top = values.max().coerceAtLeast(1)
        val step = size.width / (values.size - 1)
        val points = values.mapIndexed { index, value ->
            Offset(index * step, size.height - size.height * drawn * value / top)
        }
        val line = Path().apply {
            moveTo(points.first().x, points.first().y)
            points.drop(1).forEach { lineTo(it.x, it.y) }
        }
        val area = Path().apply {
            addPath(line)
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(area, fill)
        drawPath(line, colour, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
private fun DimensionCard(dimension: Dimension) {
    val format = remember { NumberFormat.getIntegerInstance() }
    val total = dimension.shares.sumOf { it.value }.coerceAtLeast(1)
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(dimensionLabel(dimension.key)), style = MaterialTheme.typography.titleSmallEmphasized)
            dimension.shares.forEach { share ->
                val fraction = share.value.toFloat() / total
                val shown by animateFloatAsState(fraction, MaterialTheme.motionScheme.slowSpatialSpec())
                Column(Modifier.semantics(mergeDescendants = true) {}) {
                    Row {
                        Text(
                            share.label,
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1
                        )
                        Text(
                            share.shownValue ?: format.format(share.value),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LinearProgressIndicator(
                        progress = { shown },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    )
                }
            }
        }
    }
}

/** For each month of sign-ups, the share of them still active in each month after. */
@Composable
private fun RetentionCard(cohorts: List<Cohort>) {
    val months = remember { DateTimeFormatter.ofPattern("MMM yyyy") }
    val width = cohorts.maxOf { it.rates.size }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.dashboard_retention), style = MaterialTheme.typography.titleSmallEmphasized)
            Text(
                stringResource(R.string.dashboard_retention_detail),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(
                Modifier.horizontalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                cohorts.forEach { cohort ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            months.format(cohort.period.toJavaInstant().atZone(ZoneOffset.UTC)),
                            Modifier.size(width = 80.dp, height = 32.dp).padding(top = 6.dp),
                            style = MaterialTheme.typography.labelMedium
                        )
                        (0 until width).forEach { index ->
                            val rate = cohort.rates.getOrNull(index)
                            val percent = rate?.let { (it * PERCENT).roundToInt() }
                            Surface(
                                Modifier.size(48.dp, 32.dp),
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.primary.copy(
                                    alpha = rate?.coerceIn(MIN_ALPHA, 1f) ?: 0f
                                ),
                                contentColor = if ((rate ?: 0f) > HALF) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        percent?.let { stringResource(R.string.dashboard_percent, it) }.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@StringRes
private fun measureLabel(key: String) = when (key) {
    "new_users" -> R.string.dashboard_new_users
    "active_users" -> R.string.dashboard_active_users
    "interactions" -> R.string.dashboard_interactions
    "opened_reports" -> R.string.dashboard_opened_reports
    "resolved_reports" -> R.string.dashboard_resolved_reports
    else -> R.string.dashboard_other
}

@StringRes
private fun dimensionLabel(key: String) = when (key) {
    "sources" -> R.string.dashboard_sources
    "languages" -> R.string.dashboard_languages
    "servers" -> R.string.dashboard_servers
    "software_versions" -> R.string.dashboard_software
    "space_usage" -> R.string.dashboard_space
    else -> R.string.dashboard_other
}

internal data class HealthState(
    val checks: List<ServerCheck>? = null,
    @param:StringRes val error: Int? = null,
    val refreshing: Boolean = false
)

internal class HealthViewModel(session: Session) : ViewModel() {
    private val administration = requireNotNull(session.backend.administration)
    private val mutableState = MutableStateFlow(HealthState())
    val state: StateFlow<HealthState> = mutableState.asStateFlow()

    init {
        load()
    }

    fun load() {
        mutableState.update { it.copy(error = null, refreshing = it.checks != null) }
        viewModelScope.launch {
            try {
                val checks = administration.serverChecks()
                mutableState.update { it.copy(checks = checks, refreshing = false) }
            } catch (e: BackendException) {
                mutableState.update { it.copy(error = e.userMessage, refreshing = false) }
            }
        }
    }
}

/** What the server finds wrong with itself, most serious first. */
@Composable
fun HealthScreen(session: Session, onOpenWeb: (String) -> Unit, onBack: () -> Unit) {
    val viewModel = koinViewModel<HealthViewModel>(key = "${session.account.key}/admin/health") {
        parametersOf(session)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    ManagementScaffold(
        title = stringResource(R.string.admin_health),
        onBack = onBack,
        modifier = Modifier.containerTransform("admin:${AdminScreen.Health.name}")
    ) { padding ->
        val checks = state.checks
        val error = state.error
        when {
            checks != null -> PullToRefreshBox(state.refreshing, onRefresh = viewModel::load) {
                val shown = checks.filterNot { it.ignored }
                    .sortedWith(compareBy({ it.status.rank }, { it.severity.ordinal }))
                if (shown.isEmpty()) {
                    MessagePane(R.string.health_empty, Modifier.padding(padding))
                } else {
                    ManagementList(padding) {
                        val failing = shown.count { it.status == CheckStatus.Failed }
                        item(key = "summary", contentType = "summary") {
                            SectionHeader(
                                stringResource(if (failing == 0) R.string.health_fine else R.string.health_problems),
                                detail = stringResource(R.string.health_detail)
                            )
                        }
                        shown.forEachIndexed { index, check ->
                            item(key = check.key, contentType = "check") {
                                MenuRow(
                                    check.title,
                                    RowPosition(index, shown.size),
                                    onClick = check.setupUrl?.let { { onOpenWeb(it) } },
                                    icon = check.icon,
                                    detail = listOfNotNull(stringResource(check.statusLabel), check.explanation)
                                        .joinToString("\n"),
                                    web = check.setupUrl != null
                                )
                            }
                        }
                    }
                }
            }

            error != null -> ErrorPane(error, viewModel::load, Modifier.padding(padding))

            else -> LoadingPane(Modifier.padding(padding))
        }
    }
}

private val CheckStatus.rank
    get() = when (this) {
        CheckStatus.Failed -> 0
        CheckStatus.Pending -> 1
        CheckStatus.Unknown -> 2
        CheckStatus.Ok -> 3
    }

private val ServerCheck.icon
    get() = when {
        status == CheckStatus.Ok -> TrombaIcons.CheckCircle
        status == CheckStatus.Failed && severity == CheckSeverity.Critical -> TrombaIcons.Error
        status == CheckStatus.Failed -> TrombaIcons.Warning
        status == CheckStatus.Pending -> TrombaIcons.Schedule
        else -> TrombaIcons.Info
    }

@get:StringRes
private val ServerCheck.statusLabel
    get() = when (status) {
        CheckStatus.Ok -> R.string.health_ok

        CheckStatus.Pending -> R.string.health_pending

        CheckStatus.Unknown -> R.string.health_unknown

        CheckStatus.Failed -> when (severity) {
            CheckSeverity.Critical -> R.string.health_critical
            CheckSeverity.Warning -> R.string.health_warning
            CheckSeverity.Suggestion -> R.string.health_suggestion
        }
    }

private const val PERCENT = 100f
private const val FILL_ALPHA = 0.16f
private const val MIN_ALPHA = 0.08f
private const val HALF = 0.5f
