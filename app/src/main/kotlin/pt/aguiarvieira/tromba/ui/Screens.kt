@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import pt.aguiarvieira.tromba.R
import pt.aguiarvieira.tromba.navigation.TopLevelDestination

@Composable
internal fun NoPostSelected() {
    CenteredText(stringResource(R.string.post_none_selected))
}

@Composable
internal fun PlaceholderScreen(destination: TopLevelDestination) {
    Scaffold(
        topBar = { LargeFlexibleTopAppBar(title = { Text(stringResource(destination.label)) }) }
    ) { padding ->
        CenteredText(stringResource(R.string.not_built_yet), Modifier.padding(padding))
    }
}

@Composable
private fun CenteredText(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
