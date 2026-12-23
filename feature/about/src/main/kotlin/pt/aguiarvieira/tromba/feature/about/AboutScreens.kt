@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.about

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons

private class AboutLink(val label: Int, val url: String, val detail: Int? = null)

private val links = listOf(
    AboutLink(R.string.about_privacy, Links.PRIVACY),
    AboutLink(R.string.about_terms, Links.TERMS),
    AboutLink(R.string.about_child_safety, Links.CHILD_SAFETY),
    AboutLink(R.string.about_source, Links.SOURCE, R.string.about_source_detail),
    AboutLink(R.string.about_problem, Links.PROBLEM)
)

@Composable
fun AboutScreen(onBack: () -> Unit) {
    val container = MaterialTheme.colorScheme.surfaceContainer
    val context = LocalContext.current
    val version = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }
    val uriHandler = LocalUriHandler.current
    Scaffold(
        containerColor = container,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(TrombaIcons.Back), stringResource(R.string.about_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = container,
                    scrolledContainerColor = container
                )
            )
        }
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                Text(stringResource(R.string.about_version, version), Modifier.padding(bottom = 16.dp))
                links.forEachIndexed { index, link ->
                    SegmentedListItem(
                        onClick = { uriHandler.openUri(link.url) },
                        shapes = ListItemDefaults.segmentedShapes(index, links.size),
                        supportingContent = link.detail?.let { { Text(stringResource(it)) } },
                        trailingContent = {
                            Icon(painterResource(TrombaIcons.OpenInBrowser), contentDescription = null)
                        }
                    ) {
                        Text(stringResource(link.label))
                    }
                }
            }
        }
    }
}

/** Stands in front of the composer until the reader agrees. */
@Composable
fun TermsScreen(onAccept: () -> Unit, onDecline: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    Scaffold { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(stringResource(R.string.terms_title), style = MaterialTheme.typography.displaySmallEmphasized)
                Text(stringResource(R.string.terms_intro), style = MaterialTheme.typography.bodyLarge)
                listOf(
                    R.string.terms_rule_harm,
                    R.string.terms_rule_children,
                    R.string.terms_rule_sexual,
                    R.string.terms_rule_illegal
                ).forEach { rule ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(
                            painterResource(TrombaIcons.Check),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(stringResource(rule), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Text(stringResource(R.string.terms_moderation), style = MaterialTheme.typography.bodyLarge)
                TextButton(onClick = { uriHandler.openUri(Links.TERMS) }) { Text(stringResource(R.string.terms_read)) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onAccept, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.terms_accept))
                    }
                    OutlinedButton(onClick = onDecline, shapes = ButtonDefaults.shapes()) {
                        Text(stringResource(R.string.terms_decline))
                    }
                }
            }
        }
    }
}
