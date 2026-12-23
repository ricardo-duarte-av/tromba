@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package pt.aguiarvieira.tromba.gallery

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import pt.aguiarvieira.tromba.core.designsystem.icon.TrombaIcons
import pt.aguiarvieira.tromba.core.designsystem.theme.TrombaTheme

/** Debug-only: every expressive component in use, to check quickly after a Material upgrade. */
class GalleryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val systemDark = isSystemInDarkTheme()
            var dark by rememberSaveable { mutableStateOf(systemDark) }
            var dynamic by rememberSaveable { mutableStateOf(true) }
            TrombaTheme(darkTheme = dark, dynamicColor = dynamic) {
                Gallery(dark, { dark = it }, dynamic, { dynamic = it })
            }
        }
    }
}

@Composable
internal fun Gallery(
    dark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    dynamic: Boolean,
    onDynamicChange: (Boolean) -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Gallery") },
                scrollBehavior = scrollBehavior
            )
        },
        floatingActionButton = { ComposeMenu() }
    ) { padding ->
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            Section("Theme") {
                Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    SettingRow(0, "Dark theme", dark, onDarkChange)
                    SettingRow(1, "Dynamic colour", dynamic, onDynamicChange)
                }
            }
            Section("Colours") { Swatches() }
            Section("Buttons") { Buttons() }
            Section("Progress") {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LinearWavyProgressIndicator(progress = { 0.6f }, modifier = Modifier.fillMaxWidth())
                    CircularWavyProgressIndicator()
                    LoadingIndicator()
                }
            }
            Section("Floating toolbar") {
                HorizontalFloatingToolbar(expanded = true) {
                    listOf(TrombaIcons.Star, TrombaIcons.Repeat, TrombaIcons.Edit).forEach { icon ->
                        IconButton(onClick = {}) { Icon(painterResource(icon), contentDescription = null) }
                    }
                }
            }
            Section("Typography") {
                val type = MaterialTheme.typography
                Text("Display emphasized", style = type.displaySmallEmphasized)
                Text("Headline emphasized", style = type.headlineMediumEmphasized)
                Text("Title medium", style = type.titleMedium)
                Text("Body large", style = type.bodyLarge)
                Text("Label small", style = type.labelSmall)
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleLargeEmphasized, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@Composable
private fun SettingRow(index: Int, label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    SegmentedListItem(
        checked = checked,
        onCheckedChange = onCheckedChange,
        shapes = ListItemDefaults.segmentedShapes(index, count = 2),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        trailingContent = { Switch(checked = checked, onCheckedChange = null) }
    ) {
        Text(label)
    }
}

@Composable
private fun Swatches() {
    val scheme = MaterialTheme.colorScheme
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf<Color>(
            scheme.primary,
            scheme.primaryContainer,
            scheme.secondary,
            scheme.secondaryContainer,
            scheme.tertiary,
            scheme.tertiaryContainer,
            scheme.surfaceContainerHighest,
            scheme.error
        ).forEach { color ->
            Surface(color = color, shape = MaterialTheme.shapes.large) { Box(Modifier.size(56.dp)) }
        }
    }
}

@Composable
private fun Buttons() {
    var favourite by rememberSaveable { mutableStateOf(false) }
    var feed by rememberSaveable { mutableIntStateOf(0) }
    ToggleButton(
        checked = favourite,
        onCheckedChange = { favourite = it },
        icon = {
            Icon(
                painterResource(if (favourite) TrombaIcons.StarFilled else TrombaIcons.Star),
                contentDescription = null
            )
        }
    ) {
        Text("Favourite")
    }
    ButtonGroup(overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) }) {
        listOf("Home", "Local", "Federated").forEachIndexed { index, label ->
            toggleableItem(checked = feed == index, label = label, onCheckedChange = { feed = index })
        }
    }
}

@Composable
private fun ComposeMenu() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    FloatingActionButtonMenu(
        expanded = expanded,
        button = {
            ToggleFloatingActionButton(checked = expanded, onCheckedChange = { expanded = it }) {
                val icon = if (checkedProgress > 0.5f) TrombaIcons.Close else TrombaIcons.Add
                Icon(
                    painterResource(icon),
                    contentDescription = if (expanded) "Close menu" else "Open menu",
                    modifier = Modifier.animateIcon({ checkedProgress })
                )
            }
        }
    ) {
        FloatingActionButtonMenuItem(
            onClick = { expanded = false },
            text = { Text("Post") },
            icon = { Icon(painterResource(TrombaIcons.Edit), contentDescription = null) }
        )
        FloatingActionButtonMenuItem(
            onClick = { expanded = false },
            text = { Text("Photo") },
            icon = { Icon(painterResource(TrombaIcons.Image), contentDescription = null) }
        )
    }
}
