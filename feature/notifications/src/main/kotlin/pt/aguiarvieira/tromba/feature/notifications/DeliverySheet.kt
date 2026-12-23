@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import pt.aguiarvieira.tromba.core.ui.rememberFullSheetState

/**
 * @property selected package name of the UnifiedPush app in use.
 * @property connected whether pushes arrive by it.
 * @property withoutPush domains of servers that cannot push at all.
 */
@Immutable
internal data class DeliveryUiState(
    val allowed: Boolean,
    val distributors: List<Distributor>,
    val selected: String?,
    val connected: Boolean = false,
    val withoutPush: List<String> = emptyList()
)

internal class DeliveryViewModel(private val delivery: Delivery) : ViewModel() {
    private val mutableState = MutableStateFlow(read(DeliveryUiState(false, emptyList(), null)))
    val state: StateFlow<DeliveryUiState> = mutableState.asStateFlow()

    init {
        viewModelScope.launch {
            delivery.connected.collect { connected -> mutableState.update { it.copy(connected = connected) } }
        }
        viewModelScope.launch {
            delivery.withoutPush.collect { servers -> mutableState.update { it.copy(withoutPush = servers) } }
        }
    }

    private fun read(before: DeliveryUiState) = before.copy(
        allowed = delivery.allowed,
        distributors = delivery.distributors(),
        selected = delivery.distributor
    )

    /** The reader may have changed settings or installed a push app in the meantime. */
    fun refresh() {
        val before = mutableState.value.allowed
        mutableState.update(::read)
        if (mutableState.value.allowed == before) return
        viewModelScope.launch {
            if (delivery.allowed) delivery.allowed() else delivery.reschedule()
            mutableState.update(::read)
        }
    }

    fun choose(distributor: String?) {
        mutableState.update { it.copy(selected = distributor) }
        viewModelScope.launch {
            delivery.choose(distributor)
            mutableState.update(::read)
        }
    }
}

/** Asks once per visit. After two refusals Android no longer shows the question. */
@Composable
internal fun AskForPermission(viewModel: DeliveryViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refresh()
    }
    LaunchedEffect(Unit) {
        if (!state.allowed && !asked) {
            asked = true
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
internal fun DeliverySheet(onDismiss: () -> Unit, viewModel: DeliveryViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberFullSheetState()) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                stringResource(R.string.delivery_title),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLargeEmphasized
            )
            if (state.allowed) {
                Choices(state, viewModel::choose)
                FilledTonalButton(onClick = context::openNotificationSettings, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.delivery_kinds))
                }
            } else {
                Text(stringResource(R.string.delivery_off))
                Button(onClick = context::openNotificationSettings, shapes = ButtonDefaults.shapes()) {
                    Text(stringResource(R.string.delivery_turn_on))
                }
            }
        }
    }
}

@Composable
private fun Choices(state: DeliveryUiState, onChoose: (String?) -> Unit) {
    Column(Modifier.selectableGroup()) {
        state.distributors.forEach { distributor ->
            Choice(
                if (distributor.google) {
                    stringResource(R.string.delivery_google)
                } else {
                    stringResource(R.string.delivery_push, distributor.label)
                },
                selected = distributor.packageName == state.selected,
                onSelect = { onChoose(distributor.packageName) }
            )
        }
        Choice(
            stringResource(R.string.delivery_checks),
            selected = state.selected == null,
            onSelect = { onChoose(null) }
        )
    }
    val hint = when {
        state.distributors.isEmpty() -> stringResource(R.string.delivery_hint_no_app)

        state.selected != null && state.withoutPush.isNotEmpty() ->
            stringResource(R.string.delivery_hint_server, state.withoutPush.joinToString())

        state.selected != null && !state.connected -> stringResource(R.string.delivery_hint_connecting)

        state.distributors.any { it.google && it.packageName == state.selected } ->
            stringResource(R.string.delivery_hint_google)

        else -> return
    }
    Text(
        hint,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun Choice(label: String, selected: Boolean, onSelect: () -> Unit) {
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

private fun Context.openNotificationSettings() = startActivity(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
)
