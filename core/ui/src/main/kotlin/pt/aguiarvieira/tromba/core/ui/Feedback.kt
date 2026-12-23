@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.core.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.backend.api.BackendException
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons

/** What to tell people about a failure. */
@get:StringRes
val BackendException.userMessage: Int
    get() = when (this) {
        is BackendException.Offline -> R.string.error_offline
        is BackendException.SignedOut -> R.string.error_signed_out
        is BackendException.NotFound -> R.string.error_not_found
        is BackendException.Rejected -> R.string.error_rejected
        is BackendException.RateLimited -> R.string.error_rate_limited
        else -> R.string.error_unexpected
    }

@Composable
fun LoadingPane(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
}

@Composable
fun ErrorPane(@StringRes message: Int, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    MessagePane(message, modifier) {
        Button(onClick = onRetry, shapes = ButtonDefaults.shapes()) { Text(stringResource(R.string.retry)) }
    }
}

/** Scrollable, so that pull to refresh works on it and large text fits. */
@Composable
fun MessagePane(@StringRes message: Int, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painterResource(if (message == R.string.error_offline) TrombaIcons.Offline else TrombaIcons.Reply),
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Text(
            text = stringResource(message),
            style = MaterialTheme.typography.titleMediumEmphasized,
            textAlign = TextAlign.Center
        )
        action()
    }
}
