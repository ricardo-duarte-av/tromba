@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons

/**
 * @param openBrowser opens the server's sign-in page.
 * @param onBack null when this is the first screen of the app.
 */
@Composable
fun LoginScreen(
    state: LoginState,
    onContinue: (String) -> Unit,
    openBrowser: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    LaunchedEffect(state.browserUrl) { state.browserUrl?.let(openBrowser) }
    val address = rememberTextFieldState()
    val submit = { onContinue(address.text.toString()) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    if (onBack != null) {
                        IconButton(onClick = onBack) {
                            Icon(painterResource(TrombaIcons.Back), stringResource(R.string.login_back))
                        }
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
                Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Text(
                    stringResource(if (onBack == null) R.string.login_title else R.string.login_add_title),
                    style = MaterialTheme.typography.displaySmallEmphasized
                )
                Text(stringResource(R.string.login_explanation), style = MaterialTheme.typography.bodyLarge)
                OutlinedTextField(
                    state = address,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.working,
                    label = { Text(stringResource(R.string.login_field)) },
                    placeholder = { Text(stringResource(R.string.login_placeholder)) },
                    isError = state.error != null,
                    supportingText = state.error?.let { error -> { Text(error.text()) } },
                    lineLimits = TextFieldLineLimits.SingleLine,
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go
                    ),
                    onKeyboardAction = { submit() }
                )
                val height = ButtonDefaults.MediumContainerHeight
                if (state.working) {
                    LoadingIndicator(Modifier.align(Alignment.CenterHorizontally).heightIn(min = height))
                } else {
                    Button(
                        onClick = submit,
                        shapes = ButtonDefaults.shapesFor(height),
                        modifier = Modifier.fillMaxWidth().heightIn(min = height)
                    ) {
                        Text(stringResource(R.string.login_continue), style = ButtonDefaults.textStyleFor(height))
                    }
                }
            }
        }
    }
}

@Composable
private fun LoginError.text() = if (argument == null) stringResource(message) else stringResource(message, argument)
