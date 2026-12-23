@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.feature.about

import androidx.annotation.RawRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mikepenz.aboutlibraries.Libs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons

/** A library, ready to show. [licences] holds each licence's paragraphs. */
private class LibraryUi(
    val id: String,
    val name: String,
    val detail: String,
    val website: String?,
    val licences: List<Licence>
)

private class Licence(val name: String, val paragraphs: List<String>)

private fun readLibraries(json: String): List<LibraryUi> = Libs.Builder().withJson(json).build().libraries
    .map { library ->
        val licences = library.licenses.map { licence ->
            val text = licence.licenseContent?.takeIf { it.isNotBlank() } ?: licence.url.orEmpty()
            Licence(licence.name, text.split(Regex("\\n\\s*\\n")).map { it.trim('\n') }.filter { it.isNotBlank() })
        }
        LibraryUi(
            id = library.uniqueId,
            name = library.name,
            detail = (listOfNotNull(library.artifactVersion?.ifBlank { null }) + licences.map { it.name })
                .joinToString(" · "),
            website = library.website?.ifBlank { null },
            licences = licences
        )
    }
    .distinctBy { it.id }
    .sortedBy { it.name.lowercase() }

/** @param libraries the list that the build writes of everything inside the app. */
@Composable
fun LicencesScreen(@RawRes libraries: Int, onBack: () -> Unit) {
    val container = MaterialTheme.colorScheme.surfaceContainer
    val context = LocalContext.current
    val rows by produceState(emptyList<LibraryUi>(), libraries) {
        value = withContext(Dispatchers.Default) {
            readLibraries(context.resources.openRawResource(libraries).bufferedReader().use { it.readText() })
        }
    }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(
        containerColor = container,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.about_licences)) },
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
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                Modifier.widthIn(max = 640.dp).fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)
            ) {
                itemsIndexed(rows, key = { _, it -> it.id }, contentType = { _, _ -> "library" }) { index, library ->
                    SegmentedListItem(
                        onClick = { open = library.id },
                        shapes = ListItemDefaults.segmentedShapes(index, rows.size),
                        supportingContent = { Text(library.detail) }
                    ) {
                        Text(library.name)
                    }
                }
            }
        }
    }
    rows.find { it.id == open }?.let { library -> LicenceSheet(library, onDismiss = { open = null }) }
}

@Composable
private fun LicenceSheet(library: LibraryUi, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text(
                    library.name,
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmallEmphasized
                )
            }
            library.website?.let { website ->
                item { TextButton(onClick = { uriHandler.openUri(website) }) { Text(website) } }
            }
            library.licences.forEach { licence ->
                item {
                    Text(
                        licence.name,
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                items(licence.paragraphs) { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
